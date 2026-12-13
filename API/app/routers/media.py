from typing import List, Literal, Optional
from uuid import uuid4

from fastapi import (
    APIRouter,
    Depends,
    File,
    Header,
    HTTPException,
    Query,
    Request,
    UploadFile,
    status,
)
from sqlalchemy import and_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.auth import get_current_user
from app.core.config import settings
from app.core.storage import (
    chunk_file_path,
    create_signed_upload_params,
    finalize_resumable_file,
    is_cloudinary_configured,
    save_uploaded_image,
    save_uploaded_media,
    validate_media_metadata,
)
from app.database import get_db
from app.models import UploadSession, User, utcnow
from app.schema import ResumableUploadInit
from app.services.serializers import build_user_profile_dict

router = APIRouter(tags=["Media"])

MAX_BATCH_FILES = 10


@router.post("/media/upload", status_code=status.HTTP_201_CREATED)
async def upload_media_image(
    file: UploadFile = File(...),
    folder: Literal["posts", "avatars", "chat"] = Query("posts"),
    current_user: User = Depends(get_current_user),
):
    """Upload an image, video, audio clip, or document and return attachment metadata."""
    attachment = await save_uploaded_media(
        file, folder=f"blogram/{folder}", images_only=(folder == "avatars")
    )
    return {
        "url": attachment["url"],
        "storage": "cloudinary" if is_cloudinary_configured() else "local",
        "attachment": attachment,
    }


@router.post("/media/upload-batch", status_code=status.HTTP_201_CREATED)
async def upload_media_batch(
    files: List[UploadFile] = File(...),
    folder: Literal["posts", "chat"] = Query("posts"),
    current_user: User = Depends(get_current_user),
):
    """Upload multiple attachments (images, videos, documents) in a single request."""
    if not files:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="At least one file is required.",
        )
    if len(files) > MAX_BATCH_FILES:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Cannot upload more than {MAX_BATCH_FILES} files at once.",
        )

    attachments = []
    for f in files:
        attachments.append(
            await save_uploaded_media(f, folder=f"blogram/{folder}", images_only=False)
        )
    return {
        "count": len(attachments),
        "storage": "cloudinary" if is_cloudinary_configured() else "local",
        "attachments": attachments,
    }


@router.post("/media/cloudinary-signature", status_code=status.HTTP_200_OK)
async def get_cloudinary_signature(
    folder: Literal["posts", "avatars", "chat"] = Query("posts"),
    resource_type: Literal["image", "video", "raw", "auto"] = Query("auto"),
    current_user: User = Depends(get_current_user),
):
    """Return signed upload parameters for direct single-shot or chunked Cloudinary uploads."""
    return create_signed_upload_params(
        folder=f"blogram/{folder}", resource_type=resource_type
    )


@router.post("/media/uploads/init", status_code=status.HTTP_201_CREATED)
async def init_resumable_upload(
    payload: ResumableUploadInit,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Initialize a chunked resumable upload session."""
    validate_media_metadata(payload.filename, payload.mime_type, images_only=False)
    max_bytes = settings.MAX_RESUMABLE_UPLOAD_MB * 1024 * 1024
    if payload.total_size > max_bytes:
        raise HTTPException(
            status_code=status.HTTP_413_REQUEST_ENTITY_TOO_LARGE,
            detail=f"File exceeds {settings.MAX_RESUMABLE_UPLOAD_MB}MB resumable upload limit.",
        )

    session_id = uuid4().hex
    part_path = chunk_file_path(session_id)
    part_path.write_bytes(b"")

    session = UploadSession(
        id=session_id,
        user_id=current_user.id,
        filename=payload.filename.strip(),
        mime_type=payload.mime_type.strip().lower(),
        folder=f"blogram/{payload.folder}",
        total_size=payload.total_size,
        uploaded_bytes=0,
        status="uploading",
    )
    db.add(session)
    await db.commit()

    return {
        "session_id": session.id,
        "chunk_size": settings.UPLOAD_CHUNK_SIZE_BYTES,
        "uploaded_bytes": 0,
        "total_size": session.total_size,
        "status": session.status,
    }


async def _get_owned_upload_session(
    db: AsyncSession, session_id: str, user_id: int
) -> UploadSession:
    session = (
        await db.execute(
            select(UploadSession).where(
                and_(UploadSession.id == session_id, UploadSession.user_id == user_id)
            )
        )
    ).scalar_one_or_none()
    if not session:
        raise HTTPException(status_code=404, detail="Upload session not found.")
    return session


@router.get("/media/uploads/{session_id}", status_code=status.HTTP_200_OK)
async def get_resumable_upload_status(
    session_id: str,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Check current uploaded byte offset so an interrupted upload can resume cleanly."""
    session = await _get_owned_upload_session(db, session_id, current_user.id)
    return {
        "session_id": session.id,
        "filename": session.filename,
        "uploaded_bytes": session.uploaded_bytes,
        "total_size": session.total_size,
        "remaining_bytes": max(0, session.total_size - session.uploaded_bytes),
        "status": session.status,
        "final_url": session.final_url,
    }


@router.patch("/media/uploads/{session_id}", status_code=status.HTTP_200_OK)
async def upload_resumable_chunk(
    session_id: str,
    request: Request,
    offset: Optional[int] = Query(None, ge=0),
    upload_offset: Optional[int] = Header(None, alias="Upload-Offset"),
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Append the next contiguous chunk at `offset` (or `Upload-Offset` header).

    Supports both multipart (`chunk` UploadFile field) and raw binary bodies
    (`application/octet-stream` / Android Retrofit `@Body RequestBody`).
    """
    session = await _get_owned_upload_session(db, session_id, current_user.id)
    if session.status != "uploading":
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Upload session is '{session.status}' and cannot accept chunks.",
        )

    effective_offset = offset if offset is not None else upload_offset
    if effective_offset is None:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Provide byte offset via `offset` query param or `Upload-Offset` header.",
        )

    if effective_offset != session.uploaded_bytes:
        raise HTTPException(
            status_code=status.HTTP_409_CONFLICT,
            detail=f"Offset mismatch: expected {session.uploaded_bytes}, got {effective_offset}.",
            headers={"X-Uploaded-Bytes": str(session.uploaded_bytes)},
        )

    content_type = (request.headers.get("content-type") or "").lower()
    if "multipart/form-data" in content_type:
        form = await request.form()
        uploaded = form.get("chunk") or form.get("file")
        if uploaded is None or not hasattr(uploaded, "read"):
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="Missing multipart 'chunk' file field.",
            )
        data = await uploaded.read()
    else:
        data = await request.body()
    if len(data) == 0:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Chunk payload cannot be empty.",
        )
    if session.uploaded_bytes + len(data) > session.total_size:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Chunk exceeds declared total_size.",
        )

    part_path = chunk_file_path(session.id)
    if not part_path.exists():
        raise HTTPException(
            status_code=status.HTTP_410_GONE,
            detail="Partial upload file missing on server; please reinitialize upload.",
        )

    with part_path.open("r+b") as fh:
        fh.seek(effective_offset)
        fh.write(data)

    session.uploaded_bytes += len(data)
    session.updated_at = utcnow()
    await db.commit()

    return {
        "session_id": session.id,
        "uploaded_bytes": session.uploaded_bytes,
        "total_size": session.total_size,
        "remaining_bytes": max(0, session.total_size - session.uploaded_bytes),
    }


@router.post("/media/uploads/{session_id}/complete", status_code=status.HTTP_200_OK)
async def complete_resumable_upload(
    session_id: str,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Finalize an upload session once all bytes have been received."""
    session = await _get_owned_upload_session(db, session_id, current_user.id)
    if session.status == "completed" and session.final_url:
        _, kind = validate_media_metadata(session.filename, session.mime_type)
        return {
            "url": session.final_url,
            "storage": "cloudinary" if is_cloudinary_configured() else "local",
            "attachment": {
                "url": session.final_url,
                "type": kind,
                "name": session.filename,
                "mime_type": session.mime_type,
                "size": session.total_size,
            },
        }

    if session.status != "uploading":
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Cannot complete session in '{session.status}' state.",
        )
    if session.uploaded_bytes != session.total_size:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Upload incomplete: received {session.uploaded_bytes} of {session.total_size} bytes.",
        )

    part_path = chunk_file_path(session.id)
    if not part_path.exists():
        raise HTTPException(
            status_code=status.HTTP_410_GONE,
            detail="Partial upload data missing on server.",
        )

    attachment = await finalize_resumable_file(
        part_path=part_path,
        original_filename=session.filename,
        mime_type=session.mime_type,
        folder=session.folder,
    )
    session.status = "completed"
    session.final_url = attachment["url"]
    session.updated_at = utcnow()
    await db.commit()

    return {
        "url": attachment["url"],
        "storage": "cloudinary" if is_cloudinary_configured() else "local",
        "attachment": attachment,
    }


@router.delete("/media/uploads/{session_id}", status_code=status.HTTP_200_OK)
async def abort_resumable_upload(
    session_id: str,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Abort a resumable upload session and clean up temporary chunk bytes."""
    session = await _get_owned_upload_session(db, session_id, current_user.id)
    chunk_file_path(session.id).unlink(missing_ok=True)
    session.status = "aborted"
    session.updated_at = utcnow()
    await db.commit()
    return {"message": "Upload session aborted"}


@router.post("/users/me/avatar", status_code=status.HTTP_200_OK)
async def upload_my_avatar(
    file: UploadFile = File(...),
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Upload and immediately update the authenticated user's profile picture."""
    url = await save_uploaded_image(file, folder="blogram/avatars")
    current_user.profile_pic = url
    await db.commit()
    await db.refresh(current_user)
    return {
        "profile_pic": url,
        "user": await build_user_profile_dict(
            db, current_user, current_user.id, include_email=True
        ),
    }

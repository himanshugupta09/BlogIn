import hashlib
import hmac
import logging
import shutil
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Dict, Literal
from urllib.parse import quote, urlparse
from uuid import uuid4

import httpx
from fastapi import HTTPException, UploadFile, status

from app.core.config import BASE_DIR, settings

logger = logging.getLogger(__name__)

AttachmentType = Literal["image", "video", "audio", "document"]

ALLOWED_IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".gif"}
ALLOWED_VIDEO_EXTENSIONS = {".mp4", ".mov", ".webm"}
ALLOWED_AUDIO_EXTENSIONS = {".m4a", ".mp3", ".wav", ".aac"}
ALLOWED_DOCUMENT_EXTENSIONS = {
    ".pdf",
    ".txt",
    ".md",
    ".csv",
    ".doc",
    ".docx",
    ".ppt",
    ".pptx",
}

ALLOWED_IMAGE_MIME_TYPES = {
    "image/jpeg",
    "image/png",
    "image/webp",
    "image/gif",
}
ALLOWED_MEDIA_MIME_TYPES = ALLOWED_IMAGE_MIME_TYPES | {
    "video/mp4",
    "video/quicktime",
    "video/webm",
    "audio/mp4",
    "audio/mpeg",
    "audio/wav",
    "audio/aac",
    "application/pdf",
    "text/plain",
    "text/markdown",
    "text/csv",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-powerpoint",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "application/octet-stream",
}

_MIME_ALIASES = {
    "image/jpg": "image/jpeg",
    "audio/m4a": "audio/mp4",
    "audio/x-m4a": "audio/mp4",
    "audio/mp3": "audio/mpeg",
    "audio/x-wav": "audio/wav",
}

_MIME_TO_EXTENSION = {
    "image/jpeg": ".jpg",
    "image/png": ".png",
    "image/webp": ".webp",
    "image/gif": ".gif",
    "video/mp4": ".mp4",
    "video/quicktime": ".mov",
    "video/webm": ".webm",
    "audio/mp4": ".m4a",
    "audio/mpeg": ".mp3",
    "audio/wav": ".wav",
    "audio/aac": ".aac",
    "application/pdf": ".pdf",
    "text/plain": ".txt",
    "text/markdown": ".md",
    "text/csv": ".csv",
    "application/msword": ".doc",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document": ".docx",
    "application/vnd.ms-powerpoint": ".ppt",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation": ".pptx",
}


def resolve_upload_dir() -> Path:
    upload_path = Path(settings.UPLOAD_DIR)
    if not upload_path.is_absolute():
        upload_path = BASE_DIR / upload_path
    upload_path.mkdir(parents=True, exist_ok=True)
    return upload_path


def resolve_chunks_dir() -> Path:
    chunks_dir = resolve_upload_dir() / "_chunks"
    chunks_dir.mkdir(parents=True, exist_ok=True)
    return chunks_dir


def chunk_file_path(session_id: str) -> Path:
    return resolve_chunks_dir() / f"{session_id}.part"


def is_cloudinary_configured() -> bool:
    return bool(
        settings.CLOUDINARY_CLOUD_NAME
        and settings.CLOUDINARY_API_KEY
        and settings.CLOUDINARY_API_SECRET
    )


def is_s3_configured() -> bool:
    return bool(
        settings.S3_ENDPOINT_URL
        and settings.S3_BUCKET
        and settings.S3_ACCESS_KEY_ID
        and settings.S3_SECRET_ACCESS_KEY
    )


def is_direct_upload_configured() -> bool:
    return is_s3_configured() or is_cloudinary_configured()


def validate_media_metadata(
    filename: str,
    content_type: str | None = None,
    images_only: bool = False,
) -> tuple[str, AttachmentType]:
    """Validate file extension and MIME type and classify attachment type."""
    if not filename:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Invalid file name.",
        )

    normalized_ct = ""
    if content_type:
        raw_ct = content_type.lower().split(";")[0].strip()
        normalized_ct = _MIME_ALIASES.get(raw_ct, raw_ct)

    suffix = Path(filename).suffix.lower()
    if not suffix and normalized_ct in _MIME_TO_EXTENSION:
        suffix = _MIME_TO_EXTENSION[normalized_ct]

    if suffix in ALLOWED_IMAGE_EXTENSIONS:
        kind: AttachmentType = "image"
    elif not images_only and suffix in ALLOWED_VIDEO_EXTENSIONS:
        kind = "video"
    elif not images_only and suffix in ALLOWED_AUDIO_EXTENSIONS:
        kind = "audio"
    elif not images_only and suffix in ALLOWED_DOCUMENT_EXTENSIONS:
        kind = "document"
    else:
        allowed_desc = (
            "jpg, jpeg, png, webp, gif"
            if images_only
            else "images (jpg/png/webp/gif), video (mp4/mov/webm), audio (mp3/m4a/wav), or docs (pdf/txt/md/csv/docx/pptx)"
        )
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail=f"Unsupported file format '{suffix}'. Allowed: {allowed_desc}.",
        )

    if normalized_ct:
        allowed_mimes = ALLOWED_IMAGE_MIME_TYPES if images_only else ALLOWED_MEDIA_MIME_TYPES
        if normalized_ct != "application/octet-stream" and normalized_ct not in allowed_mimes:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail=f"Unsupported MIME type '{normalized_ct}'.",
            )

    return suffix, kind


def build_cloudinary_signature(params: Dict[str, str]) -> str:
    """Compute SHA-1 signature expected by Cloudinary signed upload API."""
    filtered = {k: v for k, v in params.items() if v is not None and v != ""}
    serialized = "&".join(f"{k}={filtered[k]}" for k in sorted(filtered))
    to_sign = f"{serialized}{settings.CLOUDINARY_API_SECRET}"
    return hashlib.sha1(to_sign.encode("utf-8")).hexdigest()


def create_signed_upload_params(
    folder: str = "blogram/posts",
    resource_type: Literal["image", "video", "raw", "auto"] = "auto",
) -> dict:
    if not is_cloudinary_configured():
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Cloudinary is not configured on the server.",
        )
    timestamp = str(int(time.time()))
    params = {"folder": folder, "timestamp": timestamp}
    signature = build_cloudinary_signature(params)
    return {
        "cloud_name": settings.CLOUDINARY_CLOUD_NAME,
        "api_key": settings.CLOUDINARY_API_KEY,
        "timestamp": int(timestamp),
        "folder": folder,
        "resource_type": resource_type,
        "signature": signature,
        "upload_url": f"https://api.cloudinary.com/v1_1/{settings.CLOUDINARY_CLOUD_NAME}/{resource_type}/upload",
        "supports_chunked_resumable": True,
        "recommended_chunk_bytes": 5 * 1024 * 1024,
    }


def _cloudinary_resource_type(kind: AttachmentType) -> Literal["image", "video", "raw", "auto"]:
    if kind == "image":
        return "image"
    if kind in {"video", "audio"}:
        return "video"
    return "raw"


def _build_s3_presigned_put(
    object_key: str,
    expires_seconds: int = 900,
) -> tuple[str, str]:
    """Generate an AWS SigV4 presigned PUT URL + public URL for Cloudflare R2 / Backblaze B2 / S3."""
    endpoint = (settings.S3_ENDPOINT_URL or "").rstrip("/")
    parsed_ep = urlparse(endpoint)
    host = parsed_ep.netloc
    base_path = parsed_ep.path.rstrip("/")
    bucket = settings.S3_BUCKET or ""
    region = settings.S3_REGION or "auto"
    access_key = settings.S3_ACCESS_KEY_ID or ""
    secret_key = settings.S3_SECRET_ACCESS_KEY or ""

    if not host or not bucket or not access_key or not secret_key:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="S3/R2 storage is not configured cleanly on the server.",
        )

    now = datetime.now(timezone.utc)
    amz_date = now.strftime("%Y%m%dT%H%M%SZ")
    date_stamp = now.strftime("%Y%m%d")
    credential_scope = f"{date_stamp}/{region}/s3/aws4_request"
    credential = f"{access_key}/{credential_scope}"

    canonical_uri = f"{base_path}/{quote(bucket, safe='')}/{quote(object_key, safe='/-._~')}"
    query_params = {
        "X-Amz-Algorithm": "AWS4-HMAC-SHA256",
        "X-Amz-Credential": credential,
        "X-Amz-Date": amz_date,
        "X-Amz-Expires": str(expires_seconds),
        "X-Amz-SignedHeaders": "host",
    }
    canonical_qs = "&".join(
        f"{quote(k, safe='-._~')}={quote(v, safe='-._~')}"
        for k, v in sorted(query_params.items())
    )
    canonical_request = "\n".join(
        [
            "PUT",
            canonical_uri,
            canonical_qs,
            f"host:{host}\n",
            "host",
            "UNSIGNED-PAYLOAD",
        ]
    )
    string_to_sign = "\n".join(
        [
            "AWS4-HMAC-SHA256",
            amz_date,
            credential_scope,
            hashlib.sha256(canonical_request.encode("utf-8")).hexdigest(),
        ]
    )

    def _hmac_sha256(key_bytes: bytes, msg: str) -> bytes:
        return hmac.new(key_bytes, msg.encode("utf-8"), hashlib.sha256).digest()

    k_date = _hmac_sha256(f"AWS4{secret_key}".encode("utf-8"), date_stamp)
    k_region = _hmac_sha256(k_date, region)
    k_service = _hmac_sha256(k_region, "s3")
    k_signing = _hmac_sha256(k_service, "aws4_request")
    signature = hmac.new(
        k_signing, string_to_sign.encode("utf-8"), hashlib.sha256
    ).hexdigest()

    presigned_url = (
        f"{parsed_ep.scheme}://{host}{canonical_uri}?{canonical_qs}&X-Amz-Signature={signature}"
    )
    if settings.S3_PUBLIC_BASE_URL:
        public_url = f"{settings.S3_PUBLIC_BASE_URL.rstrip('/')}/{object_key}"
    else:
        public_url = f"{parsed_ep.scheme}://{host}{canonical_uri}"
    return presigned_url, public_url


def create_direct_upload_target(
    filename: str,
    mime_type: str | None = None,
    folder: Literal["posts", "avatars", "chat"] = "posts",
    total_size: int | None = None,
) -> dict:
    """Validate file metadata & size, then issue a tiny (~1KB) direct-to-storage upload target."""
    if not is_direct_upload_configured():
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Direct cloud storage is not configured on the server.",
        )

    suffix, kind = validate_media_metadata(
        filename, mime_type, images_only=(folder == "avatars")
    )
    max_bytes = settings.MAX_RESUMABLE_UPLOAD_MB * 1024 * 1024
    if total_size is not None and total_size > max_bytes:
        raise HTTPException(
            status_code=status.HTTP_413_REQUEST_ENTITY_TOO_LARGE,
            detail=f"File exceeds {settings.MAX_RESUMABLE_UPLOAD_MB}MB upload limit.",
        )

    full_folder = f"blogram/{folder}"
    effective_mime = (mime_type or "application/octet-stream").strip()

    if is_s3_configured():
        object_key = f"{full_folder}/{uuid4().hex}{suffix}"
        upload_url, public_url = _build_s3_presigned_put(object_key)
        return {
            "provider": "s3_presigned",
            "method": "PUT",
            "upload_url": upload_url,
            "public_url": public_url,
            "headers": {"Content-Type": effective_mime},
            "fields": {},
            "attachment_type": kind,
            "resource_type": _cloudinary_resource_type(kind),
            "folder": full_folder,
            "object_key": object_key,
            "max_bytes": max_bytes,
            "expires_in": 900,
            "supports_chunked_resumable": False,
            "recommended_chunk_bytes": 5 * 1024 * 1024,
        }

    resource_type = _cloudinary_resource_type(kind)
    signed = create_signed_upload_params(folder=full_folder, resource_type=resource_type)
    return {
        "provider": "cloudinary",
        "method": "POST",
        "upload_url": signed["upload_url"],
        "public_url": None,
        "headers": {},
        "fields": {
            "api_key": signed["api_key"],
            "timestamp": str(signed["timestamp"]),
            "folder": signed["folder"],
            "signature": signed["signature"],
        },
        "cloud_name": signed["cloud_name"],
        "api_key": signed["api_key"],
        "timestamp": signed["timestamp"],
        "signature": signed["signature"],
        "attachment_type": kind,
        "resource_type": resource_type,
        "folder": full_folder,
        "max_bytes": max_bytes,
        "expires_in": 3600,
        "supports_chunked_resumable": True,
        "recommended_chunk_bytes": signed["recommended_chunk_bytes"],
    }


def validate_confirmed_media_url(url: str) -> str:
    """Validate that a confirmed direct-upload URL uses a safe scheme and matches configured storage."""
    clean = url.strip()
    parsed = urlparse(clean)
    if parsed.scheme == "https" and parsed.netloc:
        host = parsed.netloc.lower()
        if is_cloudinary_configured() and not is_s3_configured():
            if host.endswith("cloudinary.com"):
                cloud = (settings.CLOUDINARY_CLOUD_NAME or "").strip()
                if cloud and not parsed.path.startswith(f"/{cloud}/"):
                    raise HTTPException(
                        status_code=status.HTTP_400_BAD_REQUEST,
                        detail="Media URL does not match configured Cloudinary cloud.",
                    )
            else:
                raise HTTPException(
                    status_code=status.HTTP_400_BAD_REQUEST,
                    detail="Media URL host does not match configured cloud storage.",
                )
        elif is_s3_configured():
            allowed_hosts = set()
            for candidate in (settings.S3_PUBLIC_BASE_URL, settings.S3_ENDPOINT_URL):
                if candidate:
                    netloc = urlparse(candidate).netloc.lower()
                    if netloc:
                        allowed_hosts.add(netloc)
            if allowed_hosts and host not in allowed_hosts:
                raise HTTPException(
                    status_code=status.HTTP_400_BAD_REQUEST,
                    detail="Media URL host does not match configured S3/R2 storage.",
                )
        return clean

    if parsed.scheme == "http" and parsed.hostname in {"localhost", "127.0.0.1", "10.0.2.2"}:
        return clean
    if clean.startswith("/uploads/") and ".." not in clean:
        return clean

    raise HTTPException(
        status_code=status.HTTP_400_BAD_REQUEST,
        detail="Invalid media URL. Expected HTTPS cloud storage URL.",
    )


def _extract_cloudinary_destroy_target(url: str) -> tuple[str, str] | None:
    """Parse `(resource_type, public_id)` from a Cloudinary delivery URL."""
    parsed = urlparse(url.strip())
    if not parsed.netloc.lower().endswith("cloudinary.com"):
        return None
    cloud = (settings.CLOUDINARY_CLOUD_NAME or "").strip()
    segments = [seg for seg in parsed.path.split("/") if seg]
    # Expected: <cloud>/<resource_type>/upload/[v12345/]<folder/.../name.ext>
    if len(segments) < 4:
        return None
    if cloud and segments[0] != cloud:
        return None
    resource_type = segments[1]
    if resource_type not in {"image", "video", "raw"} or segments[2] != "upload":
        return None
    rest = segments[3:]
    if rest and rest[0].startswith("v") and rest[0][1:].isdigit():
        rest = rest[1:]
    if not rest:
        return None
    joined = "/".join(rest)
    if resource_type in {"image", "video"} and "." in joined.rsplit("/", 1)[-1]:
        joined = joined.rsplit(".", 1)[0]
    return resource_type, joined


async def delete_stored_media(url: str) -> bool:
    """Best-effort delete of an uploaded local or Cloudinary asset."""
    clean = url.strip()
    if clean.startswith("/uploads/") and ".." not in clean:
        target = resolve_upload_dir() / Path(clean).name
        if target.is_file():
            target.unlink(missing_ok=True)
            return True
        return False

    if is_cloudinary_configured():
        parsed = _extract_cloudinary_destroy_target(clean)
        if parsed is None:
            return False
        resource_type, public_id = parsed
        timestamp = str(int(time.time()))
        params = {"public_id": public_id, "timestamp": timestamp}
        signature = build_cloudinary_signature(params)
        destroy_url = (
            f"https://api.cloudinary.com/v1_1/"
            f"{settings.CLOUDINARY_CLOUD_NAME}/{resource_type}/destroy"
        )
        try:
            async with httpx.AsyncClient(timeout=httpx.Timeout(20.0, connect=10.0)) as client:
                resp = await client.post(
                    destroy_url,
                    data={
                        "public_id": public_id,
                        "api_key": settings.CLOUDINARY_API_KEY,
                        "timestamp": timestamp,
                        "signature": signature,
                    },
                )
            return resp.status_code < 400
        except httpx.HTTPError as exc:
            logger.warning("Cloudinary destroy failed for %s: %s", public_id, exc)
            return False

    return False


def _extract_cloudinary_error(response: httpx.Response) -> str:
    """Extract a concise, secret-redacted error message from a failed Cloudinary response."""
    msg = ""
    try:
        payload = response.json()
        if isinstance(payload, dict):
            err = payload.get("error")
            if isinstance(err, dict):
                msg = str(err.get("message") or "")
            elif err:
                msg = str(err)
    except Exception:
        msg = ""

    if not msg:
        msg = (getattr(response, "text", "") or "").strip()[:200]

    for secret in (settings.CLOUDINARY_API_SECRET, settings.CLOUDINARY_API_KEY):
        if secret:
            msg = msg.replace(secret, "[REDACTED]")
    return msg.strip()[:220]


async def _upload_bytes_to_cloudinary(
    data: bytes,
    filename: str,
    content_type: str | None,
    folder: str,
    resource_type: Literal["image", "video", "raw", "auto"] = "auto",
) -> str:
    signed = create_signed_upload_params(folder=folder, resource_type=resource_type)
    total_bytes = len(data)
    chunk_limit = 5 * 1024 * 1024  # 5MB Cloudinary chunk threshold
    form_data = {
        "api_key": signed["api_key"],
        "timestamp": str(signed["timestamp"]),
        "folder": signed["folder"],
        "signature": signed["signature"],
    }
    mime = content_type or "application/octet-stream"

    try:
        async with httpx.AsyncClient(timeout=httpx.Timeout(60.0, connect=15.0)) as client:
            if total_bytes <= chunk_limit:
                files = {"file": (filename, data, mime)}
                response = await client.post(signed["upload_url"], data=form_data, files=files)
            else:
                upload_id = uuid4().hex
                response = None
                for start in range(0, total_bytes, chunk_limit):
                    end = min(start + chunk_limit, total_bytes) - 1
                    chunk = data[start : end + 1]
                    files = {"file": (filename, chunk, mime)}
                    headers = {
                        "X-Unique-Upload-Id": upload_id,
                        "Content-Range": f"bytes {start}-{end}/{total_bytes}",
                    }
                    response = await client.post(
                        signed["upload_url"], data=form_data, files=files, headers=headers
                    )
                    if response.status_code >= 400:
                        break
    except httpx.HTTPError as exc:
        logger.warning(
            "Cloudinary connection error (cloud=%s, resource_type=%s): %s",
            settings.CLOUDINARY_CLOUD_NAME,
            resource_type,
            exc,
        )
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail=f"Failed to connect to cloud storage: {type(exc).__name__}.",
        ) from exc

    if response is None or response.status_code >= 400:
        err_msg = _extract_cloudinary_error(response) if response is not None else "No response"
        status_code = response.status_code if response is not None else 0
        logger.warning(
            "Cloudinary upload failed (HTTP %s, cloud=%s, resource_type=%s): %s",
            status_code,
            settings.CLOUDINARY_CLOUD_NAME,
            resource_type,
            err_msg,
        )
        detail = f"Failed to upload media to cloud storage (Cloudinary HTTP {status_code}: {err_msg})." if err_msg else f"Failed to upload media to cloud storage (Cloudinary HTTP {status_code})."
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail=detail,
        )

    payload = response.json()
    secure_url = payload.get("secure_url") or payload.get("url")
    if not secure_url:
        raise HTTPException(
            status_code=status.HTTP_502_BAD_GATEWAY,
            detail="Cloud storage returned no media URL.",
        )
    return str(secure_url)


async def save_uploaded_media(
    file: UploadFile,
    folder: str = "blogram/posts",
    images_only: bool = False,
) -> dict:
    """Validate and store a single media/document file, returning AttachmentItem dict."""
    if not file or not file.filename:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Invalid upload file.",
        )

    suffix, kind = validate_media_metadata(
        file.filename, file.content_type, images_only=images_only
    )

    max_bytes = settings.MAX_UPLOAD_MB * 1024 * 1024
    data = await file.read()
    if len(data) == 0:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Uploaded file is empty.",
        )
    if len(data) > max_bytes:
        raise HTTPException(
            status_code=status.HTTP_413_REQUEST_ENTITY_TOO_LARGE,
            detail=f"File exceeds {settings.MAX_UPLOAD_MB}MB size limit. Use resumable upload for larger files.",
        )

    safe_filename = f"{uuid4().hex}{suffix}"
    if is_cloudinary_configured():
        url = await _upload_bytes_to_cloudinary(
            data=data,
            filename=safe_filename,
            content_type=file.content_type,
            folder=folder,
            resource_type=_cloudinary_resource_type(kind),
        )
    else:
        target = resolve_upload_dir() / safe_filename
        target.write_bytes(data)
        url = f"/uploads/{safe_filename}"

    return {
        "url": url,
        "type": kind,
        "name": Path(file.filename).name[:180],
        "mime_type": file.content_type or "application/octet-stream",
        "size": len(data),
    }


async def save_uploaded_image(
    image: UploadFile, folder: str = "blogram/posts"
) -> str:
    """Validate and save an uploaded image and return its URL."""
    attachment = await save_uploaded_media(image, folder=folder, images_only=True)
    return attachment["url"]


async def finalize_resumable_file(
    part_path: Path,
    original_filename: str,
    mime_type: str,
    folder: str,
) -> dict:
    """Finalize an assembled chunked `.part` file into Cloudinary or local `/uploads`."""
    suffix, kind = validate_media_metadata(original_filename, mime_type, images_only=False)
    size = part_path.stat().st_size
    safe_filename = f"{uuid4().hex}{suffix}"

    if is_cloudinary_configured():
        data = part_path.read_bytes()
        url = await _upload_bytes_to_cloudinary(
            data=data,
            filename=safe_filename,
            content_type=mime_type,
            folder=folder,
            resource_type=_cloudinary_resource_type(kind),
        )
        part_path.unlink(missing_ok=True)
    else:
        target = resolve_upload_dir() / safe_filename
        shutil.move(str(part_path), str(target))
        url = f"/uploads/{safe_filename}"

    return {
        "url": url,
        "type": kind,
        "name": Path(original_filename).name[:180],
        "mime_type": mime_type,
        "size": size,
    }

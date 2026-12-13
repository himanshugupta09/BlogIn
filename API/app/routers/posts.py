import json
from typing import List, Literal, Optional

from fastapi import (
    APIRouter,
    BackgroundTasks,
    Depends,
    File,
    Form,
    HTTPException,
    Query,
    Request,
    Response,
    UploadFile,
    status,
)
from sqlalchemy import and_, case, delete, func, or_, select
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.auth import get_current_user, get_optional_current_user
from app.core.storage import save_uploaded_media
from app.database import get_db
from app.models import (
    Comment,
    Notification,
    Post,
    Report,
    User,
    bookmarks_table,
    likes_table,
    utcnow,
)
from app.schema import (
    AttachmentItem,
    CommentCreate,
    CommentUpdate,
    ReportCreate,
    normalize_open_to,
)
from app.services.push_dispatcher import (
    dispatch_push_and_firestore_event,
    fetch_user_device_tokens,
)
from app.services.serializers import (
    can_view_private_user,
    get_accepted_following_ids,
    get_blocked_user_ids,
    hydrate_posts,
    parse_hashtags_list,
    serialize_hashtags_str,
    user_to_summary,
)

router = APIRouter(tags=["Posts"])


def _build_visibility_clause(
    viewer_id: Optional[int], following_ids: set[int]
):
    public_clause = and_(User.is_private.is_(False), Post.visibility == "public")
    if viewer_id is None:
        return public_clause

    clauses = [Post.user_id == viewer_id, public_clause]
    if following_ids:
        clauses.append(Post.user_id.in_(following_ids))
    return or_(*clauses)


async def _load_visible_post_or_404(
    db: AsyncSession, post_id: int, viewer_id: Optional[int]
) -> Post:
    post = (
        await db.execute(
            select(Post)
            .options(
                selectinload(Post.user),
                selectinload(Post.repost_of).selectinload(Post.user),
            )
            .where(Post.id == post_id)
        )
    ).scalar_one_or_none()
    if not post:
        raise HTTPException(status_code=404, detail="Post not found")

    if not post.published and post.user_id != viewer_id:
        raise HTTPException(status_code=404, detail="Post not found")

    if post.user and not await can_view_private_user(db, viewer_id, post.user):
        raise HTTPException(status_code=403, detail="Not authorized to view this post")

    if post.visibility == "followers" and post.user_id != viewer_id:
        following_ids = (
            await get_accepted_following_ids(db, viewer_id)
            if viewer_id is not None
            else set()
        )
        if post.user_id not in following_ids:
            raise HTTPException(
                status_code=403, detail="Only followers can view this post"
            )
    return post


@router.get("/posts/", status_code=status.HTTP_200_OK)
async def get_posts(
    db: AsyncSession = Depends(get_db),
    current_user: User | None = Depends(get_optional_current_user),
    tab: Literal["for_you", "network", "trending", "all"] = Query("all"),
    hashtag: str | None = None,
    post_type: str | None = None,
    author_open_to: str | None = None,
    q: str | None = None,
    cursor: int | None = Query(None, description="The ID of the last post fetched"),
    offset: int = Query(0, ge=0),
    limit: int = Query(10, ge=1, le=50),
):
    viewer_id = current_user.id if current_user else None
    following_ids = (
        await get_accepted_following_ids(db, viewer_id) if viewer_id else set()
    )
    blocked_ids = await get_blocked_user_ids(db, viewer_id) if viewer_id else set()

    stmt = (
        select(Post)
        .join(User, Post.user_id == User.id)
        .options(
            selectinload(Post.user),
            selectinload(Post.repost_of).selectinload(Post.user),
        )
        .where(Post.published.is_(True))
        .where(_build_visibility_clause(viewer_id, following_ids))
    )

    if blocked_ids:
        stmt = stmt.where(~Post.user_id.in_(blocked_ids))

    if tab == "network":
        if not viewer_id:
            return {"data": [], "next_cursor": None, "next_offset": None}
        network_ids = following_ids | {viewer_id}
        stmt = stmt.where(Post.user_id.in_(network_ids))

    if hashtag and hashtag.lower() != "all":
        clean_tag = hashtag.strip().lstrip("#")
        stmt = stmt.where(Post.hashtags.ilike(f"%{clean_tag}%"))

    if post_type and post_type.lower() != "all":
        stmt = stmt.where(Post.post_type == post_type.strip().lower())

    if author_open_to and author_open_to.lower() != "all":
        normalized_open_to = normalize_open_to(author_open_to)
        if normalized_open_to:
            stmt = stmt.where(User.open_to == normalized_open_to)

    if q and q.strip():
        pattern = f"%{q.strip()}%"
        stmt = stmt.where(
            or_(
                Post.title.ilike(pattern),
                Post.content.ilike(pattern),
                Post.hashtags.ilike(pattern),
                User.username.ilike(pattern),
                User.name.ilike(pattern),
            )
        )

    if tab == "trending":
        engagement_score = (
            Post.ratings + Post.comments_count * 2 + Post.reposts_count * 2
        )
        stmt = stmt.order_by(engagement_score.desc(), Post.id.desc()).offset(offset)
    elif tab == "for_you" and current_user and current_user.preferred_hashtags:
        user_tags = parse_hashtags_list(current_user.preferred_hashtags)
        tag_conditions = [
            Post.hashtags.ilike(f"%{t.lstrip('#')}%") for t in user_tags
        ]
        if tag_conditions or following_ids:
            boost_clauses = list(tag_conditions)
            if following_ids:
                boost_clauses.append(Post.user_id.in_(following_ids))
            stmt = stmt.order_by(
                case((or_(*boost_clauses), 1), else_=0).desc(), Post.id.desc()
            ).offset(offset)
        else:
            if cursor is not None:
                stmt = stmt.where(Post.id < cursor)
            stmt = stmt.order_by(Post.id.desc())
    else:
        if cursor is not None:
            stmt = stmt.where(Post.id < cursor)
        stmt = stmt.order_by(Post.id.desc())
        if offset > 0 and cursor is None:
            stmt = stmt.offset(offset)

    posts = list((await db.execute(stmt.limit(limit))).scalars().all())
    formatted_posts = await hydrate_posts(db, posts, viewer_id)
    next_cursor = formatted_posts[-1]["id"] if len(formatted_posts) == limit else None
    next_offset = offset + len(formatted_posts) if len(formatted_posts) == limit else None

    return {
        "data": formatted_posts,
        "next_cursor": next_cursor,
        "next_offset": next_offset,
    }


@router.get("/posts/filter", status_code=status.HTTP_200_OK)
async def get_posts_by_hashtag(
    hashtags: str | None = None,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    following_ids = await get_accepted_following_ids(db, current_user.id)
    blocked_ids = await get_blocked_user_ids(db, current_user.id)

    stmt = (
        select(Post)
        .join(User, Post.user_id == User.id)
        .options(
            selectinload(Post.user),
            selectinload(Post.repost_of).selectinload(Post.user),
        )
        .where(Post.published.is_(True))
        .where(_build_visibility_clause(current_user.id, following_ids))
    )
    if blocked_ids:
        stmt = stmt.where(~Post.user_id.in_(blocked_ids))

    if hashtags:
        tag_list = [
            tag.strip().lstrip("#")
            for tag in hashtags.replace(",", " ").split()
            if tag.strip()
        ]
        if tag_list:
            conditions = [Post.hashtags.ilike(f"%{tag}%") for tag in tag_list]
            stmt = stmt.where(and_(*conditions))

    posts = list((await db.execute(stmt.order_by(Post.id.desc()))).scalars().all())
    return {"data": await hydrate_posts(db, posts, current_user.id)}


@router.get("/posts/me/", status_code=status.HTTP_200_OK)
async def get_my_posts(
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    stmt = (
        select(Post)
        .options(
            selectinload(Post.user),
            selectinload(Post.repost_of).selectinload(Post.user),
        )
        .where(Post.user_id == current_user.id)
        .order_by(Post.id.desc())
    )
    posts = list((await db.execute(stmt)).scalars().all())
    return {"data": await hydrate_posts(db, posts, current_user.id)}


@router.get("/posts/me/bookmarks", status_code=status.HTTP_200_OK)
async def get_my_bookmarks(
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    stmt = (
        select(Post)
        .join(bookmarks_table, bookmarks_table.c.post_id == Post.id)
        .options(
            selectinload(Post.user),
            selectinload(Post.repost_of).selectinload(Post.user),
        )
        .where(bookmarks_table.c.user_id == current_user.id)
        .order_by(bookmarks_table.c.created_at.desc())
    )
    posts = list((await db.execute(stmt)).scalars().all())
    return {"data": await hydrate_posts(db, posts, current_user.id)}


@router.get("/posts/{post_id}", status_code=status.HTTP_200_OK)
async def get_post_detail(
    post_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User | None = Depends(get_optional_current_user),
):
    viewer_id = current_user.id if current_user else None
    post = await _load_visible_post_or_404(db, post_id, viewer_id)
    hydrated = await hydrate_posts(db, [post], viewer_id)
    return hydrated[0]


def _parse_attachments_json(raw: Optional[str]) -> list[dict]:
    if not raw or not raw.strip():
        return []
    try:
        parsed = json.loads(raw)
        if not isinstance(parsed, list):
            raise ValueError("attachments_json must be a JSON list")
        return [AttachmentItem(**item).model_dump() for item in parsed]
    except Exception as exc:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Invalid attachments_json payload.",
        ) from exc


async def _collect_post_attachments(
    image: UploadFile | None,
    files: List[UploadFile],
    attachments_json: Optional[str],
) -> tuple[list[dict], Optional[str]]:
    collected = _parse_attachments_json(attachments_json)
    uploads: list[UploadFile] = []
    if image and image.filename:
        uploads.append(image)
    for f in files:
        if f and f.filename:
            uploads.append(f)

    if len(collected) + len(uploads) > 10:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="A post cannot have more than 10 attachments.",
        )

    for up in uploads:
        collected.append(await save_uploaded_media(up, folder="blogram/posts"))

    first_image = next(
        (item["url"] for item in collected if item.get("type") == "image"), None
    )
    return collected, first_image


@router.post("/posts/", status_code=status.HTTP_201_CREATED)
async def create_post(
    title: str = Form(...),
    content: str = Form(...),
    hashtags: str | None = Form(None),
    published: str = Form("true"),
    post_type: str = Form("insight"),
    visibility: str = Form("public"),
    repost_of_id: int | None = Form(None),
    attachments_json: str | None = Form(None),
    image: UploadFile | None = File(None),
    files: List[UploadFile] = File(default=[]),
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    collected_attachments, first_image_url = await _collect_post_attachments(
        image=image, files=files, attachments_json=attachments_json
    )

    allowed_types = {"insight", "showcase", "question", "opportunity", "resource"}
    normalized_type = post_type.strip().lower()
    if normalized_type not in allowed_types:
        normalized_type = "insight"

    normalized_visibility = "followers" if visibility.strip().lower() == "followers" else "public"

    repost_target: Post | None = None
    if repost_of_id is not None:
        repost_target = await _load_visible_post_or_404(
            db, repost_of_id, current_user.id
        )
        repost_target.reposts_count = int(repost_target.reposts_count or 0) + 1

    new_post = Post(
        title=title.strip(),
        content=content.strip(),
        hashtags=serialize_hashtags_str(hashtags),
        published=published.strip().lower() == "true",
        post_type=normalized_type,
        visibility=normalized_visibility,
        repost_of_id=repost_target.id if repost_target else None,
        image_url=first_image_url,
        attachments=collected_attachments or None,
        user_id=current_user.id,
        published_at=utcnow(),
    )
    db.add(new_post)
    await db.commit()

    created = (
        await db.execute(
            select(Post)
            .options(
                selectinload(Post.user),
                selectinload(Post.repost_of).selectinload(Post.user),
            )
            .where(Post.id == new_post.id)
        )
    ).scalar_one()
    return (await hydrate_posts(db, [created], current_user.id))[0]


async def _update_post_impl(
    post_id: int,
    title: str | None,
    content: str | None,
    hashtags: str | None,
    published: bool | None,
    post_type: str | None,
    visibility: str | None,
    attachments_json: str | None,
    image: UploadFile | None,
    files: List[UploadFile],
    db: AsyncSession,
    current_user: User,
) -> dict:
    existing_post = (
        await db.execute(
            select(Post)
            .options(
                selectinload(Post.user),
                selectinload(Post.repost_of).selectinload(Post.user),
            )
            .where(Post.id == post_id)
        )
    ).scalar_one_or_none()
    if not existing_post:
        raise HTTPException(status_code=404, detail=f"Post with id {post_id} not found")
    if existing_post.user_id != current_user.id:
        raise HTTPException(
            status_code=403, detail="Not authorized to perform requested action"
        )

    has_new_files = (image is not None and bool(image.filename)) or any(
        f and f.filename for f in files
    )
    if attachments_json is not None or has_new_files:
        collected_attachments, first_image_url = await _collect_post_attachments(
            image=image, files=files, attachments_json=attachments_json
        )
        existing_post.attachments = collected_attachments or None
        existing_post.image_url = first_image_url
    if title is not None:
        existing_post.title = title.strip()
    if content is not None:
        existing_post.content = content.strip()
    if hashtags is not None:
        existing_post.hashtags = serialize_hashtags_str(hashtags)
    if published is not None:
        existing_post.published = published
    if post_type is not None:
        existing_post.post_type = post_type.strip().lower()
    if visibility is not None:
        existing_post.visibility = (
            "followers" if visibility.strip().lower() == "followers" else "public"
        )

    await db.commit()
    await db.refresh(existing_post)
    return (await hydrate_posts(db, [existing_post], current_user.id))[0]


def _parse_optional_bool(raw: object, field_name: str = "published") -> bool | None:
    if raw is None or raw == "":
        return None
    if isinstance(raw, bool):
        return raw
    if isinstance(raw, (int, float)):
        return bool(raw)
    text = str(raw).strip().lower()
    if text in {"true", "1", "yes", "on"}:
        return True
    if text in {"false", "0", "no", "off"}:
        return False
    raise HTTPException(
        status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
        detail=f"Invalid boolean value for '{field_name}'.",
    )


def _as_optional_str(raw: object) -> str | None:
    if raw is None:
        return None
    if isinstance(raw, (dict, list)):
        return json.dumps(raw)
    return raw if isinstance(raw, str) else str(raw)


async def _parse_update_post_request(request: Request):
    """Parse PUT /posts/{post_id} from either JSON (Android/REST) or Form/Multipart."""
    content_type = (request.headers.get("content-type") or "").lower()
    if "json" in content_type:
        raw_body = await request.body()
        if not raw_body:
            payload: dict = {}
        else:
            try:
                payload = json.loads(raw_body)
            except json.JSONDecodeError as exc:
                raise HTTPException(
                    status_code=status.HTTP_400_BAD_REQUEST,
                    detail="Invalid JSON payload.",
                ) from exc
        if not isinstance(payload, dict):
            raise HTTPException(
                status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
                detail="JSON payload must be an object.",
            )
        attachments_raw = payload.get("attachments_json")
        if (
            attachments_raw is None
            and "attachments" in payload
            and payload["attachments"] is not None
        ):
            attachments_raw = (
                json.dumps(payload["attachments"])
                if not isinstance(payload["attachments"], str)
                else payload["attachments"]
            )
        return (
            _as_optional_str(payload.get("title")),
            _as_optional_str(payload.get("content")),
            _as_optional_str(payload.get("hashtags")),
            _parse_optional_bool(payload.get("published")),
            _as_optional_str(payload.get("post_type")),
            _as_optional_str(payload.get("visibility")),
            _as_optional_str(attachments_raw),
            None,
            [],
        )

    form = await request.form()

    def _form_str(key: str) -> str | None:
        val = form.get(key)
        return val if isinstance(val, str) else None

    raw_image = form.get("image")
    image = raw_image if callable(getattr(raw_image, "read", None)) else None
    files = [
        item for item in form.getlist("files") if callable(getattr(item, "read", None))
    ]
    return (
        _form_str("title"),
        _form_str("content"),
        _form_str("hashtags"),
        _parse_optional_bool(form.get("published")),
        _form_str("post_type"),
        _form_str("visibility"),
        _form_str("attachments_json"),
        image,
        files,
    )


@router.put("/posts/{post_id}", status_code=status.HTTP_200_OK)
async def update_post(
    post_id: int,
    request: Request,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Update a post using either JSON (`PostUpdateRequestDto`) or Form/Multipart."""
    parsed = await _parse_update_post_request(request)
    return await _update_post_impl(
        post_id,
        *parsed,
        db,
        current_user,
    )


@router.put("/posts/{post_id}/", status_code=status.HTTP_200_OK, include_in_schema=False)
async def update_post_slash(
    post_id: int,
    request: Request,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    parsed = await _parse_update_post_request(request)
    return await _update_post_impl(
        post_id,
        *parsed,
        db,
        current_user,
    )


@router.delete("/posts/{post_id}", status_code=status.HTTP_204_NO_CONTENT)
async def delete_post(
    post_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    existing = (
        await db.execute(select(Post).where(Post.id == post_id))
    ).scalar_one_or_none()
    if not existing:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail=f"post with id: {post_id} was not found",
        )
    if existing.user_id != current_user.id:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Not authorized to perform requested action",
        )

    if existing.repost_of_id is not None:
        original = (
            await db.execute(select(Post).where(Post.id == existing.repost_of_id))
        ).scalar_one_or_none()
        if original:
            original.reposts_count = max(0, int(original.reposts_count or 0) - 1)

    await db.delete(existing)
    await db.commit()
    return Response(status_code=status.HTTP_204_NO_CONTENT)


@router.post("/posts/{post_id}/rate", status_code=status.HTTP_200_OK)
async def rate_post(
    post_id: int,
    background_tasks: BackgroundTasks,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    post = await _load_visible_post_or_404(db, post_id, current_user.id)

    existing_like = (
        await db.execute(
            select(likes_table.c.user_id).where(
                and_(
                    likes_table.c.user_id == current_user.id,
                    likes_table.c.post_id == post_id,
                )
            )
        )
    ).first()

    if existing_like:
        await db.execute(
            delete(likes_table).where(
                and_(
                    likes_table.c.user_id == current_user.id,
                    likes_table.c.post_id == post_id,
                )
            )
        )
        post.ratings = max(0, int(post.ratings or 0) - 1)
        is_liked = False
        message = "Post unliked successfully."
    else:
        await db.execute(
            likes_table.insert().values(user_id=current_user.id, post_id=post_id)
        )
        post.ratings = int(post.ratings or 0) + 1
        is_liked = True
        message = "Post liked successfully."

        if post.user_id != current_user.id:
            notif = Notification(
                recipient_id=post.user_id,
                actor_id=current_user.id,
                type="like",
                entity_id=post.id,
                message=f"@{current_user.username} liked your post.",
            )
            db.add(notif)
            tokens = await fetch_user_device_tokens(db, post.user_id)
            background_tasks.add_task(
                dispatch_push_and_firestore_event,
                post.user_id,
                tokens,
                "New post like",
                notif.message,
                "like",
                {
                    "type": "like",
                    "actor": current_user.username,
                    "entity_id": str(post.id),
                },
            )

    await db.commit()
    return {
        "message": message,
        "new_rating": post.ratings,
        "likes_count": post.ratings,
        "is_liked": is_liked,
    }


@router.post("/posts/{post_id}/bookmark", status_code=status.HTTP_200_OK)
async def toggle_bookmark(
    post_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    post = await _load_visible_post_or_404(db, post_id, current_user.id)

    existing = (
        await db.execute(
            select(bookmarks_table.c.user_id).where(
                and_(
                    bookmarks_table.c.user_id == current_user.id,
                    bookmarks_table.c.post_id == post_id,
                )
            )
        )
    ).first()

    if existing:
        await db.execute(
            delete(bookmarks_table).where(
                and_(
                    bookmarks_table.c.user_id == current_user.id,
                    bookmarks_table.c.post_id == post_id,
                )
            )
        )
        post.bookmarks_count = max(0, int(post.bookmarks_count or 0) - 1)
        is_bookmarked = False
    else:
        await db.execute(
            bookmarks_table.insert().values(user_id=current_user.id, post_id=post_id)
        )
        post.bookmarks_count = int(post.bookmarks_count or 0) + 1
        is_bookmarked = True

    await db.commit()
    return {
        "bookmarks_count": post.bookmarks_count,
        "is_bookmarked": is_bookmarked,
    }


@router.post("/posts/{post_id}/comments", status_code=status.HTTP_201_CREATED)
async def add_comment(
    post_id: int,
    comment_data: CommentCreate,
    background_tasks: BackgroundTasks,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    post = await _load_visible_post_or_404(db, post_id, current_user.id)

    parent_author_id: int | None = None
    if comment_data.parent_id is not None:
        parent = (
            await db.execute(
                select(Comment).where(
                    and_(
                        Comment.id == comment_data.parent_id,
                        Comment.post_id == post_id,
                    )
                )
            )
        ).scalar_one_or_none()
        if not parent:
            raise HTTPException(
                status_code=404, detail="Parent comment not found on this post"
            )
        parent_author_id = parent.user_id

    new_comment = Comment(
        content=comment_data.content.strip(),
        post_id=post_id,
        user_id=current_user.id,
        parent_id=comment_data.parent_id,
    )
    db.add(new_comment)
    post.comments_count = int(post.comments_count or 0) + 1

    push_targets: list[tuple[int, str, str]] = []
    if post.user_id != current_user.id:
        notif = Notification(
            recipient_id=post.user_id,
            actor_id=current_user.id,
            type="comment",
            entity_id=post.id,
            message=f"@{current_user.username} commented on your post.",
        )
        db.add(notif)
        push_targets.append((post.user_id, "New comment", notif.message))

    if parent_author_id and parent_author_id not in {current_user.id, post.user_id}:
        reply_notif = Notification(
            recipient_id=parent_author_id,
            actor_id=current_user.id,
            type="comment_reply",
            entity_id=post.id,
            message=f"@{current_user.username} replied to your comment.",
        )
        db.add(reply_notif)
        push_targets.append((parent_author_id, "New reply", reply_notif.message))

    await db.commit()
    await db.refresh(new_comment)

    for target_id, push_title, push_body in push_targets:
        tokens = await fetch_user_device_tokens(db, target_id)
        background_tasks.add_task(
            dispatch_push_and_firestore_event,
            target_id,
            tokens,
            push_title,
            push_body,
            "comment",
            {
                "type": "comment",
                "actor": current_user.username,
                "entity_id": str(post.id),
            },
        )

    return {
        "id": new_comment.id,
        "post_id": new_comment.post_id,
        "parent_id": new_comment.parent_id,
        "content": new_comment.content,
        "created_at": new_comment.created_at,
        "author": user_to_summary(current_user),
    }


@router.get("/posts/{post_id}/comments", status_code=status.HTTP_200_OK)
async def get_comments(
    post_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User | None = Depends(get_optional_current_user),
):
    viewer_id = current_user.id if current_user else None
    await _load_visible_post_or_404(db, post_id, viewer_id)

    comments = (
        await db.execute(
            select(Comment)
            .options(selectinload(Comment.user))
            .where(Comment.post_id == post_id)
            .order_by(Comment.created_at.asc())
        )
    ).scalars().all()

    return [
        {
            "id": c.id,
            "post_id": c.post_id,
            "parent_id": c.parent_id,
            "content": c.content,
            "created_at": c.created_at,
            "author": user_to_summary(c.user),
        }
        for c in comments
    ]


@router.put("/posts/{post_id}/comments/{comment_id}", status_code=status.HTTP_200_OK)
async def update_comment(
    post_id: int,
    comment_id: int,
    payload: CommentUpdate,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    comment = (
        await db.execute(
            select(Comment).where(
                and_(Comment.id == comment_id, Comment.post_id == post_id)
            )
        )
    ).scalar_one_or_none()
    if not comment:
        raise HTTPException(status_code=404, detail="Comment not found")
    if comment.user_id != current_user.id:
        raise HTTPException(status_code=403, detail="Not authorized to edit this comment")

    comment.content = payload.content.strip()
    await db.commit()
    await db.refresh(comment)
    return {
        "id": comment.id,
        "post_id": comment.post_id,
        "parent_id": comment.parent_id,
        "content": comment.content,
        "created_at": comment.created_at,
        "author": user_to_summary(current_user),
    }


@router.delete(
    "/posts/{post_id}/comments/{comment_id}", status_code=status.HTTP_200_OK
)
async def delete_comment(
    post_id: int,
    comment_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    post = (
        await db.execute(select(Post).where(Post.id == post_id))
    ).scalar_one_or_none()
    if not post:
        raise HTTPException(status_code=404, detail="Post not found")

    comment = (
        await db.execute(
            select(Comment).where(
                and_(Comment.id == comment_id, Comment.post_id == post_id)
            )
        )
    ).scalar_one_or_none()
    if not comment:
        raise HTTPException(status_code=404, detail="Comment not found")

    if comment.user_id != current_user.id and post.user_id != current_user.id:
        raise HTTPException(
            status_code=403, detail="Not authorized to delete this comment"
        )

    replies_res = await db.execute(
        select(func.count())
        .select_from(Comment)
        .where(and_(Comment.post_id == post_id, Comment.parent_id == comment_id))
    )
    replies_count = int(replies_res.scalar() or 0)

    await db.execute(
        delete(Comment).where(
            and_(Comment.post_id == post_id, Comment.parent_id == comment_id)
        )
    )
    await db.delete(comment)
    post.comments_count = max(0, int(post.comments_count or 0) - (1 + replies_count))
    await db.commit()
    return {
        "message": "Comment deleted",
        "deleted_count": 1 + replies_count,
        "comments_count": post.comments_count,
    }


@router.post("/posts/{post_id}/report", status_code=status.HTTP_201_CREATED)
async def report_post(
    post_id: int,
    payload: ReportCreate,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    post = (
        await db.execute(select(Post).where(Post.id == post_id))
    ).scalar_one_or_none()
    if not post:
        raise HTTPException(status_code=404, detail="Post not found")

    db.add(
        Report(
            reporter_id=current_user.id,
            target_type="post",
            target_id=post_id,
            reason=payload.reason.strip(),
        )
    )
    await db.commit()
    return {"message": "Report submitted"}

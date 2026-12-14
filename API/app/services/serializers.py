import asyncio
import re
from typing import Iterable, List, Optional, Tuple

from sqlalchemy import and_, func, or_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.config import settings
from app.models import (
    Post,
    User,
    UserProject,
    bookmarks_table,
    followers_table,
    likes_table,
    user_blocks_table,
)
from app.socket_manager import manager


def trigger_ws_alert(user_id: int, message: dict) -> None:
    """Schedule a non-blocking WebSocket alert on the active event loop if running."""
    try:
        loop = asyncio.get_running_loop()
        loop.create_task(manager.send_personal_message(message, user_id))
    except RuntimeError:
        pass


def parse_hashtags_list(raw: Optional[str | Iterable[str]]) -> List[str]:
    """Normalize hashtag inputs into deduplicated `#tag` strings."""
    if not raw:
        return []
    tokens = raw if not isinstance(raw, str) else re.split(r"[\s,]+", raw.strip())
    seen: set[str] = set()
    result: List[str] = []
    for item in tokens:
        cleaned = str(item).strip()
        if not cleaned:
            continue
        tag = cleaned if cleaned.startswith("#") else f"#{cleaned}"
        lower = tag.lower()
        if lower not in seen:
            seen.add(lower)
            result.append(tag)
    return result


def serialize_hashtags_str(raw: Optional[str | Iterable[str]]) -> Optional[str]:
    tags = parse_hashtags_list(raw)
    return " ".join(tags) if tags else None


def user_to_summary(user: Optional[User]) -> Optional[dict]:
    if user is None:
        return None
    return {
        "id": user.id,
        "username": user.username,
        "name": user.name or user.username,
        "headline": user.headline,
        "profile_pic": user.profile_pic,
        "is_private": bool(user.is_private),
        "is_verified": bool(getattr(user, "is_verified", False)),
        "open_to": user.open_to,
    }


def compute_profile_completeness(user: User, projects_count: int = 0) -> int:
    """Compute a 0-100 LinkedIn-style profile completeness score."""
    checks = [
        bool(user.name),
        bool(user.headline),
        bool(user.bio),
        bool(user.profile_pic),
        bool(parse_hashtags_list(user.preferred_hashtags)),
        bool(user.skills and len(user.skills) > 0),
        bool(user.location or user.open_to),
        bool(user.website_url or user.github_url or user.linkedin_url),
        projects_count > 0,
    ]
    return int(round((sum(1 for c in checks if c) / len(checks)) * 100))


async def get_user_counts(db: AsyncSession, user_id: int) -> Tuple[int, int, int]:
    followers_res = await db.execute(
        select(func.count())
        .select_from(followers_table)
        .where(
            and_(
                followers_table.c.followed_id == user_id,
                followers_table.c.status == "accepted",
            )
        )
    )
    following_res = await db.execute(
        select(func.count())
        .select_from(followers_table)
        .where(
            and_(
                followers_table.c.follower_id == user_id,
                followers_table.c.status == "accepted",
            )
        )
    )
    posts_res = await db.execute(
        select(func.count())
        .select_from(Post)
        .where(and_(Post.user_id == user_id, Post.published.is_(True)))
    )
    return (
        int(followers_res.scalar() or 0),
        int(following_res.scalar() or 0),
        int(posts_res.scalar() or 0),
    )


async def get_follow_and_block_state(
    db: AsyncSession, viewer_id: Optional[int], target_id: int
) -> Tuple[bool, bool, Optional[str], bool]:
    if not viewer_id or viewer_id == target_id:
        return False, False, None, False

    follow_row = (
        await db.execute(
            select(followers_table.c.status, followers_table.c.kind).where(
                and_(
                    followers_table.c.follower_id == viewer_id,
                    followers_table.c.followed_id == target_id,
                )
            )
        )
    ).first()

    block_row = (
        await db.execute(
            select(user_blocks_table.c.blocker_id).where(
                or_(
                    and_(
                        user_blocks_table.c.blocker_id == viewer_id,
                        user_blocks_table.c.blocked_id == target_id,
                    ),
                    and_(
                        user_blocks_table.c.blocker_id == target_id,
                        user_blocks_table.c.blocked_id == viewer_id,
                    ),
                )
            )
        )
    ).first()

    is_following = bool(follow_row and follow_row.status == "accepted")
    is_requested = bool(follow_row and follow_row.status == "pending")
    connection_status = follow_row.status if follow_row else None
    is_blocked = bool(block_row)
    return is_following, is_requested, connection_status, is_blocked


async def can_view_private_user(
    db: AsyncSession, viewer_id: Optional[int], target: User
) -> bool:
    if viewer_id == target.id:
        return True
    is_following, _, _, is_blocked = await get_follow_and_block_state(
        db, viewer_id, target.id
    )
    if is_blocked:
        return False
    if not target.is_private:
        return True
    return is_following


async def build_user_profile_dict(
    db: AsyncSession,
    target: User,
    viewer_id: Optional[int],
    include_email: bool = False,
) -> dict:
    followers_count, following_count, posts_count = await get_user_counts(db, target.id)
    is_following, is_requested, connection_status, is_blocked = (
        await get_follow_and_block_state(db, viewer_id, target.id)
    )

    projects_res = await db.execute(
        select(UserProject)
        .where(UserProject.user_id == target.id)
        .order_by(UserProject.created_at.desc())
    )
    projects = projects_res.scalars().all()

    data = {
        "id": target.id,
        "username": target.username,
        "name": target.name or target.username,
        "headline": target.headline,
        "profile_pic": target.profile_pic,
        "is_private": bool(target.is_private),
        "is_verified": bool(getattr(target, "is_verified", False)),
        "open_to": target.open_to,
        "bio": target.bio,
        "location": target.location,
        "website_url": target.website_url,
        "github_url": target.github_url,
        "linkedin_url": target.linkedin_url,
        "skills": target.skills or [],
        "preferred_hashtags": parse_hashtags_list(target.preferred_hashtags),
        "followers_count": followers_count,
        "following_count": following_count,
        "posts_count": posts_count,
        "is_following": is_following,
        "is_requested": is_requested,
        "connection_status": connection_status,
        "is_blocked": is_blocked,
        "joined_at": target.joined_at,
        "projects": [
            {
                "id": proj.id,
                "title": proj.title,
                "summary": proj.summary,
                "tech_tags": proj.tech_tags or [],
                "link_url": proj.link_url,
                "created_at": proj.created_at,
            }
            for proj in projects
        ],
    }

    if include_email:
        data["email"] = target.email
        data["profile_completeness"] = compute_profile_completeness(
            target, projects_count=len(projects)
        )
        data["is_server_admin"] = (
            (target.email or "").strip().lower() in settings.admin_emails_set
        )

    return data


async def get_blocked_user_ids(db: AsyncSession, viewer_id: int) -> set[int]:
    res = await db.execute(
        select(user_blocks_table.c.blocker_id, user_blocks_table.c.blocked_id).where(
            or_(
                user_blocks_table.c.blocker_id == viewer_id,
                user_blocks_table.c.blocked_id == viewer_id,
            )
        )
    )
    blocked: set[int] = set()
    for blocker_id, blocked_id in res.all():
        blocked.add(blocked_id if blocker_id == viewer_id else blocker_id)
    return blocked


async def get_accepted_following_ids(db: AsyncSession, viewer_id: int) -> set[int]:
    res = await db.execute(
        select(followers_table.c.followed_id).where(
            and_(
                followers_table.c.follower_id == viewer_id,
                followers_table.c.status == "accepted",
            )
        )
    )
    return {row[0] for row in res.all()}


def build_post_share_url(post_id: int) -> str:
    return f"{settings.public_base_url}/p/{post_id}"


def _normalize_post_attachments(post: Post) -> list[dict]:
    raw = getattr(post, "attachments", None)
    if isinstance(raw, list) and len(raw) > 0:
        return raw
    if post.image_url:
        return [
            {
                "url": post.image_url,
                "type": "image",
                "name": None,
                "mime_type": None,
                "size": None,
            }
        ]
    return []


def _serialize_repost(repost: Optional[Post]) -> Optional[dict]:
    if repost is None:
        return None
    return {
        "id": repost.id,
        "title": repost.title,
        "content": repost.content,
        "post_type": repost.post_type or "insight",
        "image_url": repost.image_url,
        "attachments": _normalize_post_attachments(repost),
        "hashtags": parse_hashtags_list(repost.hashtags),
        "published_at": repost.published_at,
        "share_url": build_post_share_url(repost.id),
        "user": user_to_summary(repost.user),
    }


async def hydrate_posts(
    db: AsyncSession, posts: List[Post], viewer_id: Optional[int]
) -> List[dict]:
    """Serialize posts with batched `is_liked` and `is_bookmarked` lookups (zero N+1)."""
    if not posts:
        return []

    post_ids = [p.id for p in posts]
    liked_ids: set[int] = set()
    bookmarked_ids: set[int] = set()

    if viewer_id is not None:
        liked_res = await db.execute(
            select(likes_table.c.post_id).where(
                and_(
                    likes_table.c.user_id == viewer_id,
                    likes_table.c.post_id.in_(post_ids),
                )
            )
        )
        liked_ids = {row[0] for row in liked_res.all()}

        bookmarked_res = await db.execute(
            select(bookmarks_table.c.post_id).where(
                and_(
                    bookmarks_table.c.user_id == viewer_id,
                    bookmarks_table.c.post_id.in_(post_ids),
                )
            )
        )
        bookmarked_ids = {row[0] for row in bookmarked_res.all()}

    formatted = []
    for p in posts:
        likes_count = int(p.ratings or 0)
        formatted.append(
            {
                "id": p.id,
                "title": p.title,
                "content": p.content,
                "post_type": p.post_type or "insight",
                "visibility": p.visibility or "public",
                "published": bool(p.published),
                "published_at": p.published_at,
                "image_url": p.image_url,
                "attachments": _normalize_post_attachments(p),
                "hashtags": p.hashtags,
                "ratings": likes_count,
                "likes_count": likes_count,
                "comments_count": int(p.comments_count or 0),
                "bookmarks_count": int(p.bookmarks_count or 0),
                "reposts_count": int(p.reposts_count or 0),
                "is_liked": p.id in liked_ids,
                "is_bookmarked": p.id in bookmarked_ids,
                "share_url": build_post_share_url(p.id),
                "user_id": p.user_id,
                "user": user_to_summary(p.user),
                "repost_of": _serialize_repost(getattr(p, "repost_of", None)),
            }
        )
    return formatted

from collections import Counter
from typing import Optional

from fastapi import APIRouter, Depends, Query, status
from sqlalchemy import and_, or_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.auth import get_optional_current_user
from app.database import get_db
from app.models import Post, User
from app.schema import normalize_open_to
from app.services.serializers import (
    get_accepted_following_ids,
    get_blocked_user_ids,
    parse_hashtags_list,
    user_to_summary,
)

router = APIRouter(tags=["Explore"])


@router.get("/explore/trending", status_code=status.HTTP_200_OK)
async def get_trending_explore(
    db: AsyncSession = Depends(get_db),
    current_user: User | None = Depends(get_optional_current_user),
):
    """Return live trending niche hashtags and recommended creators from Postgres."""
    posts_res = await db.execute(
        select(Post.hashtags)
        .join(User, Post.user_id == User.id)
        .where(
            and_(
                Post.published.is_(True),
                Post.visibility == "public",
                User.is_private.is_(False),
            )
        )
        .order_by(Post.id.desc())
        .limit(200)
    )
    tag_counter: Counter[str] = Counter()
    canonical: dict[str, str] = {}
    for (raw_tags,) in posts_res.all():
        for tag in parse_hashtags_list(raw_tags):
            key = tag.lower()
            canonical.setdefault(key, tag)
            tag_counter[key] += 1

    trending_hashtags = [
        {"tag": canonical[k], "posts_count": count}
        for k, count in tag_counter.most_common(12)
    ]

    excluded_ids: set[int] = set()
    viewer_tags: set[str] = set()
    if current_user is not None:
        excluded_ids.add(current_user.id)
        excluded_ids |= await get_blocked_user_ids(db, current_user.id)
        excluded_ids |= await get_accepted_following_ids(db, current_user.id)
        viewer_tags = {t.lower() for t in parse_hashtags_list(current_user.preferred_hashtags)}

    users_stmt = select(User)
    if excluded_ids:
        users_stmt = users_stmt.where(~User.id.in_(excluded_ids))
    candidates = list((await db.execute(users_stmt.limit(40))).scalars().all())

    def _creator_score(u: User) -> tuple[int, int]:
        u_tags = {t.lower() for t in parse_hashtags_list(u.preferred_hashtags)}
        overlap = len(viewer_tags & u_tags) if viewer_tags else 0
        profile_richness = int(bool(u.headline)) + int(bool(u.bio)) + int(bool(u.skills))
        return (overlap, profile_richness)

    candidates.sort(key=_creator_score, reverse=True)
    suggested_users = [user_to_summary(u) for u in candidates[:10]]

    return {
        "trending_hashtags": trending_hashtags,
        "suggested_users": suggested_users,
    }


@router.get("/explore/people", status_code=status.HTTP_200_OK)
async def discover_people(
    open_to: Optional[str] = Query(None),
    skill: Optional[str] = Query(None),
    hashtag: Optional[str] = Query(None),
    q: Optional[str] = Query(None),
    limit: int = Query(20, ge=1, le=50),
    db: AsyncSession = Depends(get_db),
    current_user: User | None = Depends(get_optional_current_user),
):
    """Discover builders, mentors, and collaborators filtered by craft signals."""
    excluded_ids: set[int] = set()
    if current_user is not None:
        excluded_ids.add(current_user.id)
        excluded_ids |= await get_blocked_user_ids(db, current_user.id)

    stmt = select(User)
    if excluded_ids:
        stmt = stmt.where(~User.id.in_(excluded_ids))

    if open_to and open_to.lower() != "all":
        normalized_open_to = normalize_open_to(open_to)
        if normalized_open_to:
            stmt = stmt.where(User.open_to == normalized_open_to)

    if hashtag and hashtag.strip():
        clean_tag = hashtag.strip().lstrip("#")
        stmt = stmt.where(User.preferred_hashtags.ilike(f"%{clean_tag}%"))

    if q and q.strip():
        pattern = f"%{q.strip()}%"
        stmt = stmt.where(
            or_(
                User.username.ilike(pattern),
                User.name.ilike(pattern),
                User.headline.ilike(pattern),
                User.bio.ilike(pattern),
                User.location.ilike(pattern),
            )
        )

    candidates = list((await db.execute(stmt.limit(100))).scalars().all())
    if skill and skill.strip():
        skill_lower = skill.strip().lower()
        candidates = [
            u
            for u in candidates
            if any(skill_lower in s.lower() for s in (u.skills or []))
        ]

    return {"people": [user_to_summary(u) for u in candidates[:limit]]}

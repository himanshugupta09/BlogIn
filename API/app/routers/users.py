from fastapi import APIRouter, BackgroundTasks, Body, Depends, HTTPException, Query, status
from sqlalchemy import and_, delete, func, or_, select, update
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.orm import selectinload

from app.auth import get_current_user, get_optional_current_user
from app.database import get_db
from app.models import (
    DeviceToken,
    Notification,
    Post,
    User,
    UserProject,
    followers_table,
    user_blocks_table,
    utcnow,
)
from app.schema import (
    DeviceTokenCreate,
    FollowRequestInput,
    HashtagsUpdate,
    ProfileUpdate,
    UserProjectCreate,
)
from app.services.push_dispatcher import (
    dispatch_push_and_firestore_event,
    fetch_user_device_tokens,
)
from app.services.serializers import (
    build_user_profile_dict,
    can_view_private_user,
    get_blocked_user_ids,
    get_follow_and_block_state,
    hydrate_posts,
    serialize_hashtags_str,
    user_to_summary,
)

router = APIRouter(tags=["Users & Social Graph"])


async def _find_user_by_username(db: AsyncSession, username: str) -> User:
    result = await db.execute(
        select(User).where(func.lower(User.username) == username.strip().lower())
    )
    user = result.scalar_one_or_none()
    if not user:
        raise HTTPException(status_code=404, detail="User not found")
    return user


@router.get("/users/me", status_code=status.HTTP_200_OK)
async def get_logged_in_user_profile(
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    return await build_user_profile_dict(
        db, current_user, current_user.id, include_email=True
    )


async def _update_my_profile(
    profile_data: ProfileUpdate,
    db: AsyncSession,
    current_user: User,
) -> dict:
    if profile_data.username:
        normalized_username = profile_data.username.strip().lower()
        if normalized_username != current_user.username.lower():
            existing_user = (
                await db.execute(
                    select(User).where(func.lower(User.username) == normalized_username)
                )
            ).scalar_one_or_none()
            if existing_user:
                raise HTTPException(
                    status_code=status.HTTP_400_BAD_REQUEST,
                    detail="Username is already taken by another user.",
                )
            current_user.username = normalized_username

    if profile_data.name is not None:
        current_user.name = profile_data.name.strip()
    if profile_data.bio is not None:
        current_user.bio = profile_data.bio
    if profile_data.profile_pic is not None:
        current_user.profile_pic = profile_data.profile_pic
    if profile_data.is_private is not None:
        current_user.is_private = profile_data.is_private
    if profile_data.headline is not None:
        current_user.headline = profile_data.headline
    if profile_data.location is not None:
        current_user.location = profile_data.location
    if "open_to" in profile_data.model_fields_set:
        current_user.open_to = (
            None if profile_data.open_to in (None, "none") else profile_data.open_to
        )
    if profile_data.website_url is not None:
        current_user.website_url = profile_data.website_url
    if profile_data.github_url is not None:
        current_user.github_url = profile_data.github_url
    if profile_data.linkedin_url is not None:
        current_user.linkedin_url = profile_data.linkedin_url
    if profile_data.skills is not None:
        current_user.skills = [s.strip() for s in profile_data.skills if s.strip()]
    if profile_data.preferred_hashtags is not None:
        current_user.preferred_hashtags = serialize_hashtags_str(
            profile_data.preferred_hashtags
        )

    await db.commit()
    await db.refresh(current_user)
    user_dict = await build_user_profile_dict(
        db, current_user, current_user.id, include_email=True
    )
    return {"message": "Profile updated successfully", "user": user_dict}


@router.put("/users/me/profile", status_code=status.HTTP_200_OK)
async def update_user_profile(
    profile_data: ProfileUpdate,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    return await _update_my_profile(profile_data, db, current_user)


@router.put("/users/me", status_code=status.HTTP_200_OK)
async def update_user_profile_alias(
    profile_data: ProfileUpdate,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    return await _update_my_profile(profile_data, db, current_user)


@router.put("/users/me/hashtags", status_code=status.HTTP_200_OK)
async def update_preferred_hashtags(
    payload: HashtagsUpdate,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    current_user.preferred_hashtags = serialize_hashtags_str(payload.hashtags)
    await db.commit()
    await db.refresh(current_user)
    profile = await build_user_profile_dict(
        db, current_user, current_user.id, include_email=True
    )
    return {
        "message": "Preferred hashtags updated.",
        **profile,
    }


@router.post("/users/me/projects", status_code=status.HTTP_201_CREATED)
async def add_project(
    payload: UserProjectCreate,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    project = UserProject(
        user_id=current_user.id,
        title=payload.title.strip(),
        summary=payload.summary.strip(),
        tech_tags=[t.strip() for t in payload.tech_tags if t.strip()],
        link_url=payload.link_url,
    )
    db.add(project)
    await db.commit()
    await db.refresh(project)
    return {
        "id": project.id,
        "title": project.title,
        "summary": project.summary,
        "tech_tags": project.tech_tags or [],
        "link_url": project.link_url,
        "created_at": project.created_at,
    }


@router.delete("/users/me/projects/{project_id}", status_code=status.HTTP_200_OK)
async def delete_project(
    project_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    project = (
        await db.execute(
            select(UserProject).where(
                and_(
                    UserProject.id == project_id,
                    UserProject.user_id == current_user.id,
                )
            )
        )
    ).scalar_one_or_none()
    if not project:
        raise HTTPException(status_code=404, detail="Project not found")
    await db.delete(project)
    await db.commit()
    return {"message": "Project deleted"}


@router.post("/users/me/devices", status_code=status.HTTP_200_OK)
async def register_device_token(
    payload: DeviceTokenCreate,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    existing = (
        await db.execute(
            select(DeviceToken).where(DeviceToken.token == payload.token)
        )
    ).scalar_one_or_none()
    if existing:
        existing.user_id = current_user.id
        existing.platform = payload.platform
        existing.updated_at = utcnow()
    else:
        db.add(
            DeviceToken(
                user_id=current_user.id,
                token=payload.token,
                platform=payload.platform,
            )
        )
    await db.commit()
    return {"message": "Device token registered"}


@router.get("/users/me/follow-requests", status_code=status.HTTP_200_OK)
async def get_pending_follow_requests(
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    rows = (
        await db.execute(
            select(
                followers_table.c.follower_id,
                followers_table.c.kind,
                followers_table.c.note,
                followers_table.c.created_at,
            )
            .where(
                and_(
                    followers_table.c.followed_id == current_user.id,
                    followers_table.c.status == "pending",
                )
            )
            .order_by(followers_table.c.created_at.desc())
        )
    ).all()

    if not rows:
        return {"requests": []}

    requester_ids = [r.follower_id for r in rows]
    users_res = await db.execute(select(User).where(User.id.in_(requester_ids)))
    users_by_id = {u.id: u for u in users_res.scalars().all()}

    requests = []
    for r in rows:
        requester = users_by_id.get(r.follower_id)
        if requester:
            requests.append(
                {
                    "id": requester.id,
                    "requester": user_to_summary(requester),
                    "kind": r.kind or "follow",
                    "note": r.note,
                    "created_at": r.created_at,
                    "status": "pending",
                }
            )
    return {"requests": requests}


@router.get("/users/search", status_code=status.HTTP_200_OK)
async def search_users(
    query: str = Query(..., min_length=0),
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    cleaned = query.strip()
    if not cleaned:
        return {"users": []}

    blocked_ids = await get_blocked_user_ids(db, current_user.id)
    pattern = f"%{cleaned}%"
    stmt = select(User).where(
        or_(
            User.username.ilike(pattern),
            User.name.ilike(pattern),
            User.headline.ilike(pattern),
            User.bio.ilike(pattern),
            User.preferred_hashtags.ilike(pattern),
        )
    )
    if blocked_ids:
        stmt = stmt.where(~User.id.in_(blocked_ids))

    users = (await db.execute(stmt.limit(20))).scalars().all()
    return {"users": [user_to_summary(u) for u in users]}


@router.post("/users/requests/{follower_id}/accept", status_code=status.HTTP_200_OK)
async def accept_follow_request(
    follower_id: int,
    background_tasks: BackgroundTasks,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    result = await db.execute(
        update(followers_table)
        .where(
            and_(
                followers_table.c.follower_id == follower_id,
                followers_table.c.followed_id == current_user.id,
                followers_table.c.status == "pending",
            )
        )
        .values(status="accepted")
    )
    if result.rowcount == 0:
        raise HTTPException(status_code=404, detail="Pending follow request not found.")

    notif = Notification(
        recipient_id=follower_id,
        actor_id=current_user.id,
        type="follow_accepted",
        entity_id=current_user.id,
        message=f"@{current_user.username} accepted your follow request!",
    )
    db.add(notif)
    await db.commit()

    tokens = await fetch_user_device_tokens(db, follower_id)
    background_tasks.add_task(
        dispatch_push_and_firestore_event,
        follower_id,
        tokens,
        "Request accepted",
        notif.message,
        "follow_accepted",
        {
            "type": "follow_accepted",
            "actor": current_user.username,
            "entity_id": str(current_user.id),
        },
    )
    return {"message": "Follow request accepted."}


@router.post("/users/requests/{follower_id}/decline", status_code=status.HTTP_200_OK)
async def decline_follow_request(
    follower_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    result = await db.execute(
        delete(followers_table).where(
            and_(
                followers_table.c.follower_id == follower_id,
                followers_table.c.followed_id == current_user.id,
                followers_table.c.status == "pending",
            )
        )
    )
    if result.rowcount == 0:
        raise HTTPException(status_code=404, detail="Pending follow request not found.")
    await db.commit()
    return {"message": "Follow request declined."}


@router.get("/users/{username}/profile", status_code=status.HTTP_200_OK)
async def get_user_profile(
    username: str,
    db: AsyncSession = Depends(get_db),
    current_user: User | None = Depends(get_optional_current_user),
):
    target_user = await _find_user_by_username(db, username)
    viewer_id = current_user.id if current_user else None
    return await build_user_profile_dict(db, target_user, viewer_id)


@router.get("/users/{username}/posts", status_code=status.HTTP_200_OK)
async def get_user_posts(
    username: str,
    cursor: int | None = Query(None),
    limit: int = Query(10, ge=1, le=50),
    db: AsyncSession = Depends(get_db),
    current_user: User | None = Depends(get_optional_current_user),
):
    target_user = await _find_user_by_username(db, username)
    viewer_id = current_user.id if current_user else None
    allowed = await can_view_private_user(db, viewer_id, target_user)
    if not allowed:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="This account is private.",
        )

    stmt = (
        select(Post)
        .options(
            selectinload(Post.user),
            selectinload(Post.repost_of).selectinload(Post.user),
        )
        .where(and_(Post.user_id == target_user.id, Post.published.is_(True)))
    )
    if viewer_id != target_user.id:
        is_following, _, _, _ = await get_follow_and_block_state(
            db, viewer_id, target_user.id
        )
        if not is_following:
            stmt = stmt.where(Post.visibility == "public")

    if cursor is not None:
        stmt = stmt.where(Post.id < cursor)

    posts = (
        (await db.execute(stmt.order_by(Post.id.desc()).limit(limit))).scalars().all()
    )
    data = await hydrate_posts(db, list(posts), viewer_id)
    next_cursor = data[-1]["id"] if len(data) == limit else None
    return {"data": data, "next_cursor": next_cursor}


@router.get("/users/{username}/followers", status_code=status.HTTP_200_OK)
async def get_followers_list(
    username: str,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    target_user = await _find_user_by_username(db, username)
    if not await can_view_private_user(db, current_user.id, target_user):
        raise HTTPException(status_code=403, detail="This account is private.")

    follower_ids = [
        row[0]
        for row in (
            await db.execute(
                select(followers_table.c.follower_id).where(
                    and_(
                        followers_table.c.followed_id == target_user.id,
                        followers_table.c.status == "accepted",
                    )
                )
            )
        ).all()
    ]
    if not follower_ids:
        return {"followers": []}

    followers = (
        (await db.execute(select(User).where(User.id.in_(follower_ids)))).scalars().all()
    )
    return {"followers": [user_to_summary(u) for u in followers]}


@router.get("/users/{username}/following", status_code=status.HTTP_200_OK)
async def get_following_list(
    username: str,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    target_user = await _find_user_by_username(db, username)
    if not await can_view_private_user(db, current_user.id, target_user):
        raise HTTPException(status_code=403, detail="This account is private.")

    followed_ids = [
        row[0]
        for row in (
            await db.execute(
                select(followers_table.c.followed_id).where(
                    and_(
                        followers_table.c.follower_id == target_user.id,
                        followers_table.c.status == "accepted",
                    )
                )
            )
        ).all()
    ]
    if not followed_ids:
        return {"following": []}

    following = (
        (await db.execute(select(User).where(User.id.in_(followed_ids)))).scalars().all()
    )
    return {"following": [user_to_summary(u) for u in following]}


@router.post("/users/{user_id}/follow", status_code=status.HTTP_200_OK)
async def follow_user(
    user_id: int,
    background_tasks: BackgroundTasks,
    payload: FollowRequestInput | None = Body(default=None),
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    if current_user.id == user_id:
        raise HTTPException(status_code=400, detail="You cannot follow yourself.")

    target_user = (
        await db.execute(select(User).where(User.id == user_id))
    ).scalar_one_or_none()
    if not target_user:
        raise HTTPException(status_code=404, detail="User not found")

    _, _, _, is_blocked = await get_follow_and_block_state(
        db, current_user.id, target_user.id
    )
    if is_blocked:
        raise HTTPException(
            status_code=403, detail="Unable to follow this user due to block settings."
        )

    existing = (
        await db.execute(
            select(followers_table.c.status).where(
                and_(
                    followers_table.c.follower_id == current_user.id,
                    followers_table.c.followed_id == user_id,
                )
            )
        )
    ).first()

    if existing:
        if existing.status == "pending":
            return {
                "message": "Follow request already sent and is pending.",
                "status": "pending",
            }
        return {
            "message": "You are already following this user.",
            "status": "accepted",
        }

    kind = payload.kind if payload else "follow"
    note = payload.note.strip() if payload and payload.note else None
    new_status = "pending" if (target_user.is_private or kind == "connect") else "accepted"

    await db.execute(
        followers_table.insert().values(
            follower_id=current_user.id,
            followed_id=user_id,
            status=new_status,
            kind=kind,
            note=note,
        )
    )

    notif_type = "follow_request" if new_status == "pending" else "new_follower"
    notif_msg = (
        f"@{current_user.username} sent a {kind} request."
        if new_status == "pending"
        else f"@{current_user.username} started following you."
    )
    db.add(
        Notification(
            recipient_id=user_id,
            actor_id=current_user.id,
            type=notif_type,
            entity_id=current_user.id,
            message=notif_msg,
        )
    )
    await db.commit()

    tokens = await fetch_user_device_tokens(db, user_id)
    background_tasks.add_task(
        dispatch_push_and_firestore_event,
        user_id,
        tokens,
        "New follow request" if new_status == "pending" else "New follower",
        notif_msg,
        notif_type,
        {
            "type": notif_type,
            "actor": current_user.username,
            "entity_id": str(current_user.id),
        },
    )

    if new_status == "pending":
        return {
            "message": "Follow request sent.",
            "status": "pending",
        }
    return {
        "message": f"Successfully started following {target_user.username}",
        "status": "accepted",
    }


@router.delete("/users/{user_id}/follow", status_code=status.HTTP_200_OK)
async def unfollow_user(
    user_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    target_user = (
        await db.execute(select(User).where(User.id == user_id))
    ).scalar_one_or_none()
    if not target_user:
        raise HTTPException(status_code=404, detail="User not found")

    result = await db.execute(
        delete(followers_table).where(
            and_(
                followers_table.c.follower_id == current_user.id,
                followers_table.c.followed_id == user_id,
            )
        )
    )
    await db.commit()

    if result.rowcount:
        return {"message": f"You unfollowed @{target_user.username}."}
    return {"message": "You are not following this user."}


@router.post("/users/{user_id}/block", status_code=status.HTTP_200_OK)
async def block_user(
    user_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    if current_user.id == user_id:
        raise HTTPException(status_code=400, detail="You cannot block yourself.")

    target_user = (
        await db.execute(select(User).where(User.id == user_id))
    ).scalar_one_or_none()
    if not target_user:
        raise HTTPException(status_code=404, detail="User not found")

    existing = (
        await db.execute(
            select(user_blocks_table.c.blocker_id).where(
                and_(
                    user_blocks_table.c.blocker_id == current_user.id,
                    user_blocks_table.c.blocked_id == user_id,
                )
            )
        )
    ).first()
    if not existing:
        await db.execute(
            user_blocks_table.insert().values(
                blocker_id=current_user.id, blocked_id=user_id
            )
        )

    await db.execute(
        delete(followers_table).where(
            or_(
                and_(
                    followers_table.c.follower_id == current_user.id,
                    followers_table.c.followed_id == user_id,
                ),
                and_(
                    followers_table.c.follower_id == user_id,
                    followers_table.c.followed_id == current_user.id,
                ),
            )
        )
    )
    await db.commit()
    return {"message": f"Blocked @{target_user.username}"}


@router.delete("/users/{user_id}/block", status_code=status.HTTP_200_OK)
async def unblock_user(
    user_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    await db.execute(
        delete(user_blocks_table).where(
            and_(
                user_blocks_table.c.blocker_id == current_user.id,
                user_blocks_table.c.blocked_id == user_id,
            )
        )
    )
    await db.commit()
    return {"message": "User unblocked"}

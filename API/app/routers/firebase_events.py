from typing import Optional

from fastapi import APIRouter, BackgroundTasks, Depends, HTTPException, Query, status
from pydantic import BaseModel, Field
from sqlalchemy import and_, delete, or_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.auth import get_current_user
from app.core.firebase_service import (
    create_firebase_custom_token,
    is_firebase_configured,
)
from app.database import get_db
from app.models import DeviceToken, User, followers_table
from app.services.push_dispatcher import (
    dispatch_push_and_firestore_event,
    fetch_user_device_tokens,
)
from app.services.serializers import (
    get_blocked_user_ids,
    get_follow_and_block_state,
    user_to_summary,
)

router = APIRouter(tags=["Firebase Realtime & Chat"])


class ChatNotifyRequest(BaseModel):
    recipient_id: int
    conversation_id: str = Field(..., min_length=1, max_length=160)
    message_preview: str = Field(..., min_length=1, max_length=240)
    has_attachments: bool = False


class ChatDeleteSyncRequest(BaseModel):
    recipient_id: int
    conversation_id: str = Field(..., min_length=1, max_length=160)
    message_id: str = Field(..., min_length=1, max_length=160)


@router.post("/auth/firebase-token", status_code=status.HTTP_200_OK)
async def mint_firebase_token(
    current_user: User = Depends(get_current_user),
):
    """Mint a Firebase Custom Auth token bound to Postgres user.id (`uid = str(user.id)`)."""
    if not is_firebase_configured():
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="Firebase is not configured on the server.",
        )

    token = create_firebase_custom_token(
        user_id=current_user.id,
        extra_claims={
            "username": current_user.username,
            "name": current_user.name or current_user.username,
        },
    )
    return {
        "firebase_token": token,
        "uid": str(current_user.id),
        "username": current_user.username,
    }


@router.get("/users/me/devices", status_code=status.HTTP_200_OK)
async def list_my_devices(
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    devices = (
        await db.execute(
            select(DeviceToken).where(DeviceToken.user_id == current_user.id)
        )
    ).scalars().all()
    return {
        "devices": [
            {
                "id": d.id,
                "token": d.token,
                "platform": d.platform,
                "updated_at": d.updated_at,
            }
            for d in devices
        ]
    }


@router.delete("/users/me/devices", status_code=status.HTTP_200_OK)
async def unregister_device_token(
    token: str = Query(..., min_length=10),
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    await db.execute(
        delete(DeviceToken).where(
            and_(
                DeviceToken.user_id == current_user.id,
                DeviceToken.token == token,
            )
        )
    )
    await db.commit()
    return {"message": "Device token removed"}


@router.post("/chat/notify", status_code=status.HTTP_200_OK)
async def notify_chat_message(
    payload: ChatNotifyRequest,
    background_tasks: BackgroundTasks,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Trigger FCM push + live Firestore event after a participant sends a Firestore DM."""
    if payload.recipient_id == current_user.id:
        raise HTTPException(status_code=400, detail="Cannot notify yourself.")

    recipient = (
        await db.execute(select(User).where(User.id == payload.recipient_id))
    ).scalar_one_or_none()
    if not recipient:
        raise HTTPException(status_code=404, detail="Recipient user not found.")

    _, _, _, is_blocked = await get_follow_and_block_state(
        db, current_user.id, recipient.id
    )
    if is_blocked:
        raise HTTPException(
            status_code=403, detail="Cannot message this user due to block settings."
        )

    tokens = await fetch_user_device_tokens(db, recipient.id)
    preview = payload.message_preview.strip()[:140]
    sender_display = current_user.name or f"@{current_user.username}"

    background_tasks.add_task(
        dispatch_push_and_firestore_event,
        recipient.id,
        tokens,
        sender_display,
        preview,
        "chat_message",
        {
            "type": "chat_message",
            "conversation_id": payload.conversation_id,
            "sender_id": str(current_user.id),
            "sender_username": current_user.username,
        },
    )
    return {"message": "Notification queued", "tokens_targeted": len(tokens)}


@router.post("/chat/message-deleted", status_code=status.HTTP_200_OK)
async def sync_chat_message_deleted(
    payload: ChatDeleteSyncRequest,
    background_tasks: BackgroundTasks,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Emit a real-time sync event when a user deletes a DM for everyone."""
    if payload.recipient_id == current_user.id:
        raise HTTPException(status_code=400, detail="Invalid recipient_id.")

    _, _, _, is_blocked = await get_follow_and_block_state(
        db, current_user.id, payload.recipient_id
    )
    if is_blocked:
        raise HTTPException(status_code=403, detail="Action blocked.")

    background_tasks.add_task(
        dispatch_push_and_firestore_event,
        payload.recipient_id,
        [],
        "Message deleted",
        f"@{current_user.username} deleted a message",
        "chat_message_deleted",
        {
            "type": "chat_message_deleted",
            "conversation_id": payload.conversation_id,
            "message_id": payload.message_id,
            "sender_id": str(current_user.id),
        },
    )
    return {"message": "Delete sync event queued"}


@router.get("/chat/contacts", status_code=status.HTTP_200_OK)
async def get_chat_contacts(
    q: Optional[str] = Query(None),
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    """Return accepted connections/following and searchable non-blocked users for chat."""
    blocked_ids = await get_blocked_user_ids(db, current_user.id)
    excluded = blocked_ids | {current_user.id}

    if q and q.strip():
        pattern = f"%{q.strip()}%"
        stmt = (
            select(User)
            .where(~User.id.in_(excluded))
            .where(
                or_(
                    User.username.ilike(pattern),
                    User.name.ilike(pattern),
                    User.headline.ilike(pattern),
                )
            )
            .limit(20)
        )
        users = list((await db.execute(stmt)).scalars().all())
        return {"contacts": [user_to_summary(u) for u in users]}

    conn_rows = (
        await db.execute(
            select(
                followers_table.c.follower_id, followers_table.c.followed_id
            ).where(
                and_(
                    followers_table.c.status == "accepted",
                    or_(
                        followers_table.c.follower_id == current_user.id,
                        followers_table.c.followed_id == current_user.id,
                    ),
                )
            )
        )
    ).all()

    contact_ids = {
        followed_id if follower_id == current_user.id else follower_id
        for follower_id, followed_id in conn_rows
    } - excluded

    if not contact_ids:
        return {"contacts": []}

    contacts = list(
        (await db.execute(select(User).where(User.id.in_(contact_ids)).limit(30)))
        .scalars()
        .all()
    )
    return {"contacts": [user_to_summary(u) for u in contacts]}

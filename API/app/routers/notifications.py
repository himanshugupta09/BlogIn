from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import and_, func, select, update
from sqlalchemy.ext.asyncio import AsyncSession

from app.auth import get_current_user
from app.database import get_db
from app.models import Notification, User
from app.services.serializers import user_to_summary

router = APIRouter(tags=["Notifications"])


@router.get("/notifications", status_code=status.HTTP_200_OK)
async def get_my_notifications(
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    notifs = (
        await db.execute(
            select(Notification)
            .where(Notification.recipient_id == current_user.id)
            .order_by(Notification.created_at.desc())
            .limit(30)
        )
    ).scalars().all()

    actor_ids = list({n.actor_id for n in notifs})
    actors_by_id: dict[int, User] = {}
    if actor_ids:
        actors_res = await db.execute(select(User).where(User.id.in_(actor_ids)))
        actors_by_id = {u.id: u for u in actors_res.scalars().all()}

    unread_count = (
        await db.execute(
            select(func.count())
            .select_from(Notification)
            .where(
                and_(
                    Notification.recipient_id == current_user.id,
                    Notification.is_read.is_(False),
                )
            )
        )
    ).scalar() or 0

    return {
        "unread_count": int(unread_count),
        "notifications": [
            {
                "id": n.id,
                "recipient_id": n.recipient_id,
                "actor_id": n.actor_id,
                "type": n.type,
                "message": n.message,
                "entity_id": n.entity_id,
                "is_read": bool(n.is_read),
                "created_at": n.created_at,
                "actor": user_to_summary(actors_by_id.get(n.actor_id)),
            }
            for n in notifs
        ],
    }


@router.post("/notifications/{notif_id}/read", status_code=status.HTTP_200_OK)
async def mark_notification_read(
    notif_id: int,
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    result = await db.execute(
        update(Notification)
        .where(
            and_(
                Notification.id == notif_id,
                Notification.recipient_id == current_user.id,
            )
        )
        .values(is_read=True)
    )
    if result.rowcount == 0:
        raise HTTPException(status_code=404, detail="Notification not found")
    await db.commit()
    return {"message": "Notification marked as read"}


@router.post("/notifications/read-all", status_code=status.HTTP_200_OK)
async def mark_all_notifications_read(
    db: AsyncSession = Depends(get_db),
    current_user: User = Depends(get_current_user),
):
    await db.execute(
        update(Notification)
        .where(
            and_(
                Notification.recipient_id == current_user.id,
                Notification.is_read.is_(False),
            )
        )
        .values(is_read=True)
    )
    await db.commit()
    return {"message": "All notifications marked as read"}

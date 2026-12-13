import asyncio
import logging
from typing import Dict, List, Optional

from sqlalchemy import delete, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.core.firebase_service import (
    emit_firestore_event,
    is_firebase_configured,
    send_fcm_multicast,
)
from app.database import AsyncSessionLocal
from app.models import DeviceToken
from app.services.serializers import trigger_ws_alert

logger = logging.getLogger(__name__)


async def fetch_user_device_tokens(db: AsyncSession, user_id: int) -> List[str]:
    res = await db.execute(
        select(DeviceToken.token).where(DeviceToken.user_id == user_id)
    )
    return [row[0] for row in res.all() if row[0]]


async def _prune_dead_tokens(dead_tokens: List[str]) -> None:
    if not dead_tokens:
        return
    try:
        async with AsyncSessionLocal() as session:
            await session.execute(
                delete(DeviceToken).where(DeviceToken.token.in_(dead_tokens))
            )
            await session.commit()
    except Exception as exc:
        logger.warning("Failed pruning stale FCM tokens: %s", exc)


async def dispatch_push_and_firestore_event(
    recipient_id: int,
    tokens: List[str],
    title: str,
    body: str,
    event_type: str,
    data: Optional[Dict[str, str]] = None,
) -> None:
    """Deliver real-time notification via WS, FCM push, and Firestore event stream."""
    ws_payload = {
        "type": event_type,
        "title": title,
        "message": body,
        **(data or {}),
    }
    trigger_ws_alert(recipient_id, ws_payload)

    if not is_firebase_configured():
        return

    if tokens:
        try:
            dead_tokens = await asyncio.to_thread(
                send_fcm_multicast, tokens, title, body, data
            )
            if dead_tokens:
                await _prune_dead_tokens(dead_tokens)
        except Exception as exc:
            logger.warning("FCM multicast failed: %s", exc)

    try:
        await asyncio.to_thread(
            emit_firestore_event,
            recipient_id,
            {
                "type": event_type,
                "title": title,
                "message": body,
                "data": data or {},
            },
        )
    except Exception as exc:
        logger.warning("Firestore event dispatch failed: %s", exc)

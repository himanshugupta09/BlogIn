import base64
import json
import logging
from pathlib import Path
from typing import Any, Dict, List, Optional

import firebase_admin
from firebase_admin import auth as fb_auth
from firebase_admin import credentials, firestore, messaging

from app.core.config import settings

logger = logging.getLogger(__name__)

_firebase_app: Optional[firebase_admin.App] = None


def _parse_service_account_payload(raw: str) -> dict:
    trimmed = raw.strip()
    if (
        len(trimmed) >= 2
        and trimmed[0] == trimmed[-1]
        and trimmed[0] in {'"', "'"}
    ):
        trimmed = trimmed[1:-1].strip()

    if trimmed.startswith("{"):
        return json.loads(trimmed)

    # Check base64/path safely: long base64 strings exceed OS filename limits
    # (Errno 36 ENAMETOOLONG on Linux) when passed to Path.is_file().
    if len(trimmed) < 255 and "\n" not in trimmed and "\r" not in trimmed:
        try:
            path = Path(trimmed)
            if path.is_file():
                return json.loads(path.read_text(encoding="utf-8"))
        except OSError:
            pass

    decoded = base64.b64decode(trimmed).decode("utf-8")
    return json.loads(decoded)


def is_firebase_configured() -> bool:
    return bool(settings.FIREBASE_SERVICE_ACCOUNT_JSON and settings.FIREBASE_SERVICE_ACCOUNT_JSON.strip())


def get_firebase_app() -> Optional[firebase_admin.App]:
    global _firebase_app
    if _firebase_app is not None:
        return _firebase_app
    if not is_firebase_configured():
        return None

    try:
        _firebase_app = firebase_admin.get_app()
        return _firebase_app
    except ValueError:
        pass

    info = _parse_service_account_payload(settings.FIREBASE_SERVICE_ACCOUNT_JSON or "")
    cred = credentials.Certificate(info)
    _firebase_app = firebase_admin.initialize_app(cred)
    return _firebase_app


def create_firebase_custom_token(
    user_id: int, extra_claims: Optional[Dict[str, Any]] = None
) -> str:
    app = get_firebase_app()
    if app is None:
        raise RuntimeError("Firebase service account is not configured.")
    raw_token = fb_auth.create_custom_token(
        str(user_id), developer_claims=extra_claims or {}, app=app
    )
    return raw_token.decode("utf-8") if isinstance(raw_token, bytes) else str(raw_token)


def send_fcm_multicast(
    tokens: List[str],
    title: str,
    body: str,
    data: Optional[Dict[str, str]] = None,
) -> List[str]:
    """Send an FCM multicast notification and return any dead/unregistered tokens."""
    if not tokens:
        return []
    app = get_firebase_app()
    if app is None:
        return []

    string_data = {str(k): str(v) for k, v in (data or {}).items()}
    android_cfg = messaging.AndroidConfig(
        priority="high",
        notification=messaging.AndroidNotification(
            channel_id="blogram_default",
            sound="default",
            default_sound=True,
            default_vibrate_timings=True,
            priority="high",
        ),
    )
    notif_cfg = messaging.Notification(title=title, body=body)
    messages = [
        messaging.Message(
            token=tok,
            notification=notif_cfg,
            data=string_data,
            android=android_cfg,
        )
        for tok in tokens[:500]
    ]

    response = messaging.send_each(messages, app=app)
    dead_tokens: List[str] = []
    for idx, send_resp in enumerate(response.responses):
        if not send_resp.success and send_resp.exception is not None:
            code = getattr(send_resp.exception, "code", "") or ""
            msg = str(send_resp.exception).lower()
            if (
                "registration-token-not-registered" in msg
                or "unregistered" in msg
                or "invalid-argument" in msg
                or code in {"UNREGISTERED", "INVALID_ARGUMENT", "SENDER_ID_MISMATCH"}
            ):
                dead_tokens.append(tokens[idx])
    return dead_tokens


def emit_firestore_event(recipient_id: int, event_payload: Dict[str, Any]) -> None:
    """Write a real-time event doc to Firestore `user_events/{uid}/events` (best-effort)."""
    app = get_firebase_app()
    if app is None:
        return
    try:
        db = firestore.client(app=app)
        payload = dict(event_payload)
        payload["createdAt"] = firestore.SERVER_TIMESTAMP
        payload["read"] = False
        db.collection("user_events").document(str(recipient_id)).collection("events").add(
            payload
        )
    except Exception as exc:
        logger.warning("Firestore event write failed: %s", exc)

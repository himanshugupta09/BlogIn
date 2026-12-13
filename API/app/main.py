from fastapi import Depends, FastAPI, Query, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from fastapi.staticfiles import StaticFiles
from jose import JWTError
from sqlalchemy import text
from sqlalchemy.ext.asyncio import AsyncSession

from app.auth import decode_token
from app.core.config import settings
from app.core.firebase_service import is_firebase_configured
from app.core.storage import (
    is_cloudinary_configured,
    is_direct_upload_configured,
    resolve_upload_dir,
)
from app.database import get_db
from app.routers import (
    auth,
    explore,
    firebase_events,
    media,
    notifications,
    posts,
    users,
)
from app.socket_manager import manager

upload_dir = resolve_upload_dir()

app = FastAPI(title=settings.APP_NAME)

app.mount("/uploads", StaticFiles(directory=str(upload_dir)), name="uploads")

app.include_router(auth.router)
app.include_router(users.router)
app.include_router(posts.router)
app.include_router(notifications.router)
app.include_router(explore.router)
app.include_router(firebase_events.router)
app.include_router(media.router)

cors_origins = settings.cors_origins_list
allow_all_origins = "*" in cors_origins
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"] if allow_all_origins else cors_origins,
    allow_credentials=not allow_all_origins,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.websocket("/ws/notifications")
async def websocket_endpoint(websocket: WebSocket, token: str = Query(...)):
    await websocket.accept()
    try:
        payload = decode_token(token)
        user_id = payload.get("user_id")
        if user_id is None or payload.get("type") == "refresh":
            await websocket.close(code=1008)
            return
        user_id = int(user_id)
    except (JWTError, ValueError, TypeError):
        await websocket.close(code=1008)
        return

    manager.connect(websocket, user_id)
    try:
        while True:
            await websocket.receive_text()
    except WebSocketDisconnect:
        manager.disconnect(user_id, websocket)


@app.get("/health")
async def health_check(db: AsyncSession = Depends(get_db)):
    await db.execute(text("SELECT 1"))
    return {
        "status": "ok",
        "service": settings.APP_NAME,
        "firebase_enabled": is_firebase_configured(),
        "cloudinary_enabled": is_cloudinary_configured(),
        "direct_upload_enabled": is_direct_upload_configured(),
    }


@app.get("/")
async def read_root():
    return {"message": "Radhe Radhe Brijwale", "status": "ok"}

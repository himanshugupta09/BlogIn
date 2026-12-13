---
title: Blogram API
emoji: 🚀
colorFrom: emerald
colorTo: teal
sdk: docker
app_port: 7860
pinned: false
---

# Blogram / BlogIn FastAPI Backend

Production async FastAPI backend for **Blogram / BlogIn Feed** featuring:
- PostgreSQL + SQLAlchemy 2.0 Async + Alembic migrations (`alembic upgrade head`)
- JWT access + refresh token rotation
- LinkedIn-inspired craft profiles, showcase projects, `For You` / `Network` / `Trending` feeds, bookmarks, reposts, and threaded comments
- Multi-attachment uploads (images, video, audio, documents) + chunked resumable upload sessions
- Cloudinary persistent media storage + Firebase Admin custom auth tokens, Firestore live events, and FCM push notifications

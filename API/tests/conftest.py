import os
import tempfile
from pathlib import Path

import pytest
import pytest_asyncio
from httpx import ASGITransport, AsyncClient
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker, create_async_engine

# Configure isolated test environment before importing app modules
_TEST_UPLOAD_DIR = tempfile.mkdtemp(prefix="blogram_test_uploads_")
os.environ.setdefault("JWT_SECRET_KEY", "test-secret-key-for-pytest-only-123456")
os.environ["UPLOAD_DIR"] = _TEST_UPLOAD_DIR

from app.core.config import settings
from app.database import Base, get_db
from app.main import app

settings.UPLOAD_DIR = _TEST_UPLOAD_DIR
settings.JWT_SECRET_KEY = os.environ["JWT_SECRET_KEY"]
settings.CLOUDINARY_URL = None
settings.CLOUDINARY_CLOUD_NAME = None
settings.CLOUDINARY_API_KEY = None
settings.CLOUDINARY_API_SECRET = None
settings.S3_ENDPOINT_URL = None
settings.S3_BUCKET = None
settings.S3_ACCESS_KEY_ID = None
settings.S3_SECRET_ACCESS_KEY = None
settings.S3_PUBLIC_BASE_URL = None
settings.FIREBASE_SERVICE_ACCOUNT_JSON = None


@pytest_asyncio.fixture
async def async_session_maker(tmp_path: Path):
    db_file = tmp_path / "test_blogram.db"
    engine = create_async_engine(
        f"sqlite+aiosqlite:///{db_file.as_posix()}",
        connect_args={"check_same_thread": False},
    )
    async with engine.begin() as conn:
        await conn.run_sync(Base.metadata.create_all)

    session_factory = async_sessionmaker(
        bind=engine, class_=AsyncSession, expire_on_commit=False
    )
    try:
        yield session_factory
    finally:
        await engine.dispose()


@pytest_asyncio.fixture
async def client(async_session_maker):
    async def override_get_db():
        async with async_session_maker() as session:
            yield session

    app.dependency_overrides[get_db] = override_get_db
    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as ac:
        yield ac
    app.dependency_overrides.clear()

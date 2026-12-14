import json
from functools import lru_cache
from pathlib import Path
from typing import List
from urllib.parse import parse_qsl, urlencode, urlparse, urlunparse

from pydantic import model_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

BASE_DIR = Path(__file__).resolve().parents[2]
REPO_ROOT = BASE_DIR.parent


class Settings(BaseSettings):
    """Application settings loaded from environment variables and API/.env."""

    APP_NAME: str = "Blogram / NichePulse API"
    ENVIRONMENT: str = "development"
    DATABASE_URL: str = "postgresql+psycopg://postgres:123456@localhost:5432/fastapi_project"
    DATABASE_URL_UNPOOLED: str | None = None
    JWT_SECRET_KEY: str = "dev-insecure-secret-change-in-production"
    JWT_ALGORITHM: str = "HS256"
    ACCESS_TOKEN_EXPIRE_MINUTES: int = 30
    REFRESH_TOKEN_EXPIRE_MINUTES: int = 60 * 24 * 7
    CORS_ORIGINS: str = "http://localhost:3000,http://localhost:8081,http://19006"
    PUBLIC_APP_BASE_URL: str = "https://blogram-api.onrender.com"
    ADMIN_EMAILS: str = "himanshug092003@gmail.com"
    UPLOAD_DIR: str = "uploads"
    MAX_UPLOAD_MB: int = 5
    MAX_RESUMABLE_UPLOAD_MB: int = 50
    UPLOAD_CHUNK_SIZE_BYTES: int = 1024 * 1024

    # Phase 2 / 3 optional integrations (Cloudinary, S3/R2/B2 & Firebase)
    CLOUDINARY_URL: str | None = None
    CLOUDINARY_CLOUD_NAME: str | None = None
    CLOUDINARY_API_KEY: str | None = None
    CLOUDINARY_API_SECRET: str | None = None
    S3_ENDPOINT_URL: str | None = None
    S3_REGION: str = "auto"
    S3_BUCKET: str | None = None
    S3_ACCESS_KEY_ID: str | None = None
    S3_SECRET_ACCESS_KEY: str | None = None
    S3_PUBLIC_BASE_URL: str | None = None
    FIREBASE_SERVICE_ACCOUNT_JSON: str | None = None

    @model_validator(mode="after")
    def _populate_cloudinary_from_url(self) -> "Settings":
        def _clean(val: str | None) -> str | None:
            if val is None:
                return None
            cleaned = val.strip().strip('"').strip("'").strip()
            return cleaned or None

        self.CLOUDINARY_URL = _clean(self.CLOUDINARY_URL)
        self.CLOUDINARY_CLOUD_NAME = _clean(self.CLOUDINARY_CLOUD_NAME)
        self.CLOUDINARY_API_KEY = _clean(self.CLOUDINARY_API_KEY)
        self.CLOUDINARY_API_SECRET = _clean(self.CLOUDINARY_API_SECRET)
        self.S3_ENDPOINT_URL = _clean(self.S3_ENDPOINT_URL)
        self.S3_REGION = _clean(self.S3_REGION) or "auto"
        self.S3_BUCKET = _clean(self.S3_BUCKET)
        self.S3_ACCESS_KEY_ID = _clean(self.S3_ACCESS_KEY_ID)
        self.S3_SECRET_ACCESS_KEY = _clean(self.S3_SECRET_ACCESS_KEY)
        self.S3_PUBLIC_BASE_URL = _clean(self.S3_PUBLIC_BASE_URL)

        if self.CLOUDINARY_URL and not (
            self.CLOUDINARY_CLOUD_NAME
            and self.CLOUDINARY_API_KEY
            and self.CLOUDINARY_API_SECRET
        ):
            raw = self.CLOUDINARY_URL
            normalized = raw
            if normalized.startswith("cloudinary:/") and not normalized.startswith("cloudinary://"):
                normalized = normalized.replace("cloudinary:/", "cloudinary://", 1)
            parsed = urlparse(normalized)
            if parsed.scheme == "cloudinary":
                self.CLOUDINARY_API_KEY = self.CLOUDINARY_API_KEY or _clean(parsed.username)
                self.CLOUDINARY_API_SECRET = self.CLOUDINARY_API_SECRET or _clean(parsed.password)
                self.CLOUDINARY_CLOUD_NAME = self.CLOUDINARY_CLOUD_NAME or _clean(parsed.hostname)
        return self

    model_config = SettingsConfigDict(
        env_file=(
            str(BASE_DIR / ".env"),
            str(REPO_ROOT / ".env"),
            str(REPO_ROOT / ".env.local"),
        ),
        env_file_encoding="utf-8",
        extra="ignore",
    )

    @property
    def public_base_url(self) -> str:
        base = (self.PUBLIC_APP_BASE_URL or "https://blogram-api.onrender.com").strip().rstrip("/")
        return base or "https://blogram-api.onrender.com"

    @property
    def admin_emails_set(self) -> set[str]:
        return {
            email.strip().lower()
            for email in (self.ADMIN_EMAILS or "").split(",")
            if email.strip()
        }

    @property
    def cors_origins_list(self) -> List[str]:
        raw = self.CORS_ORIGINS.strip()
        if raw.startswith("["):
            try:
                parsed = json.loads(raw)
                if isinstance(parsed, list):
                    return [str(o).strip() for o in parsed if str(o).strip()]
            except json.JSONDecodeError:
                pass
        return [origin.strip() for origin in raw.split(",") if origin.strip()]

    @property
    def async_database_url(self) -> str:
        """Normalize DATABASE_URL for SQLAlchemy async drivers (asyncpg or aiosqlite)."""
        url = self.DATABASE_URL.strip()
        if url.startswith("sqlite"):
            if "+aiosqlite" not in url and "://" in url:
                return url.replace("sqlite://", "sqlite+aiosqlite://", 1)
            return url

        if url.startswith("postgres://"):
            url = url.replace("postgres://", "postgresql+asyncpg://", 1)
        elif url.startswith("postgresql+psycopg://"):
            url = url.replace("postgresql+psycopg://", "postgresql+asyncpg://", 1)
        elif url.startswith("postgresql://"):
            url = url.replace("postgresql://", "postgresql+asyncpg://", 1)

        # asyncpg does not accept libpq query params such as sslmode or channel_binding.
        parsed = urlparse(url)
        query_items = [
            (k, v)
            for k, v in parse_qsl(parsed.query, keep_blank_values=True)
            if k.lower() not in {"sslmode", "channel_binding"}
        ]
        cleaned = parsed._replace(query=urlencode(query_items))
        return urlunparse(cleaned)

    @property
    def needs_postgres_ssl(self) -> bool:
        lower = self.DATABASE_URL.lower()
        return (
            "sslmode=require" in lower
            or "sslmode=verify" in lower
            or "neon.tech" in lower
            or "supabase.co" in lower
        )

    @property
    def sync_database_url(self) -> str:
        """Prefer Neon direct (unpooled) connection for Alembic schema migrations."""
        url = (self.DATABASE_URL_UNPOOLED or self.DATABASE_URL).strip()
        if url.startswith("sqlite"):
            return url.replace("+aiosqlite", "", 1)
        if url.startswith("postgres://"):
            return url.replace("postgres://", "postgresql+psycopg://", 1)
        if url.startswith("postgresql+asyncpg://"):
            return url.replace("postgresql+asyncpg://", "postgresql+psycopg://", 1)
        if url.startswith("postgresql://"):
            return url.replace("postgresql://", "postgresql+psycopg://", 1)
        return url


@lru_cache
def get_settings() -> Settings:
    return Settings()


settings = get_settings()

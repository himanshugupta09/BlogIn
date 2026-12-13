from fastapi import APIRouter, Depends, HTTPException, Request, status
from jose import JWTError
from sqlalchemy import func, or_, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.auth import (
    create_access_token,
    create_refresh_token,
    decode_token,
)
from app.database import get_db
from app.models import DeviceToken, User, utcnow
from app.schema import TokenRefreshRequest, UserCreate
from app.services.serializers import build_user_profile_dict, serialize_hashtags_str
from app.utils import hash_password, verify_password

router = APIRouter(tags=["Authentication & Users"])


async def authenticate_user(
    db: AsyncSession, identifier: str, password: str
) -> User | None:
    """Authenticate a user by username or email (case-insensitive)."""
    cleaned = identifier.strip().lower()
    if not cleaned:
        return None

    stmt = select(User).where(
        or_(
            func.lower(User.username) == cleaned,
            func.lower(User.email) == cleaned,
        )
    )
    result = await db.execute(stmt)
    user = result.scalar_one_or_none()
    if not user or not verify_password(password, user.hashed_password):
        return None
    return user


@router.post("/auth/login", status_code=status.HTTP_200_OK)
async def login_for_access_token(
    request: Request,
    db: AsyncSession = Depends(get_db),
):
    """Authenticate using either JSON ({username, password}) or OAuth2 form-data."""
    content_type = (request.headers.get("content-type") or "").lower()
    identifier = ""
    password = ""

    if "application/json" in content_type:
        try:
            body = await request.json()
            identifier = str(body.get("username") or body.get("email") or "")
            password = str(body.get("password") or "")
        except Exception as exc:
            raise HTTPException(
                status_code=status.HTTP_400_BAD_REQUEST,
                detail="Invalid JSON login payload.",
            ) from exc
    else:
        form = await request.form()
        identifier = str(form.get("username") or form.get("email") or "")
        password = str(form.get("password") or "")

    user = await authenticate_user(db, identifier, password)
    if not user:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail="Incorrect username/email or password",
            headers={"WWW-Authenticate": "Bearer"},
        )

    user.last_active_at = utcnow()
    await db.commit()
    await db.refresh(user)

    access_token = create_access_token(data={"user_id": user.id})
    refresh_token = create_refresh_token(data={"user_id": user.id})
    user_payload = await build_user_profile_dict(db, user, user.id, include_email=True)

    return {
        "access_token": access_token,
        "refresh_token": refresh_token,
        "token_type": "bearer",
        "user": user_payload,
    }


@router.post("/auth/signup", status_code=status.HTTP_201_CREATED)
async def signup(
    user_data: UserCreate,
    db: AsyncSession = Depends(get_db),
):
    """Register a new user account with niche preferences and craft metadata."""
    normalized_username = user_data.username.strip().lower()
    normalized_email = user_data.email.strip().lower()

    existing_username = (
        await db.execute(
            select(User).where(func.lower(User.username) == normalized_username)
        )
    ).scalar_one_or_none()
    if existing_username:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Username already registered",
        )

    existing_email = (
        await db.execute(select(User).where(func.lower(User.email) == normalized_email))
    ).scalar_one_or_none()
    if existing_email:
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="Email already registered",
        )

    new_user = User(
        username=normalized_username,
        name=user_data.name.strip(),
        email=normalized_email,
        hashed_password=hash_password(user_data.password),
        is_private=bool(user_data.is_private),
        preferred_hashtags=serialize_hashtags_str(user_data.preferred_hashtags),
        headline=user_data.headline,
        location=user_data.location,
        open_to=user_data.open_to,
        skills=user_data.skills or [],
        last_active_at=utcnow(),
    )
    db.add(new_user)
    await db.commit()
    await db.refresh(new_user)

    access_token = create_access_token(data={"user_id": new_user.id})
    refresh_token = create_refresh_token(data={"user_id": new_user.id})
    user_payload = await build_user_profile_dict(
        db, new_user, new_user.id, include_email=True
    )

    return {
        "access_token": access_token,
        "refresh_token": refresh_token,
        "token_type": "bearer",
        "user": user_payload,
    }


async def _handle_refresh_token(
    request: TokenRefreshRequest,
    db: AsyncSession,
) -> dict:
    credentials_exception = HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail="Could not validate refresh token",
        headers={"WWW-Authenticate": "Bearer"},
    )

    try:
        payload = decode_token(request.refresh_token)
        user_id = payload.get("user_id")
        token_type = payload.get("type")
        if user_id is None or token_type != "refresh":
            raise credentials_exception
    except JWTError as exc:
        raise credentials_exception from exc

    result = await db.execute(select(User).where(User.id == int(user_id)))
    user = result.scalar_one_or_none()
    if user is None:
        raise credentials_exception

    new_access_token = create_access_token(data={"user_id": user.id})
    new_refresh_token = create_refresh_token(data={"user_id": user.id})
    return {
        "access_token": new_access_token,
        "refresh_token": new_refresh_token,
        "token_type": "bearer",
    }


@router.post("/auth/refresh", status_code=status.HTTP_200_OK)
async def refresh_token_auth(
    request: TokenRefreshRequest, db: AsyncSession = Depends(get_db)
):
    return await _handle_refresh_token(request, db)


@router.post("/refresh", status_code=status.HTTP_200_OK)
async def refresh_token_legacy(
    request: TokenRefreshRequest, db: AsyncSession = Depends(get_db)
):
    return await _handle_refresh_token(request, db)


@router.post("/auth/logout", status_code=status.HTTP_200_OK)
async def logout(
    device_token: str | None = None,
    db: AsyncSession = Depends(get_db),
):
    if device_token:
        existing = (
            await db.execute(
                select(DeviceToken).where(DeviceToken.token == device_token)
            )
        ).scalar_one_or_none()
        if existing:
            await db.delete(existing)
            await db.commit()
    return {"message": "Logged out successfully"}

from datetime import datetime, timedelta, timezone
import os
from fastapi import APIRouter, Depends, HTTPException, status
from fastapi.security import OAuth2PasswordBearer
from jose import JWTError, jwt
from sqlalchemy.orm import Session
from passlib.context import CryptContext
from app.auth import ACCESS_TOKEN_EXPIRE_MINUTES, create_access_token, create_refresh_token
from app.database import get_db
from app.models import User
from app.schema import TokenRefreshRequest, UserCreate, UserLogin
from app.utils import hash_password, verify_password
from fastapi.security import OAuth2PasswordRequestForm

router = APIRouter(tags=["Authentication & Users"])



def authenticate_user(db: Session, username: str, password: str):
  # 1. Search for the user in your database by username (or email)
  user = db.query(User).filter(User.username == username).first()

  # 2. If user doesn't exist, return False
  if not user:
    print(f"User with username '{username}' not found.")
    return False

  # 3. Verify the plain password against the user's hashed password in the DB
  if not verify_password(password, user.hashed_password):
    print(f"Invalid password for user '{username}'.")
    return False

  # 4. If authentication passes, return the user object
  return user




@router.post("/auth/login", status_code=status.HTTP_200_OK)
def login_for_access_token(
    form_data: OAuth2PasswordRequestForm = Depends(),
    db: Session = Depends(get_db),
):
  # 1. Authenticate user from database using form_data.username and form_data.password
  user = authenticate_user(db, form_data.username, form_data.password)
  if not user:
    raise HTTPException(
        status_code=status.HTTP_401_UNAUTHORIZED,
        detail="Incorrect username or password",
    )

  # 2. Create access token
  access_token_expires = timedelta(minutes=ACCESS_TOKEN_EXPIRE_MINUTES)

# Make sure "user_id" matches what get_current_user expects!
  access_token = create_access_token(
      data={"user_id": user.id}
  )
  return {"access_token": access_token, "token_type": "bearer"}


@router.post("/auth/signup", status_code=status.HTTP_201_CREATED)
def signup(user_data: UserCreate, db: Session = Depends(get_db)):
    # 1. Check if the username already exists
    existing_user = db.query(User).filter(User.username == user_data.username).first()
    if existing_user:
        raise HTTPException(status_code=400, detail="Username already registered")
    
    # 2. Hash the password
    # Setup password hashing context
    pwd_context = CryptContext(schemes=["bcrypt"], deprecated="auto")
    hashed_password = pwd_context.hash(user_data.password)
    
    # 3. Save the new user to the database
    new_user = User(
        username=user_data.username,
        name=user_data.name,
        email=user_data.email,
        hashed_password=hashed_password,
        is_private=user_data.is_private,
        # If you store hashtags as a single string, join them here:
        # preferred_hashtags=" ".join(user_data.preferred_hashtags) if user_data.preferred_hashtags else ""
    )
    db.add(new_user)
    db.commit()
    db.refresh(new_user)
    
    # 4. Generate a REAL access token (Ensure the key matches what your get_current_user expects!)
    access_token = create_access_token(data={"user_id": new_user.id}) 
    
    # 5. Return the expected payload for the frontend
    return {
        "access_token": access_token,
        "token_type": "bearer",
        "user": {
            "id": new_user.id,
            "username": new_user.username,
            "name": new_user.name,
            "is_private": new_user.is_private
        }
    }



@router.post("/refresh")
def refresh_token(request: TokenRefreshRequest, db: Session = Depends(get_db)):
  credentials_exception = HTTPException(
      status_code=status.HTTP_401_UNAUTHORIZED,
      detail="Could not validate credentials",
      headers={"WWW-Authenticate": "Bearer"},
  )

  try:
    SECRET_KEY = os.getenv("JWT_SECRET_KEY")
    payload = jwt.decode(
        request.refresh_token, SECRET_KEY, algorithms=["HS256"]
    )
    user_id: int = payload.get("user_id")
    token_type: str = payload.get("type")

    if user_id is None or token_type != "refresh":
      raise credentials_exception

  except JWTError:
    raise credentials_exception

  user = db.query(User).filter(User.id == user_id).first()
  if user is None:
    raise credentials_exception

  new_access_token = create_access_token(data={"user_id": user.id})

  return {"access_token": new_access_token, "token_type": "bearer"}


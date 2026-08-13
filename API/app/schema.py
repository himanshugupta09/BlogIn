from pydantic import BaseModel
from typing import List, Optional

class PostCreate(BaseModel):
    title: str
    content: str
    published: bool = True
    ratings: Optional[int] = 0
    image_url:Optional[str] = None
    hashtags: Optional[str] = None


class UserCreate(BaseModel):
    username: str    # Changed from user_name
    name: str        # Added display name
    email: str
    password: str
    is_private: Optional[bool] = False
    preferred_hashtags: Optional[List[str]] = []

class UserLogin(BaseModel):
    email: str
    password: str

class CommentCreate(BaseModel):
    content: str

class TokenRefreshRequest(BaseModel):
    refresh_token: str


class ProfileUpdate(BaseModel):
  name: str | None = None
  username: str | None = None
  bio: str | None = None
  profile_pic: str | None = None
  is_private: bool | None = None

class UserResponse(BaseModel):
    id: int
    username: str
    name: str | None = None
    profile_pic: str | None = None
    is_private: bool | None = False

    class Config:
        from_attributes = True  

class PostResponse(BaseModel):
    id: int
    title: str
    content: str
    image_url: str | None = None
    hashtags: str | None = None
    user_id: int
    
    user: UserResponse 

    class Config:
        from_attributes = True
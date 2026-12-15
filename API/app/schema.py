from datetime import datetime
from typing import Annotated, List, Literal, Optional
from urllib.parse import urlparse

from pydantic import BaseModel, BeforeValidator, ConfigDict, EmailStr, Field, field_validator, model_validator


PostType = Literal["insight", "showcase", "question", "opportunity", "resource"]
PostVisibility = Literal["public", "followers"]
OpenToStatus = Literal[
    "collaborating",
    "mentoring",
    "hiring",
    "freelance",
    "learning",
    "open_to_work",
    "feedback",
    "none",
]

_OPEN_TO_ALIASES = {
    "collaborating": "collaborating",
    "collaborate": "collaborating",
    "mentoring": "mentoring",
    "mentor": "mentoring",
    "hiring": "hiring",
    "freelance": "freelance",
    "freelancing": "freelance",
    "learning": "learning",
    "open to work": "open_to_work",
    "open_to_work": "open_to_work",
    "opentowork": "open_to_work",
    "feedback": "feedback",
    "none": "none",
}


def normalize_open_to(value: object) -> Optional[str]:
    """Normalize display labels (e.g. 'Collaborating', 'Open to work') to canonical wire values."""
    if value is None:
        return None
    cleaned = " ".join(
        str(value).strip().lower().replace("_", " ").replace("-", " ").split()
    )
    if not cleaned:
        return None
    return _OPEN_TO_ALIASES.get(cleaned, cleaned.replace(" ", "_"))


NormalizedOpenTo = Annotated[Optional[OpenToStatus], BeforeValidator(normalize_open_to)]


def _strip_if_str(value: object) -> object:
    return value.strip() if isinstance(value, str) else value


class UserCreate(BaseModel):
    username: str = Field(..., min_length=3, max_length=64)
    name: str = Field(..., min_length=1, max_length=100)
    email: EmailStr
    password: str = Field(..., min_length=6, max_length=128)
    is_private: bool = False
    preferred_hashtags: List[str] = Field(default_factory=list)
    headline: Optional[str] = Field(default=None, max_length=160)
    location: Optional[str] = Field(default=None, max_length=80)
    open_to: NormalizedOpenTo = None
    skills: List[str] = Field(default_factory=list)

    @field_validator("username", "name", "email", mode="before")
    @classmethod
    def _trim_strings(cls, value: object) -> object:
        return _strip_if_str(value)


class UserLogin(BaseModel):
    username: str
    password: str


class TokenRefreshRequest(BaseModel):
    refresh_token: str


class ProfileUpdate(BaseModel):
    name: Optional[str] = Field(default=None, max_length=100)
    username: Optional[str] = Field(default=None, min_length=3, max_length=64)
    bio: Optional[str] = Field(default=None, max_length=500)
    profile_pic: Optional[str] = None
    is_private: Optional[bool] = None
    headline: Optional[str] = Field(default=None, max_length=160)
    location: Optional[str] = Field(default=None, max_length=80)
    open_to: NormalizedOpenTo = None
    website_url: Optional[str] = Field(default=None, max_length=300)
    github_url: Optional[str] = Field(default=None, max_length=300)
    linkedin_url: Optional[str] = Field(default=None, max_length=300)
    skills: Optional[List[str]] = None
    preferred_hashtags: Optional[List[str]] = None

    @field_validator("username", "name", mode="before")
    @classmethod
    def _trim_profile_strings(cls, value: object) -> object:
        return _strip_if_str(value)


class HashtagsUpdate(BaseModel):
    hashtags: List[str]


class UserProjectCreate(BaseModel):
    title: str = Field(..., min_length=2, max_length=120)
    summary: str = Field(..., min_length=5, max_length=1000)
    tech_tags: List[str] = Field(default_factory=list)
    link_url: Optional[str] = Field(default=None, max_length=300)


class UserProjectResponse(BaseModel):
    id: int
    title: str
    summary: str
    tech_tags: List[str] = Field(default_factory=list)
    link_url: Optional[str] = None
    created_at: Optional[datetime] = None

    model_config = ConfigDict(from_attributes=True)


class UserSummary(BaseModel):
    id: int
    username: str
    name: Optional[str] = None
    headline: Optional[str] = None
    profile_pic: Optional[str] = None
    is_private: bool = False
    is_verified: bool = False
    open_to: Optional[str] = None

    model_config = ConfigDict(from_attributes=True)


class UserResponse(UserSummary):
    pass


class UserProfileResponse(UserSummary):
    bio: Optional[str] = None
    location: Optional[str] = None
    website_url: Optional[str] = None
    github_url: Optional[str] = None
    linkedin_url: Optional[str] = None
    skills: List[str] = Field(default_factory=list)
    preferred_hashtags: List[str] = Field(default_factory=list)
    followers_count: int = 0
    following_count: int = 0
    posts_count: int = 0
    is_following: bool = False
    is_requested: bool = False
    connection_status: Optional[str] = None
    is_blocked: bool = False
    joined_at: Optional[datetime] = None
    projects: List[UserProjectResponse] = Field(default_factory=list)


class UserMeResponse(UserProfileResponse):
    email: str
    profile_completeness: int = 0
    is_server_admin: bool = False


class AttachmentItem(BaseModel):
    url: str
    type: Literal["image", "video", "audio", "document"] = "image"
    name: Optional[str] = None
    mime_type: Optional[str] = None
    size: Optional[int] = None


class PostCreate(BaseModel):
    title: str
    content: str
    post_type: PostType = "insight"
    visibility: PostVisibility = "public"
    published: bool = True
    ratings: int = 0
    image_url: Optional[str] = None
    attachments: List[AttachmentItem] = Field(default_factory=list)
    hashtags: Optional[str] = None
    repost_of_id: Optional[int] = None


class PostRepostSummary(BaseModel):
    id: int
    title: str
    content: str
    post_type: str = "insight"
    image_url: Optional[str] = None
    attachments: List[AttachmentItem] = Field(default_factory=list)
    hashtags: List[str] = Field(default_factory=list)
    published_at: Optional[datetime] = None
    share_url: Optional[str] = None
    user: Optional[UserSummary] = None


class PostResponse(BaseModel):
    id: int
    title: str
    content: str
    post_type: str = "insight"
    visibility: str = "public"
    published: bool = True
    published_at: Optional[datetime] = None
    image_url: Optional[str] = None
    attachments: List[AttachmentItem] = Field(default_factory=list)
    hashtags: Optional[str] = None
    ratings: int = 0
    likes_count: int = 0
    comments_count: int = 0
    bookmarks_count: int = 0
    reposts_count: int = 0
    is_liked: bool = False
    is_bookmarked: bool = False
    share_url: Optional[str] = None
    user_id: int
    user: Optional[UserSummary] = None
    repost_of: Optional[PostRepostSummary] = None


class CommentCreate(BaseModel):
    content: str = Field(..., min_length=1, max_length=2000)
    parent_id: Optional[int] = None


class CommentUpdate(BaseModel):
    content: str = Field(..., min_length=1, max_length=2000)


class ResumableUploadInit(BaseModel):
    filename: str = Field(..., min_length=1, max_length=255)
    mime_type: str = Field(..., min_length=3, max_length=120)
    total_size: int = Field(..., gt=0)
    folder: Literal["posts", "avatars", "chat"] = "posts"


class MediaSignRequest(BaseModel):
    filename: str = Field(..., min_length=1, max_length=255)
    mime_type: Optional[str] = Field(default=None, max_length=120)
    folder: Literal["posts", "avatars", "chat"] = "posts"
    total_size: Optional[int] = Field(default=None, ge=1)

    @model_validator(mode="before")
    @classmethod
    def _normalize_sign_fields(cls, data):
        if not isinstance(data, dict):
            return data
        normalized = dict(data)
        if isinstance(normalized.get("filename"), str):
            normalized["filename"] = normalized["filename"].strip()[:255]
        if isinstance(normalized.get("mime_type"), str) and not normalized["mime_type"].strip():
            normalized["mime_type"] = None
        if isinstance(normalized.get("total_size"), int) and normalized["total_size"] <= 0:
            normalized["total_size"] = None
        raw_folder = normalized.get("folder")
        if raw_folder is None or (isinstance(raw_folder, str) and not raw_folder.strip()):
            normalized["folder"] = "posts"
        elif isinstance(raw_folder, str) and raw_folder.strip().startswith("blogram/"):
            normalized["folder"] = raw_folder.strip().removeprefix("blogram/")
        return normalized


class MediaConfirmRequest(BaseModel):
    url: str = Field(..., min_length=8, max_length=500)
    filename: str = Field(..., min_length=1, max_length=255)
    mime_type: str = Field(default="application/octet-stream", min_length=3, max_length=120)
    folder: Literal["posts", "avatars", "chat"] = "posts"
    size: int = Field(default=0, ge=0)
    session_id: Optional[str] = Field(default=None, max_length=64)
    storage: Optional[str] = Field(default=None, max_length=40)

    @model_validator(mode="before")
    @classmethod
    def _normalize_client_aliases(cls, data):
        if not isinstance(data, dict):
            return data
        normalized = dict(data)

        # Backwards-compatibility with Android clients sending `name` instead of `filename`
        raw_filename = normalized.get("filename")
        if not isinstance(raw_filename, str) or not raw_filename.strip():
            alt_name = normalized.get("name")
            if isinstance(alt_name, str) and alt_name.strip():
                normalized["filename"] = alt_name.strip()[:255]
            elif isinstance(normalized.get("url"), str) and normalized["url"].strip():
                basename = urlparse(normalized["url"].strip()).path.rsplit("/", 1)[-1]
                normalized["filename"] = (basename or "attachment")[:255]
        else:
            normalized["filename"] = raw_filename.strip()[:255]

        if not normalized.get("storage") and isinstance(normalized.get("provider"), str):
            prov = normalized["provider"].strip()
            if prov:
                normalized["storage"] = prov[:40]

        raw_mime = normalized.get("mime_type")
        if not isinstance(raw_mime, str) or len(raw_mime.strip()) < 3:
            kind_hint = str(normalized.get("type") or "").strip().lower()
            normalized["mime_type"] = {
                "image": "image/jpeg",
                "video": "video/mp4",
                "audio": "audio/mpeg",
            }.get(kind_hint, "application/octet-stream")
        else:
            normalized["mime_type"] = raw_mime.strip()[:120]

        raw_folder = normalized.get("folder")
        if raw_folder is None or (isinstance(raw_folder, str) and not raw_folder.strip()):
            normalized["folder"] = "posts"
        elif isinstance(raw_folder, str) and raw_folder.strip().startswith("blogram/"):
            normalized["folder"] = raw_folder.strip().removeprefix("blogram/")

        if normalized.get("size") is None:
            normalized["size"] = 0
        return normalized


class MediaDeleteRequest(BaseModel):
    url: str = Field(..., min_length=8, max_length=500)
    session_id: Optional[str] = Field(default=None, max_length=64)


class CommentResponse(BaseModel):
    id: int
    post_id: int
    parent_id: Optional[int] = None
    content: str
    created_at: Optional[datetime] = None
    author: UserSummary


class FollowRequestInput(BaseModel):
    kind: Literal["follow", "connect"] = "follow"
    note: Optional[str] = Field(default=None, max_length=280)


class FollowRequestItem(BaseModel):
    requester: UserSummary
    kind: str = "follow"
    note: Optional[str] = None
    created_at: Optional[datetime] = None


class DeviceTokenCreate(BaseModel):
    token: str = Field(..., min_length=10, max_length=512)
    platform: Literal["android", "ios", "web"] = "android"


class ReportCreate(BaseModel):
    reason: str = Field(..., min_length=3, max_length=300)


class NotificationResponse(BaseModel):
    id: int
    recipient_id: int
    actor_id: int
    type: str
    message: str
    entity_id: Optional[int] = None
    is_read: bool = False
    created_at: Optional[datetime] = None
    actor: Optional[UserSummary] = None

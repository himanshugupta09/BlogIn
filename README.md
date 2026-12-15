# BlogIn (`BlogIn Feed` / `Blogram`)

**BlogIn** is a niche creator & developer community platform combining a **FastAPI + PostgreSQL (Neon)** backend, a **Kotlin + Jetpack Compose** Android app, a **React + TypeScript** web frontend, **Firebase** realtime chat & push notifications, and **zero-proxy direct-to-cloud media uploads** (Cloudinary / S3-compatible R2/B2).

- **Live API**: `https://blogram-api.onrender.com` (deployed via [`render.yaml`](render.yaml))
- **Android CI Builds**: Automated shareable debug APK workflow in [`.github/workflows/android-apk.yml`](.github/workflows/android-apk.yml)

---

## Repository Structure

```text
.
├── API/                        # FastAPI backend, SQLAlchemy Async ORM, Alembic migrations & pytest suite
│   ├── alembic/                # Database schema migrations
│   ├── app/
│   │   ├── core/               # Config, direct/chunked storage helpers, Firebase Admin SDK
│   │   ├── routers/            # Auth, Users, Posts, Explore, Notifications, Media, Firebase Chat
│   │   └── services/           # Serializers, privacy gates, FCM/Firestore dispatchers
│   ├── tests/                  # Pytest suite (phase 1, phase 2/3, upload & chat checkpoints)
│   ├── Dockerfile              # Container image used on Render
│   └── start.sh                # Runs `alembic upgrade head` then launches Uvicorn
├── android/                    # Native Android client (`com.example`, applicationId `com.aistudio.bloginfeed.rxkmtv`)
│   └── app/src/main/           # Jetpack Compose Material 3 UI, Room cache, Retrofit, Firestore & FCM
├── frontend/                   # Web client (React 19, TypeScript, Vite, Tailwind CSS v4)
├── firebase/                   # Cloud Firestore security rules & composite indexes (`blogin-e6f42`)
├── .github/workflows/          # GitHub Actions APK build pipeline (`BlogIn-Feed-Debug-APK`)
├── firebase.json / .firebaserc # Firebase CLI project mapping (`blogin-e6f42`)
└── render.yaml                 # Render Docker web service configuration (`blogram-api`)
```

---

## Key Features

### Feed, Creator Profiles & Social Graph
- **Personalized Feeds & Filtering**: `for_you`, `network`, `trending`, and `all` tabs with niche hashtag preferences, post types (`insight`, `showcase`, `question`, `opportunity`, `resource`), visibility (`public`, `followers`), `open_to` filtering, and cursor pagination.
- **Developer/Creator Profiles**: Rich craft profiles (`headline`, `bio`, `location`, `open_to`, `skills`, `preferred_hashtags`, website/GitHub/LinkedIn links, Showcase Projects CRUD).
- **Privacy-Aware Follow & Connect**: Instant follow for public profiles, accept/decline request flows for private accounts, connection requests (`follow` / `connect`), user blocking, and post reporting.
- **Engagement**: Likes/ratings, bookmarks, reposts, threaded comments (`GET/POST/PUT/DELETE`), and notification feed + WebSocket alerts (`/ws/notifications`).

### Direct-to-Cloud Signed Media Pipeline
- **Zero-Proxy Signed Uploads (`POST /media/sign` -> Cloud Storage -> `POST /media/confirm`)**:
  - Supports **Cloudinary** (SHA-1 signed single or 5 MB chunked upload with `X-Unique-Upload-Id` + `Content-Range`) and **S3-compatible object storage** (Cloudflare R2 / Backblaze B2 SigV4 presigned `PUT` URLs).
  - Media bytes upload directly from Android/Web to storage rather than buffering through the free Render instance.
- **Dev / Fallback Mode**: When direct cloud storage is unconfigured (`503`), falls back to `/media/upload`, `/media/upload-batch`, and chunked resumable `/media/uploads/init` -> `PATCH /media/uploads/{session_id}` -> `POST /media/uploads/{session_id}/complete`.
- **Owned Media Cleanup**: `POST /media/delete` verifies `UploadSession` ownership before deleting local or Cloudinary assets.

### Realtime DM, Topic Rooms & Reactions (Firebase)
- **Cloud Firestore Realtime Chat**: 1-to-1 DMs (`conversations/{convId}/messages`) and niche community Topic Rooms (`rooms/{roomSlug}/messages`) authenticated via short-lived custom tokens (`POST /auth/firebase-token`).
- **WhatsApp-Style Reactions**: Long-press any message to react with 6 quick emojis or open the `+` any-emoji keyboard picker (validates Unicode grapheme clusters including ZWJ sequences up to 32 UTF-8 bytes in both [`firebase/firestore.rules`](firebase/firestore.rules) and `POST /chat/react`).
- **Granular Message Controls**: Delete for me, delete for everyone (`/chat/message-deleted`), delete individual message attachments (`/chat/attachment-deleted`), and share posts directly into chat (`sharedPostId`).
- **Push Notifications with Sound**: High-priority FCM alerts targeting notification channel `blogram_default` with system notification sound & vibration.

### Android App Highlights (`android/`)
- **In-App Media Lightbox**: Pinch/double-tap zoom (`1f..5f`) + pan + multi-item paging for images, inline `VideoView` playback, inline audio `MediaPlayer`, and embedded document preview across Feed, Post Detail, Profile, and Chat.
- **Profile Avatar Lightbox**: Fullscreen avatar zoom on any profile (including a `Change Photo` action on your own profile).
- **Shareable Links & Deep Linking**: `GET/POST /posts/{post_id}/share` + OpenGraph preview pages (`/p/{post_id}`, `/share/posts/{post_id}`) with Android `<intent-filter>` handling for `blogin://post/*` and `https://blogram-api.onrender.com/p/*`.
- **Day / Night / Auto Themes & Splash**: Persisted theme switcher, branded `ic_blogin_brand_mark` launcher & starter screen (`#FAF8F5` light / `#121316` dark window background).
- **Admin-Gated Server Settings**: The Profile **Server** configuration tab is restricted to server admins (`is_server_admin` / `ADMIN_EMAILS`, default `himanshug092003@gmail.com`).

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Backend** | Python 3.12, FastAPI, Uvicorn, SQLAlchemy 2 (Async), Alembic, Pydantic v2, Neon PostgreSQL / SQLite |
| **Android** | Kotlin, Jetpack Compose, Material 3, Room, DataStore, Retrofit 2, OkHttp 4, Moshi (KSP), Coil, Android SDK 24–36 |
| **Web Frontend** | React 19, TypeScript, Vite 6, Tailwind CSS v4, Axios, Lucide Icons |
| **Realtime & Storage** | Firebase Authentication (Custom Tokens), Cloud Firestore, Firebase Cloud Messaging, Cloudinary / R2 / B2 |
| **Deployment & CI** | Docker on Render Free Tier (`render.yaml`), GitHub Actions (`.github/workflows/android-apk.yml`), Firebase CLI |

---

## API Endpoint Reference

### Auth & Health
| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/health` | DB connectivity + Firebase/Cloudinary/direct-upload flags |
| `POST` | `/auth/signup` | Register account with niche hashtags, craft fields, and `open_to` |
| `POST` | `/auth/login` | Authenticate via JSON or OAuth2 form-data; returns JWT access + refresh tokens |
| `POST` | `/auth/refresh` | Exchange refresh token for fresh access token |
| `POST` | `/auth/logout` | Log out & optionally unregister FCM device token |
| `POST` | `/auth/firebase-token` | Mint Firebase Custom Auth token mapped to Postgres `user.id` |

### Users, Social Graph & Notifications
| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` / `PUT` | `/users/me`, `/users/me/profile` | Fetch or update current user profile (`is_server_admin`, craft fields) |
| `PUT` | `/users/me/hashtags` | Replace preferred niche hashtags |
| `POST` / `DELETE` | `/users/me/projects`, `/users/me/projects/{project_id}` | Add or remove showcase projects |
| `POST` | `/users/me/avatar` | Set avatar from confirmed HTTPS URL (`{"url": ...}`) or multipart file |
| `GET` / `POST` / `DELETE` | `/users/me/devices` | Register, list, or remove FCM device tokens |
| `GET` | `/users/{username}/profile`, `/users/{username}/posts` | Public or follower-gated profile & posts |
| `GET` | `/users/{username}/followers`, `/users/{username}/following` | List followers/following |
| `GET` | `/users/search` | Search creators (`?query=`) |
| `POST` / `DELETE` | `/users/{user_id}/follow` | Follow / send follow request or unfollow / cancel request |
| `GET` | `/users/me/follow-requests` | List pending incoming follow requests |
| `POST` | `/users/requests/{follower_id}/accept`, `/decline` | Accept or decline follow request |
| `POST` / `DELETE` | `/users/{user_id}/block` | Block or unblock a user |
| `GET` / `POST` | `/notifications`, `/notifications/{notif_id}/read`, `/notifications/read-all` | Fetch and mark notifications read |
| `WS` | `/ws/notifications?token=<jwt>` | Live WebSocket alert stream |

### Posts, Discovery & Share Links
| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/posts/`, `/posts/filter` | Cursor/offset paginated feed with `tab`, `hashtag`, `post_type`, `author_open_to`, `q` |
| `GET` | `/posts/me/`, `/posts/me/bookmarks` | Current user's posts and bookmarks |
| `GET` / `POST` / `PUT` / `DELETE` | `/posts/`, `/posts/{post_id}` | Full post CRUD (`attachments_json` + multipart supported) |
| `POST` | `/posts/{post_id}/rate`, `/bookmark`, `/report` | Toggle like/bookmark or report post |
| `GET` / `POST` / `PUT` / `DELETE` | `/posts/{post_id}/comments`, `/comments/{comment_id}` | Threaded comments CRUD |
| `GET` / `POST` | `/posts/{post_id}/share` | Generate/fetch canonical share URL, `deep_link`, and `share_text` |
| `GET` | `/p/{post_id}`, `/share/posts/{post_id}` | HTML5 OpenGraph preview & Android deep-link landing page |
| `GET` | `/explore/trending`, `/explore/people` | Trending hashtags/posts and creator discovery |

### Direct Media & Realtime Chat Helpers
| Method | Endpoint | Description |
| --- | --- | --- |
| `POST` | `/media/sign` | Request signed Cloudinary params or S3/R2/B2 presigned `PUT` URL |
| `POST` | `/media/confirm` | Confirm uploaded media URL into `UploadSession` & return normalized attachment |
| `POST` | `/media/delete` | Delete owned cloud/local media & mark `UploadSession` deleted |
| `POST` | `/media/upload`, `/media/upload-batch` | Direct server upload endpoints (local/dev fallback) |
| `POST` / `GET` / `PATCH` / `DELETE` | `/media/uploads/init`, `/media/uploads/{session_id}`, `.../complete` | Chunked resumable upload workflow |
| `GET` | `/chat/contacts` | Contacts and searchable chat peers |
| `POST` | `/chat/notify`, `/chat/react` | Dispatch FCM push & Firestore user event for DMs and emoji reactions |
| `POST` | `/chat/message-deleted`, `/chat/attachment-deleted` | Sync deleted messages and clean up/notify deleted attachments |

---

## Local Setup & Commands

### 1. Clone Repository
```bash
git clone https://github.com/himanshugupta09/BlogIn.git
cd BlogIn
```

### 2. Backend (`API/`)
1. Copy [`API/.env.example`](API/.env.example) to `API/.env` and configure `DATABASE_URL`, `JWT_SECRET_KEY`, and optionally `CLOUDINARY_*` (or `S3_*`) and `FIREBASE_SERVICE_ACCOUNT_JSON`.
2. Create a virtual environment, install dependencies, run migrations, and start the server:
   ```bash
   cd API
   python -m venv venv
   # Windows PowerShell: .\venv\Scripts\Activate.ps1
   # Linux/macOS: source venv/bin/activate
   pip install -r requirements.txt
   alembic upgrade head
   uvicorn app.main:app --reload --port 8000
   ```
3. Run the backend test suite:
   ```bash
   pytest -v tests/
   ```

### 3. Firebase Rules (`firebase/`)
Deploy Firestore rules & indexes to Firebase project `blogin-e6f42` (configured in [`.firebaserc`](.firebaserc) and [`firebase.json`](firebase.json)):
```bash
firebase deploy --only firestore:rules --project blogin-e6f42
```

### 4. Android App (`android/`)
1. Open `android/` in **Android Studio** (or build via `./gradlew assembleDebug --no-daemon` with JDK 17 + Android SDK installed).
2. For Firebase Auth, Cloud Firestore, and FCM, place your `google-services.json` in `android/app/google-services.json` (git-ignored) or store its base64-encoded value in the GitHub repository secret `GOOGLE_SERVICES_JSON_B64` for CI builds.
3. By default, `SessionConfig.DEFAULT_BASE_URL` points to `https://blogram-api.onrender.com` (switchable to `http://10.0.2.2:8000` for local emulator testing by server admins).

### 5. Web Frontend (`frontend/`)
```bash
cd frontend
npm install
npm run dev
```
Optionally set `VITE_API_BASE_URL` (e.g. `http://localhost:8000` or `https://blogram-api.onrender.com`) in `frontend/.env`.

---

## Deployment & CI/CD
- **Render (`blogram-api`)**: [`render.yaml`](render.yaml) builds [`API/Dockerfile`](API/Dockerfile), runs `alembic upgrade head`, exposes port `7860`/`$PORT`, and monitors `/health`. Set `DATABASE_URL`, `DATABASE_URL_UNPOOLED`, `CLOUDINARY_*` (or `CLOUDINARY_URL`), and `FIREBASE_SERVICE_ACCOUNT_JSON` in Render Environment Variables.
- **GitHub Actions APK**: Any push touching `android/**` runs [`.github/workflows/android-apk.yml`](.github/workflows/android-apk.yml) on `ubuntu-latest`, decodes `GOOGLE_SERVICES_JSON_B64` into `android/app/google-services.json` if configured, executes `./gradlew assembleDebug --no-daemon`, and uploads the shareable `BlogIn-Feed-Debug-APK` artifact.

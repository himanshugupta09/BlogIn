Upgrade **BlogIn Feed** (Kotlin + Jetpack Compose + Material 3) to align 100% with our upgraded FastAPI + PostgreSQL + Cloudinary + Firebase backend contract, polish the UI into a complete, efficient, LinkedIn-inspired Niche Craft & Community Network (keep the dark editorial Newsreader + Plus Jakarta Sans + JetBrains Mono visual style, plus smooth day/night readability and crisp Material 3 cards).

Please update models, networking, repositories, ViewModel, Firebase integration, and Compose UI screens cleanly according to these exact contracts:

### 1. Networking, Auth & Automatic Refresh (`BlogInApiService.kt`, `ServerConfigStore.kt`, `BlogInModels.kt`)
- Keep runtime configurable Base URL in `ServerConfigStore` (default `http://10.0.2.2:8000` for emulator, supporting any `https://...hf.space` URL, plus `GET /health` checking `status`, `firebase_enabled`, `cloudinary_enabled`).
- Persist both `access_token` AND `refresh_token` in DataStore. Add an OkHttp `Authenticator` (or retry logic) that calls `POST /auth/refresh` with `{"refresh_token": ...}` on HTTP 401 and updates stored tokens automatically.
- Auth endpoints:
  - `POST /auth/login` with JSON body `{"username": "<username_or_email>", "password": "..."}` -> returns `{"access_token", "refresh_token", "token_type", "user": UserMeDto}`.
  - `POST /auth/signup` with JSON body `{"username", "name", "email", "password", "is_private", "preferred_hashtags": [...], "headline", "location", "open_to", "skills": [...]}` -> returns same auth payload.
  - `POST /auth/logout` (optional query `?device_token=...`).
  - `POST /auth/firebase-token` (Bearer auth) -> `{"firebase_token", "uid", "username"}` (handle HTTP 503 gracefully if Firebase is not yet configured on server).

### 2. Full Backend DTOs & Endpoints (`BlogInModels.kt`, `BlogInApiService.kt`)
- **`UserSummaryDto`**: `id: Int`, `username: String`, `name: String?`, `headline: String?`, `profile_pic: String?`, `is_private: Boolean`, `is_verified: Boolean`, `open_to: String?`.
- **`UserProjectDto`**: `id: Int`, `title: String`, `summary: String`, `tech_tags: List<String>`, `link_url: String?`, `created_at: String?`.
- **`UserProfileDto` / `UserMeDto`**: adds `bio`, `location`, `website_url`, `github_url`, `linkedin_url`, `skills: List<String>`, `preferred_hashtags: List<String>`, `followers_count`, `following_count`, `posts_count`, `is_following`, `is_requested`, `connection_status`, `is_blocked`, `joined_at`, `projects: List<UserProjectDto>` (and `email`, `profile_completeness` on `UserMeDto`).
- **Profile & Network routes**:
  - `GET /users/me`, `PUT /users/me/profile`, `PUT /users/me/hashtags` (`{"hashtags": [...]}`)
  - `POST /users/me/avatar` (Multipart `file`)
  - `POST /users/me/projects` (`{"title", "summary", "tech_tags", "link_url"}`) and `DELETE /users/me/projects/{project_id}`
  - `GET /users/{username}/profile`, `GET /users/{username}/posts?cursor=...&limit=15`
  - `GET /users/search?query=...`
  - `POST /users/{user_id}/follow` (optional JSON `{"kind": "follow"|"connect", "note": "..."}` -> `{"message", "status": "pending"|"accepted"}`), `DELETE /users/{user_id}/follow`
  - `GET /users/me/follow-requests` -> `{"requests": [{"id", "requester": UserSummaryDto, "kind", "note", "created_at", "status"}]}`
  - `POST /users/requests/{follower_id}/accept` and `POST /users/requests/{follower_id}/decline`
  - `GET /users/{username}/followers`, `GET /users/{username}/following`
  - `POST /users/{user_id}/block`, `DELETE /users/{user_id}/block`
  - `POST /users/me/devices` (`{"token", "platform": "android"}`), `DELETE /users/me/devices?token=...`
- **Posts, Engagement, Bookmarks, Reposts & Comments**:
  - `AttachmentItemDto`: `url: String`, `type: String` (`"image"|"video"|"audio"|"document"`), `name: String?`, `mime_type: String?`, `size: Int?`.
  - `PostDto`: `id`, `title`, `content`, `post_type` (`"insight"|"showcase"|"question"|"opportunity"|"resource"`), `visibility` (`"public"|"followers"`), `published`, `published_at`, `image_url`, `attachments: List<AttachmentItemDto>`, `hashtags`, `ratings`, `likes_count`, `comments_count`, `bookmarks_count`, `reposts_count`, `is_liked`, `is_bookmarked`, `user_id`, `user: UserSummaryDto?`, `repost_of: PostRepostDto?`.
  - `GET /posts/` with query params `tab` (`"for_you"|"network"|"trending"|"all"`), `hashtag`, `post_type`, `author_open_to`, `q`, `cursor`, `offset`, `limit` -> `{"data": List<PostDto>, "next_cursor": Int?, "next_offset": Int?}`.
  - `GET /posts/me/`, `GET /posts/me/bookmarks`, `GET /posts/{post_id}`, `PUT /posts/{post_id}`, `DELETE /posts/{post_id}`.
  - `POST /posts/` multipart supporting `title`, `content`, `hashtags`, `published`, `post_type`, `visibility`, `repost_of_id`, `attachments_json` (JSON array of `AttachmentItemDto`), AND multiple `@Part files: List<MultipartBody.Part>`.
  - `POST /posts/{post_id}/rate` -> `{"message", "new_rating", "likes_count", "is_liked"}` (use `is_liked` & `likes_count` for accurate UI state!).
  - `POST /posts/{post_id}/bookmark` -> `{"bookmarks_count", "is_bookmarked"}`.
  - `GET /posts/{post_id}/comments`, `POST /posts/{post_id}/comments` (`{"content", "parent_id"}`), `PUT /posts/{post_id}/comments/{comment_id}` (`{"content"}`), `DELETE /posts/{post_id}/comments/{comment_id}`, `POST /posts/{post_id}/report` (`{"reason"}`).
- **Multi-Attachments & Resumable Chunked Upload**:
  - `POST /media/upload-batch?folder=posts|chat` (multiple `files`) -> `{"count", "storage", "attachments": List<AttachmentItemDto>}`.
  - Resumable upload client helper (`ResumableUploader.kt`) for large videos/PDFs/files with progress bar + pause/retry:
    1. `POST /media/uploads/init` (`{"filename", "mime_type", "total_size", "folder"}`) -> `{"session_id", "chunk_size", "uploaded_bytes", ...}`
    2. `GET /media/uploads/{session_id}` (resume offset check)
    3. `PATCH /media/uploads/{session_id}?offset=...` (chunk `MultipartBody.Part`, auto-syncing on HTTP `409` via `X-Uploaded-Bytes` header)
    4. `POST /media/uploads/{session_id}/complete` -> returns `AttachmentItemDto`
    5. `DELETE /media/uploads/{session_id}` (cancel).
- **Explore & Notifications**:
  - `GET /explore/trending` -> `{"trending_hashtags": [{"tag", "posts_count"}], "suggested_users": List<UserSummaryDto>}`
  - `GET /explore/people?open_to=...&skill=...&hashtag=...&q=...&limit=20` -> `{"people": List<UserSummaryDto>}`
  - `GET /notifications` -> `{"unread_count": Int, "notifications": [...]}`
  - `POST /notifications/{notif_id}/read`, `POST /notifications/read-all`

### 3. Firebase Realtime Chatflow & Push Notifications (Safe Optional Guard!)
- IMPORTANT for Gradle build stability: guard `google-services` plugin in `app/build.gradle.kts` (`if (file("google-services.json").exists()) { apply(plugin = "com.google.gms.google-services") }`) AND wrap Firebase SDK calls with `FirebaseApp.getApps(context).isNotEmpty()` checks so the app compiles and runs cleanly even before `google-services.json` is dropped in!
- Add Firebase Auth (`signInWithCustomToken`), Cloud Firestore, and Firebase Cloud Messaging dependencies safely.
- Implement `FirebaseChatManager` matching Firestore rules:
  - Conversations: `conversations/{convId}` (`participants: [uid1, uid2]` sorted, `lastMessage`, `updatedAt`) and `conversations/{convId}/messages/{msgId}` (`senderId`, `text`, `attachments`, `sharedPostId`, `deletedFor: []`, `isDeleted: false`, `createdAt`, `editedAt`).
  - Niche Community Rooms: `rooms/{roomSlug}/messages/{msgId}` (join `#fastapi`, `#coding`, `#design`, `#krishna`, etc.).
  - Support **Delete for Me** (adds current `uid` to `deletedFor` array on message doc) and **Delete for Everyone** (sender updates `isDeleted = true`, clears text/attachments or deletes doc, updates conversation `lastMessage`, and calls `POST /chat/message-deleted`).
  - After sending a DM, call `POST /chat/notify` (`{"recipient_id", "conversation_id", "message_preview", "has_attachments"}`).
  - Use `GET /chat/contacts?q=...` to pick contacts to start chats.
  - Register FCM device token on login via `POST /users/me/devices` and handle foreground/tap notifications in `BlogInMessagingService`.

### 4. Polished LinkedIn-Inspired UI Screens (`ui/screens/`, `ui/components/`)
Replace the placeholder onboarding-first layout with a crisp, complete flow (fixing deprecated `Icons.Filled/Outlined.Article` warnings by using `Icons.AutoMirrored.Outlined.Article` / `Icons.Filled.Newspaper`):
1. **Auth & Onboarding Screen** (when unauthenticated): Clean Sign In / Sign Up tabs (step 1: credentials + optional headline + private toggle; step 2: select niche hashtags + skills + "Open To" badge), plus a subtle top pill to configure or test the FastAPI Server URL (`Connect / Deploy`) anytime.
2. **Feed Screen**: Top bar with Search, Notifications bell (with live unread badge), Saved Bookmarks shortcut, and **3 Feed Tabs (`For You` | `Network` | `Trending`)** + filter chips (`All`, `Insight`, `Showcase`, `Question`, `Opportunity`, `Resource`, plus niche hashtags & `Open To` filter). Each `PostCard` shows author headline + `open_to` pill, `post_type` badge, quoted `repost_of` card if reposted, multi-attachment gallery/PDF document chips (download/open), **Like**, **Comment**, **Repost/Quote**, **Bookmark**, **Share**, and owner Edit/Delete/Report menu. Floating `+` button opens **Multi-Attachment Post Composer** (pick multiple images/PDFs/videos with upload progress bar & resumable retry!).
3. **Post Detail & Threaded Comments Modal/Screen**: View full post + attachments + root comments + indented replies, reply button, and **Edit / Delete** actions on your own comments (or delete on your own post).
4. **People & Craft Discovery Screen**: Search bar, `Open To` filter chips (`Collaborating`, `Mentoring`, `Hiring`, `Freelance`), **Trending Niche Hashtags**, **Suggested Builders** (`GET /explore/trending`, `GET /explore/people`), and **Follow / Connect with Note** dialog.
5. **Chat Tab & Conversation Screen**: Switch between **Direct Messages** and **Niche Rooms**, start new chat from `/chat/contacts`, real-time message list, typing/online badge, multi-attachment sender, and long-press message sheet (**Copy**, **Delete for Me**, **Delete for Everyone**).
6. **Activity & Requests Screen**: Incoming follow/connect requests card (showing intro `note` + **Accept** / **Decline** buttons) + chronological notifications list with **Mark all read** and tap-to-open target post or profile.
7. **Rich Craft Profile & Connect/Deploy Screen**: Profile completeness bar, headline, location, `open_to` badge, clickable GitHub/LinkedIn/Website links, Skills chips, Preferred Hashtags editor, **Showcase Projects** list + Add/Delete Project dialog, Followers/Following/Saved Posts tabs, Edit Profile (with Avatar upload), and Server Connection + Free Deployment settings modal/sheet.

Ensure clean Kotlin compilation with zero unresolved imports or deprecation warnings.

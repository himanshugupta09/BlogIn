package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

enum class FollowStatus(val wireValue: String) {
    NOT_FOLLOWING("none"),
    FOLLOWING("accepted"),
    REQUESTED("pending");

    companion object {
        fun fromWire(value: String?): FollowStatus = when (value?.lowercase()) {
            "accepted", "following", "connected" -> FOLLOWING
            "pending", "requested" -> REQUESTED
            else -> NOT_FOLLOWING
        }
    }
}

enum class PostType(val apiValue: String, val label: String) {
    INSIGHT("insight", "Insight"),
    SHOWCASE("showcase", "Showcase"),
    QUESTION("question", "Question"),
    OPPORTUNITY("opportunity", "Opportunity"),
    RESOURCE("resource", "Resource");

    companion object {
        fun fromApi(value: String?): PostType =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: INSIGHT
    }
}

enum class FeedTab(val apiValue: String, val label: String) {
    FOR_YOU("for_you", "For You"),
    NETWORK("network", "Network"),
    TRENDING("trending", "Trending"),
    ALL("all", "All")
}

object OpenToOptions {
    val all = listOf(
        "Collaborating",
        "Hiring",
        "Open to work",
        "Mentoring",
        "Feedback",
        "Freelance"
    )

    private val displayToWire = mapOf(
        "collaborating" to "collaborating",
        "hiring" to "hiring",
        "open to work" to "open_to_work",
        "open_to_work" to "open_to_work",
        "mentoring" to "mentoring",
        "feedback" to "feedback",
        "freelance" to "freelance",
        "none" to "none"
    )

    private val wireToDisplay = mapOf(
        "collaborating" to "Collaborating",
        "hiring" to "Hiring",
        "open_to_work" to "Open to work",
        "open to work" to "Open to work",
        "mentoring" to "Mentoring",
        "feedback" to "Feedback",
        "freelance" to "Freelance"
    )

    fun toWire(value: String?): String? {
        val clean = value?.trim() ?: return null
        if (clean.isBlank()) return null
        val lower = clean.lowercase()
        return displayToWire[lower] ?: lower.replace(Regex("\\s+"), "_")
    }

    fun toDisplay(value: String?): String? {
        val clean = value?.trim() ?: return null
        if (clean.isBlank() || clean.equals("none", ignoreCase = true)) return null
        return wireToDisplay[clean.lowercase()] ?: clean
    }
}

enum class ThemePreference(val wireValue: String, val label: String) {
    SYSTEM("system", "Auto"),
    LIGHT("light", "Day"),
    DARK("dark", "Night");

    companion object {
        fun fromWire(value: String?): ThemePreference =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: SYSTEM
    }
}

object SuggestedNicheTags {
    val all = listOf(
        "android", "kotlin", "fastapi", "python", "ai", "design",
        "indiehacker", "backend", "opensource", "startups", "rust", "product"
    )
}

data class SessionConfig(
    val baseUrl: String = DEFAULT_BASE_URL,
    val accessToken: String = "",
    val refreshToken: String = "",
    val fcmDeviceToken: String = "",
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val currentUserId: Int = -1,
    val currentUsername: String = "",
    val currentName: String = "",
    val currentEmail: String = "",
    val currentHeadline: String = "",
    val currentBio: String = "",
    val currentLocation: String = "",
    val currentOpenTo: String = "",
    val currentWebsiteUrl: String = "",
    val currentGithubUrl: String = "",
    val currentLinkedinUrl: String = "",
    val currentSkills: List<String> = emptyList(),
    val currentPreferredHashtags: List<String> = emptyList(),
    val currentProfilePic: String? = null,
    val currentIsPrivate: Boolean = false,
    val currentIsVerified: Boolean = false,
    val isServerAdmin: Boolean = false,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val postsCount: Int = 0,
    val profileCompleteness: Int = 0,
    val joinedAt: String? = null
) {
    val isServerConfigured: Boolean get() = baseUrl.isNotBlank()
    val isAuthenticated: Boolean get() = baseUrl.isNotBlank() && accessToken.isNotBlank()
    val canAccessServerSettings: Boolean
        get() = isServerAdmin || currentEmail.trim().equals(SERVER_ADMIN_EMAIL, ignoreCase = true)

    companion object {
        const val DEFAULT_BASE_URL = "https://blogram-api.onrender.com"
        const val EMULATOR_BASE_URL = "http://10.0.2.2:8000"
        const val SERVER_ADMIN_EMAIL = "himanshug092003@gmail.com"
    }
}

data class AttachmentItem(
    val url: String,
    val type: String, // image | video | audio | document
    val name: String? = null,
    val mimeType: String? = null,
    val size: Int? = null
)

data class RepostSummary(
    val id: Int,
    val title: String,
    val content: String,
    val postType: PostType,
    val imageUrl: String?,
    val publishedAt: String?,
    val shareUrl: String? = null,
    val authorUsername: String,
    val authorName: String,
    val authorHeadline: String?,
    val authorProfilePic: String?
)

data class FeedPost(
    val id: Int,
    val title: String,
    val content: String,
    val postType: PostType = PostType.INSIGHT,
    val visibility: String = "public",
    val hashtags: List<String> = emptyList(),
    val rawHashtags: String? = null,
    val imageUrl: String? = null,
    val attachments: List<AttachmentItem> = emptyList(),
    val ratings: Int = 0,
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val bookmarksCount: Int = 0,
    val repostsCount: Int = 0,
    val isLiked: Boolean = false,
    val isBookmarked: Boolean = false,
    val publishedAt: String? = null,
    val shareUrl: String? = null,
    val authorId: Int,
    val authorUsername: String,
    val authorName: String,
    val authorHeadline: String? = null,
    val authorProfilePic: String? = null,
    val authorIsPrivate: Boolean = false,
    val authorIsVerified: Boolean = false,
    val authorOpenTo: String? = null,
    val authorFollowStatus: FollowStatus = FollowStatus.NOT_FOLLOWING,
    val repostOf: RepostSummary? = null
)

data class CreatorProfile(
    val id: Int,
    val username: String,
    val name: String,
    val headline: String? = null,
    val bio: String? = null,
    val location: String? = null,
    val openTo: String? = null,
    val websiteUrl: String? = null,
    val githubUrl: String? = null,
    val linkedinUrl: String? = null,
    val skills: List<String> = emptyList(),
    val preferredHashtags: List<String> = emptyList(),
    val profilePic: String? = null,
    val isPrivate: Boolean = false,
    val isVerified: Boolean = false,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val postsCount: Int = 0,
    val followStatus: FollowStatus = FollowStatus.NOT_FOLLOWING,
    val connectionStatus: String? = null,
    val isBlocked: Boolean = false,
    val isFollowerOfMe: Boolean = false,
    val joinedAt: String? = null,
    val projects: List<UserProject> = emptyList()
)

data class UserProject(
    val id: Int,
    val title: String,
    val summary: String,
    val techTags: List<String> = emptyList(),
    val linkUrl: String? = null,
    val createdAt: String? = null
)

data class PostComment(
    val id: Int,
    val postId: Int,
    val parentId: Int? = null,
    val content: String,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val authorId: Int,
    val authorUsername: String,
    val authorName: String,
    val authorHeadline: String? = null,
    val authorProfilePic: String? = null,
    val authorIsVerified: Boolean = false
)

data class IncomingFollowRequest(
    val followerId: Int,
    val username: String,
    val name: String,
    val headline: String?,
    val profilePic: String?,
    val isVerified: Boolean,
    val kind: String,
    val note: String?,
    val createdAt: String?
)

data class AppNotification(
    val id: Int,
    val recipientId: Int,
    val actorId: Int,
    val type: String,
    val message: String,
    val isRead: Boolean,
    val createdAt: String?
)

data class TrendingTag(
    val tag: String,
    val count: Int = 0
)

// ==================== FastAPI DTOs ====================

@JsonClass(generateAdapter = true)
data class HealthResponseDto(
    val status: String? = null,
    val message: String? = null,
    @Json(name = "firebase_enabled") val firebaseEnabled: Boolean? = null,
    @Json(name = "cloudinary_enabled") val cloudinaryEnabled: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class LoginRequestDto(
    val username: String,
    val password: String
)

@JsonClass(generateAdapter = true)
data class SignupRequestDto(
    val username: String,
    val name: String,
    val email: String,
    val password: String,
    @Json(name = "is_private") val isPrivate: Boolean = false,
    @Json(name = "preferred_hashtags") val preferredHashtags: List<String> = emptyList(),
    val headline: String? = null,
    val location: String? = null,
    @Json(name = "open_to") val openTo: String? = null,
    val skills: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RefreshTokenRequestDto(
    @Json(name = "refresh_token") val refreshToken: String
)

@JsonClass(generateAdapter = true)
data class AuthResponseDto(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "token_type") val tokenType: String? = "bearer",
    val user: UserMeDto? = null
)

@JsonClass(generateAdapter = true)
data class FirebaseTokenResponseDto(
    @Json(name = "firebase_token") val firebaseToken: String,
    val uid: String,
    val username: String? = null
)

@JsonClass(generateAdapter = true)
data class UserSummaryDto(
    val id: Int,
    val username: String,
    val name: String? = null,
    val headline: String? = null,
    @Json(name = "profile_pic") val profilePic: String? = null,
    @Json(name = "is_private") val isPrivate: Boolean? = false,
    @Json(name = "is_verified") val isVerified: Boolean? = false,
    @Json(name = "open_to") val openTo: String? = null
)

@JsonClass(generateAdapter = true)
data class UserProjectDto(
    val id: Int,
    val title: String,
    val summary: String,
    @Json(name = "tech_tags") val techTags: List<String> = emptyList(),
    @Json(name = "link_url") val linkUrl: String? = null,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class UserProjectCreateDto(
    val title: String,
    val summary: String,
    @Json(name = "tech_tags") val techTags: List<String> = emptyList(),
    @Json(name = "link_url") val linkUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class UserProfileDto(
    val id: Int,
    val username: String,
    val name: String? = null,
    val headline: String? = null,
    val bio: String? = null,
    val location: String? = null,
    @Json(name = "open_to") val openTo: String? = null,
    @Json(name = "website_url") val websiteUrl: String? = null,
    @Json(name = "github_url") val githubUrl: String? = null,
    @Json(name = "linkedin_url") val linkedinUrl: String? = null,
    @Json(name = "profile_pic") val profilePic: String? = null,
    @Json(name = "is_private") val isPrivate: Boolean? = false,
    @Json(name = "is_verified") val isVerified: Boolean? = false,
    val skills: List<String>? = emptyList(),
    @Json(name = "preferred_hashtags") val preferredHashtags: List<String>? = emptyList(),
    @Json(name = "followers_count") val followersCount: Int? = 0,
    @Json(name = "following_count") val followingCount: Int? = 0,
    @Json(name = "posts_count") val postsCount: Int? = 0,
    @Json(name = "is_following") val isFollowing: Boolean? = false,
    @Json(name = "is_requested") val isRequested: Boolean? = false,
    @Json(name = "connection_status") val connectionStatus: String? = null,
    @Json(name = "is_blocked") val isBlocked: Boolean? = false,
    @Json(name = "joined_at") val joinedAt: String? = null,
    val projects: List<UserProjectDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class UserMeDto(
    val id: Int,
    val username: String,
    val name: String? = null,
    val email: String? = null,
    val headline: String? = null,
    val bio: String? = null,
    val location: String? = null,
    @Json(name = "open_to") val openTo: String? = null,
    @Json(name = "website_url") val websiteUrl: String? = null,
    @Json(name = "github_url") val githubUrl: String? = null,
    @Json(name = "linkedin_url") val linkedinUrl: String? = null,
    @Json(name = "profile_pic") val profilePic: String? = null,
    @Json(name = "is_private") val isPrivate: Boolean? = false,
    @Json(name = "is_verified") val isVerified: Boolean? = false,
    @Json(name = "is_server_admin") val isServerAdmin: Boolean? = false,
    val skills: List<String>? = emptyList(),
    @Json(name = "preferred_hashtags") val preferredHashtags: List<String>? = emptyList(),
    @Json(name = "followers_count") val followersCount: Int? = 0,
    @Json(name = "following_count") val followingCount: Int? = 0,
    @Json(name = "posts_count") val postsCount: Int? = 0,
    @Json(name = "profile_completeness") val profileCompleteness: Int? = 0,
    @Json(name = "joined_at") val joinedAt: String? = null,
    val projects: List<UserProjectDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class ProfileUpdateRequestDto(
    val name: String? = null,
    val username: String? = null,
    val headline: String? = null,
    val bio: String? = null,
    val location: String? = null,
    @Json(name = "open_to") val openTo: String? = null,
    @Json(name = "website_url") val websiteUrl: String? = null,
    @Json(name = "github_url") val githubUrl: String? = null,
    @Json(name = "linkedin_url") val linkedinUrl: String? = null,
    val skills: List<String>? = null,
    @Json(name = "preferred_hashtags") val preferredHashtags: List<String>? = null,
    @Json(name = "profile_pic") val profilePic: String? = null,
    @Json(name = "is_private") val isPrivate: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class ProfileUpdateResponseDto(
    val message: String? = null,
    val user: UserMeDto? = null
)

@JsonClass(generateAdapter = true)
data class AvatarUrlRequestDto(
    val url: String
)

@JsonClass(generateAdapter = true)
data class AvatarUploadResponseDto(
    val message: String? = null,
    @Json(name = "profile_pic") val profilePic: String? = null,
    val url: String? = null,
    val user: UserMeDto? = null
)

@JsonClass(generateAdapter = true)
data class HashtagsUpdateRequestDto(
    val hashtags: List<String>
)

@JsonClass(generateAdapter = true)
data class FollowRequestBodyDto(
    val kind: String = "follow", // "follow" | "connect"
    val note: String? = null
)

@JsonClass(generateAdapter = true)
data class FollowActionResponseDto(
    val message: String? = null,
    val status: String? = null // "pending" | "accepted"
)

@JsonClass(generateAdapter = true)
data class FollowRequestItemDto(
    val id: Int? = null,
    @Json(name = "follower_id") val followerId: Int? = null,
    val kind: String? = "follow",
    val note: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
    val follower: UserSummaryDto? = null,
    val user: UserSummaryDto? = null
)

@JsonClass(generateAdapter = true)
data class FollowRequestsResponseDto(
    val requests: List<FollowRequestItemDto>? = emptyList(),
    val data: List<FollowRequestItemDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class DeviceRegisterRequestDto(
    val token: String,
    val platform: String = "android"
)

@JsonClass(generateAdapter = true)
data class AttachmentItemDto(
    val url: String,
    val type: String = "image",
    val name: String? = null,
    @Json(name = "mime_type") val mimeType: String? = null,
    val size: Int? = null
)

@JsonClass(generateAdapter = true)
data class PostRepostDto(
    val id: Int,
    val title: String? = "",
    val content: Any? = null,
    @Json(name = "post_type") val postType: String? = "insight",
    @Json(name = "image_url") val imageUrl: String? = null,
    val attachments: List<AttachmentItemDto>? = emptyList(),
    @Json(name = "published_at") val publishedAt: String? = null,
    @Json(name = "share_url") val shareUrl: String? = null,
    val user: UserSummaryDto? = null
)

@JsonClass(generateAdapter = true)
data class PostDto(
    val id: Int,
    val title: String? = "",
    val content: Any? = null,
    @Json(name = "post_type") val postType: String? = "insight",
    val visibility: String? = "public",
    val published: Boolean? = true,
    @Json(name = "published_at") val publishedAt: String? = null,
    @Json(name = "share_url") val shareUrl: String? = null,
    @Json(name = "image_url") val imageUrl: String? = null,
    val attachments: List<AttachmentItemDto>? = emptyList(),
    val hashtags: String? = null,
    val ratings: Int? = 0,
    @Json(name = "likes_count") val likesCount: Int? = null,
    @Json(name = "comments_count") val commentsCount: Int? = 0,
    @Json(name = "bookmarks_count") val bookmarksCount: Int? = 0,
    @Json(name = "reposts_count") val repostsCount: Int? = 0,
    @Json(name = "is_liked") val isLiked: Boolean? = false,
    @Json(name = "is_bookmarked") val isBookmarked: Boolean? = false,
    @Json(name = "user_id") val userId: Int? = null,
    val user: UserSummaryDto? = null,
    @Json(name = "repost_of") val repostOf: PostRepostDto? = null
)

@JsonClass(generateAdapter = true)
data class SharePostResponseDto(
    @Json(name = "post_id") val postId: Int,
    @Json(name = "share_url") val shareUrl: String,
    @Json(name = "deep_link") val deepLink: String? = null,
    val title: String? = null,
    @Json(name = "author_username") val authorUsername: String? = null,
    @Json(name = "share_text") val shareText: String? = null
)

@JsonClass(generateAdapter = true)
data class PostsEnvelopeDto(
    val data: List<PostDto> = emptyList(),
    @Json(name = "next_cursor") val nextCursor: Int? = null,
    @Json(name = "next_offset") val nextOffset: Int? = null
)

@JsonClass(generateAdapter = true)
data class PostUpdateRequestDto(
    val title: String? = null,
    val content: String? = null,
    val hashtags: String? = null,
    @Json(name = "post_type") val postType: String? = null,
    val visibility: String? = null,
    val published: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class MessageResponseDto(
    val message: String? = null
)

@JsonClass(generateAdapter = true)
data class RateResponseDto(
    val message: String? = null,
    @Json(name = "new_rating") val newRating: Int? = null,
    @Json(name = "likes_count") val likesCount: Int? = null,
    @Json(name = "is_liked") val isLiked: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class BookmarkResponseDto(
    val message: String? = null,
    @Json(name = "is_bookmarked") val isBookmarked: Boolean? = null,
    @Json(name = "bookmarks_count") val bookmarksCount: Int? = null
)

@JsonClass(generateAdapter = true)
data class CommentCreateRequestDto(
    val content: String,
    @Json(name = "parent_id") val parentId: Int? = null
)

@JsonClass(generateAdapter = true)
data class CommentUpdateRequestDto(
    val content: String
)

@JsonClass(generateAdapter = true)
data class CommentDto(
    val id: Int,
    @Json(name = "post_id") val postId: Int,
    @Json(name = "parent_id") val parentId: Int? = null,
    val content: String,
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null,
    val author: UserSummaryDto? = null
)

@JsonClass(generateAdapter = true)
data class ReportRequestDto(
    val reason: String
)

@JsonClass(generateAdapter = true)
data class FollowersResponseDto(
    val followers: List<UserProfileDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class FollowingResponseDto(
    val following: List<UserProfileDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class SearchUsersResponseDto(
    val users: List<UserProfileDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MediaSignRequestDto(
    val filename: String,
    @Json(name = "mime_type") val mimeType: String,
    @Json(name = "total_size") val totalSize: Long,
    val folder: String = "posts"
)

@JsonClass(generateAdapter = true)
data class MediaSignResponseDto(
    val provider: String? = null, // "cloudinary" | "r2" | "b2" | "s3"
    val method: String? = "POST", // "POST" | "PUT"
    @Json(name = "upload_url") val uploadUrl: String,
    val fields: Map<String, String>? = null,
    val headers: Map<String, String>? = null,
    @Json(name = "public_url") val publicUrl: String? = null,
    @Json(name = "asset_url") val assetUrl: String? = null,
    @Json(name = "file_url") val fileUrl: String? = null,
    @Json(name = "public_id") val publicId: String? = null,
    @Json(name = "storage_key") val storageKey: String? = null,
    @Json(name = "object_key") val objectKey: String? = null,
    val key: String? = null,
    @Json(name = "session_id") val sessionId: String? = null,
    @Json(name = "attachment_type") val attachmentType: String? = null,
    @Json(name = "resource_type") val resourceType: String? = null,
    @Json(name = "recommended_chunk_bytes") val recommendedChunkBytes: Int? = null,
    @Json(name = "chunk_size") val chunkSize: Int? = null,
    @Json(name = "upload_id") val uploadId: String? = null
)

@JsonClass(generateAdapter = true)
data class MediaConfirmRequestDto(
    val url: String,
    val filename: String,
    @Json(name = "mime_type") val mimeType: String = "application/octet-stream",
    val folder: String = "posts",
    val size: Int = 0,
    @Json(name = "session_id") val sessionId: String? = null,
    val storage: String? = null
)

@JsonClass(generateAdapter = true)
data class MediaConfirmResponseDto(
    val attachment: AttachmentItemDto? = null,
    val url: String? = null,
    val storage: String? = null,
    @Json(name = "session_id") val sessionId: String? = null,
    val type: String? = null,
    val name: String? = null,
    @Json(name = "mime_type") val mimeType: String? = null,
    val size: Int? = null
)

@JsonClass(generateAdapter = true)
data class UploadBatchResponseDto(
    val count: Int = 0,
    val storage: String? = null,
    val attachments: List<AttachmentItemDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class UploadInitRequestDto(
    val filename: String,
    @Json(name = "mime_type") val mimeType: String,
    @Json(name = "total_size") val totalSize: Long,
    val folder: String = "posts"
)

@JsonClass(generateAdapter = true)
data class UploadInitResponseDto(
    @Json(name = "session_id") val sessionId: String,
    @Json(name = "uploaded_bytes") val uploadedBytes: Long? = 0L,
    @Json(name = "chunk_size") val chunkSize: Int? = null,
    @Json(name = "total_size") val totalSize: Long? = null
)

@JsonClass(generateAdapter = true)
data class UploadStatusResponseDto(
    @Json(name = "session_id") val sessionId: String? = null,
    @Json(name = "uploaded_bytes") val uploadedBytes: Long = 0L,
    @Json(name = "total_size") val totalSize: Long = 0L,
    val status: String? = null
)

@JsonClass(generateAdapter = true)
data class UploadCompleteResponseDto(
    val attachment: AttachmentItemDto? = null,
    val url: String? = null,
    val type: String? = null,
    val name: String? = null,
    @Json(name = "mime_type") val mimeType: String? = null,
    val size: Int? = null
)

@JsonClass(generateAdapter = true)
data class TrendingTagDto(
    val tag: String? = null,
    val hashtag: String? = null,
    val name: String? = null,
    val count: Int? = 0,
    @Json(name = "posts_count") val postsCount: Int? = null
)

@JsonClass(generateAdapter = true)
data class ExploreTrendingResponseDto(
    val hashtags: List<TrendingTagDto>? = emptyList(),
    @Json(name = "trending_hashtags") val trendingHashtags: List<TrendingTagDto>? = emptyList(),
    val posts: List<PostDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class ExplorePeopleResponseDto(
    val people: List<UserProfileDto>? = emptyList(),
    val users: List<UserProfileDto>? = emptyList(),
    val data: List<UserProfileDto>? = emptyList()
)

@JsonClass(generateAdapter = true)
data class NotificationsResponseDto(
    @Json(name = "unread_count") val unreadCount: Int = 0,
    val notifications: List<NotificationDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class NotificationDto(
    val id: Int,
    @Json(name = "recipient_id") val recipientId: Int,
    @Json(name = "actor_id") val actorId: Int,
    val type: String = "info",
    val message: String = "",
    @Json(name = "is_read") val isRead: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class ChatNotifyRequestDto(
    @Json(name = "recipient_id") val recipientId: Int,
    @Json(name = "conversation_id") val conversationId: String,
    val text: String,
    @Json(name = "sender_name") val senderName: String? = null
)

@JsonClass(generateAdapter = true)
data class ChatMessageDeletedRequestDto(
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "message_id") val messageId: String,
    @Json(name = "recipient_id") val recipientId: Int? = null
)

@JsonClass(generateAdapter = true)
data class MediaDeleteRequestDto(
    val url: String,
    @Json(name = "session_id") val sessionId: String? = null
)

@JsonClass(generateAdapter = true)
data class ChatAttachmentDeletedRequestDto(
    @Json(name = "conversation_id") val conversationId: String? = null,
    @Json(name = "room_slug") val roomSlug: String? = null,
    @Json(name = "message_id") val messageId: String,
    @Json(name = "attachment_url") val attachmentUrl: String,
    @Json(name = "remaining_count") val remainingCount: Int = 0,
    @Json(name = "recipient_id") val recipientId: Int? = null
)

@JsonClass(generateAdapter = true)
data class ChatReactionRequestDto(
    @Json(name = "recipient_id") val recipientId: Int? = null,
    @Json(name = "conversation_id") val conversationId: String? = null,
    @Json(name = "room_slug") val roomSlug: String? = null,
    @Json(name = "message_id") val messageId: String,
    val emoji: String? = null,
    @Json(name = "message_preview") val messagePreview: String? = null
)

@JsonClass(generateAdapter = true)
data class ChatContactsResponseDto(
    val contacts: List<UserSummaryDto>? = emptyList(),
    val users: List<UserSummaryDto>? = emptyList()
)

// ==================== Helpers for Payload Normalization ====================

fun extractReadableContent(raw: Any?): String {
    if (raw == null) return ""
    return when (raw) {
        is String -> raw.trim()
        is Map<*, *> -> {
            val directText = raw["text"] ?: raw["body"] ?: raw["content"]
            if (directText is String) return directText.trim()
            val blocks = raw["blocks"] as? List<*>
            if (blocks != null) {
                blocks.mapNotNull { block ->
                    val map = block as? Map<*, *>
                    val data = map?.get("data") as? Map<*, *>
                    (data?.get("text") ?: map?.get("text"))?.toString()
                }.joinToString("\n\n").trim()
            } else {
                raw.values.joinToString("\n") { it?.toString().orEmpty() }.trim()
            }
        }
        is List<*> -> raw.joinToString("\n") { extractReadableContent(it) }.trim()
        else -> raw.toString()
    }
}

fun resolveMediaUrl(baseUrl: String, pathOrUrl: String?): String? {
    val clean = pathOrUrl?.trim()
    if (clean.isNullOrBlank()) return null
    if (clean.startsWith("http://") || clean.startsWith("https://")) return clean
    val trimmedBase = baseUrl.trimEnd('/')
    if (trimmedBase.isBlank()) return null
    val normalizedPath = if (clean.startsWith("/")) clean else "/$clean"
    return "$trimmedBase$normalizedPath"
}

fun parseHashtags(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.replace(",", " ")
        .split(Regex("\\s+"))
        .map { it.trim().removePrefix("#") }
        .filter { it.isNotBlank() }
        .distinct()
}

fun UserProfileDto.toDomain(baseUrl: String, fallbackFollowStatus: FollowStatus = FollowStatus.NOT_FOLLOWING): CreatorProfile {
    val resolvedStatus = when {
        isFollowing == true -> FollowStatus.FOLLOWING
        isRequested == true -> FollowStatus.REQUESTED
        !connectionStatus.isNullOrBlank() -> FollowStatus.fromWire(connectionStatus)
        else -> fallbackFollowStatus
    }
    return CreatorProfile(
        id = id,
        username = username,
        name = name?.takeIf { it.isNotBlank() } ?: username,
        headline = headline,
        bio = bio,
        location = location,
        openTo = openTo,
        websiteUrl = websiteUrl,
        githubUrl = githubUrl,
        linkedinUrl = linkedinUrl,
        skills = skills.orEmpty(),
        preferredHashtags = preferredHashtags.orEmpty(),
        profilePic = resolveMediaUrl(baseUrl, profilePic),
        isPrivate = isPrivate ?: false,
        isVerified = isVerified ?: false,
        followersCount = followersCount ?: 0,
        followingCount = followingCount ?: 0,
        postsCount = postsCount ?: 0,
        followStatus = resolvedStatus,
        connectionStatus = connectionStatus,
        isBlocked = isBlocked ?: false,
        joinedAt = joinedAt,
        projects = projects.orEmpty().map {
            UserProject(
                id = it.id,
                title = it.title,
                summary = it.summary,
                techTags = it.techTags,
                linkUrl = it.linkUrl,
                createdAt = it.createdAt
            )
        }
    )
}

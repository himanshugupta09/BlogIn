package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.firebase.ChatConversation
import com.example.data.firebase.ChatMessage
import com.example.data.firebase.FirebaseBridgeStatus
import com.example.data.firebase.FirebaseChatManager
import com.example.data.local.BlogInCacheDatabase
import com.example.data.local.CachedCreatorEntity
import com.example.data.local.CachedPostEntity
import com.example.data.local.ServerConfigStore
import com.example.data.model.AppNotification
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentItemDto
import com.example.data.model.AvatarUrlRequestDto
import com.example.data.model.BookmarkResponseDto
import com.example.data.model.ChatAttachmentDeletedRequestDto
import com.example.data.model.ChatMessageDeletedRequestDto
import com.example.data.model.ChatNotifyRequestDto
import com.example.data.model.ChatReactionRequestDto
import com.example.data.model.CommentCreateRequestDto
import com.example.data.model.CommentUpdateRequestDto
import com.example.data.model.CreatorProfile
import com.example.data.model.DeviceRegisterRequestDto
import com.example.data.model.FeedPost
import com.example.data.model.FeedTab
import com.example.data.model.FollowRequestBodyDto
import com.example.data.model.FollowStatus
import com.example.data.model.HashtagsUpdateRequestDto
import com.example.data.model.IncomingFollowRequest
import com.example.data.model.LoginRequestDto
import com.example.data.model.OpenToOptions
import com.example.data.model.PostComment
import com.example.data.model.PostDto
import com.example.data.model.PostRepostDto
import com.example.data.model.PostType
import com.example.data.model.ProfileUpdateRequestDto
import com.example.data.model.RateResponseDto
import com.example.data.model.ReportRequestDto
import com.example.data.model.RepostSummary
import com.example.data.model.SessionConfig
import com.example.data.model.SharePostResponseDto
import com.example.data.model.SignupRequestDto
import com.example.data.model.ThemePreference
import com.example.data.model.TrendingTag
import com.example.data.model.UserMeDto
import com.example.data.model.UserProfileDto
import com.example.data.model.UserProject
import com.example.data.model.UserProjectCreateDto
import com.example.data.model.UserSummaryDto
import com.example.data.model.extractReadableContent
import com.example.data.model.parseHashtags
import com.example.data.model.resolveMediaUrl
import com.example.data.model.toDomain
import com.example.data.remote.BlogInApiService
import com.example.data.remote.BlogInNetworkFactory
import com.example.data.remote.LocalMediaSelection
import com.example.data.remote.ResumableUploader
import com.squareup.moshi.Types
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

data class HealthCheckResult(
    val reachable: Boolean,
    val latencyMs: Long,
    val statusText: String,
    val firebaseEnabled: Boolean = false,
    val cloudinaryEnabled: Boolean = false,
    val errorDetail: String? = null
)

data class FeedPageResult(
    val fetchedCount: Int,
    val nextCursor: Int?,
    val nextOffset: Int?
)

data class NotificationsPayload(
    val unreadCount: Int,
    val items: List<AppNotification>
)

data class ExploreTrendingPayload(
    val hashtags: List<TrendingTag>,
    val posts: List<FeedPost>
)

class BlogInRepository(
    private val context: Context,
    private val configStore: ServerConfigStore,
    private val database: BlogInCacheDatabase,
    val chatManager: FirebaseChatManager = FirebaseChatManager(context)
) {
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cachedBaseUrl = AtomicReference(SessionConfig.DEFAULT_BASE_URL)
    private val cachedAccessToken = AtomicReference("")
    private val cachedRefreshToken = AtomicReference("")

    private val attachmentsListAdapter = BlogInNetworkFactory.moshi.adapter<List<AttachmentItemDto>>(
        Types.newParameterizedType(List::class.java, AttachmentItemDto::class.java)
    )
    private val repostAdapter = BlogInNetworkFactory.moshi.adapter(PostRepostDto::class.java)

    val api: BlogInApiService = BlogInNetworkFactory.create(
        baseUrlProvider = { cachedBaseUrl.get() },
        accessTokenProvider = { cachedAccessToken.get() },
        refreshTokenProvider = { cachedRefreshToken.get() },
        onTokensRefreshed = { newAccess, newRefresh ->
            cachedAccessToken.set(newAccess)
            if (!newRefresh.isNullOrBlank()) {
                cachedRefreshToken.set(newRefresh)
            }
            repoScope.launch {
                configStore.saveTokens(newAccess, newRefresh)
            }
        },
        onAuthExpired = {
            cachedAccessToken.set("")
            cachedRefreshToken.set("")
            repoScope.launch {
                configStore.clearSession(keepBaseUrl = true)
            }
        }
    )

    val uploader = ResumableUploader(context, api)

    val sessionFlow: Flow<SessionConfig> = configStore.sessionFlow

    val postsFlow: Flow<List<FeedPost>> = combine(
        database.postDao().observeAllPosts(),
        database.creatorDao().observeAllCreators(),
        configStore.sessionFlow
    ) { posts, creators, session ->
        val creatorMap = creators.associateBy { it.id }
        posts.map { post ->
            val creator = creatorMap[post.authorId]
            val parsedAttachments = decodeAttachments(post.attachmentsJson, session.baseUrl)
            val parsedRepost = decodeRepost(post.repostJson, session.baseUrl)
            FeedPost(
                id = post.id,
                title = post.title,
                content = post.content,
                postType = PostType.fromApi(post.postType),
                visibility = post.visibility,
                hashtags = parseHashtags(post.rawHashtags),
                rawHashtags = post.rawHashtags,
                imageUrl = resolveMediaUrl(session.baseUrl, post.imageUrl),
                attachments = parsedAttachments,
                ratings = post.ratings,
                likesCount = if (post.likesCount > 0) post.likesCount else post.ratings,
                commentsCount = post.commentsCount,
                bookmarksCount = post.bookmarksCount,
                repostsCount = post.repostsCount,
                isLiked = post.isLiked,
                isBookmarked = post.isBookmarked,
                publishedAt = post.publishedAt,
                shareUrl = post.shareUrl,
                authorId = post.authorId,
                authorUsername = post.authorUsername,
                authorName = creator?.name ?: post.authorName,
                authorHeadline = creator?.headline ?: post.authorHeadline,
                authorProfilePic = resolveMediaUrl(
                    session.baseUrl,
                    creator?.profilePic ?: post.authorProfilePic
                ),
                authorIsPrivate = creator?.isPrivate ?: post.authorIsPrivate,
                authorIsVerified = creator?.isVerified ?: post.authorIsVerified,
                authorOpenTo = creator?.openTo ?: post.authorOpenTo,
                authorFollowStatus = FollowStatus.fromWire(creator?.followStatus),
                repostOf = parsedRepost
            )
        }
    }

    val creatorsFlow: Flow<List<CreatorProfile>> = combine(
        database.creatorDao().observeAllCreators(),
        configStore.sessionFlow
    ) { creators, session ->
        creators.map { entity ->
            CreatorProfile(
                id = entity.id,
                username = entity.username,
                name = entity.name,
                headline = entity.headline,
                bio = entity.bio,
                location = entity.location,
                openTo = entity.openTo,
                profilePic = resolveMediaUrl(session.baseUrl, entity.profilePic),
                isPrivate = entity.isPrivate,
                isVerified = entity.isVerified,
                followersCount = entity.followersCount,
                followingCount = entity.followingCount,
                postsCount = entity.postsCount,
                followStatus = FollowStatus.fromWire(entity.followStatus),
                connectionStatus = entity.connectionStatus,
                isBlocked = entity.isBlocked,
                isFollowerOfMe = entity.isFollowerOfMe
            )
        }
    }

    suspend fun syncRuntimeCredentials(): SessionConfig {
        val session = configStore.sessionFlow.first()
        cachedBaseUrl.set(session.baseUrl.ifBlank { SessionConfig.DEFAULT_BASE_URL })
        cachedAccessToken.set(session.accessToken)
        cachedRefreshToken.set(session.refreshToken)
        return session
    }

    suspend fun saveBaseUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        if (cleaned.isBlank()) return
        cachedBaseUrl.set(cleaned)
        configStore.saveBaseUrl(cleaned)
    }

    suspend fun saveThemePreference(preference: ThemePreference) {
        configStore.saveThemePreference(preference)
    }

    suspend fun checkHealth(overrideUrl: String? = null): HealthCheckResult = withContext(Dispatchers.IO) {
        val previousUrl = cachedBaseUrl.get()
        if (!overrideUrl.isNullOrBlank()) {
            cachedBaseUrl.set(overrideUrl.trim().trimEnd('/'))
        } else {
            syncRuntimeCredentials()
        }
        val start = System.currentTimeMillis()
        try {
            val health = runCatching { api.getHealth() }.getOrElse { api.pingRoot() }
            val latency = System.currentTimeMillis() - start
            if (!overrideUrl.isNullOrBlank()) {
                configStore.saveBaseUrl(overrideUrl)
            }
            HealthCheckResult(
                reachable = true,
                latencyMs = latency,
                statusText = health.status ?: health.message ?: "ok",
                firebaseEnabled = health.firebaseEnabled ?: false,
                cloudinaryEnabled = health.cloudinaryEnabled ?: false
            )
        } catch (e: Exception) {
            if (!overrideUrl.isNullOrBlank() && previousUrl.isNotBlank()) {
                cachedBaseUrl.set(previousUrl)
            }
            HealthCheckResult(
                reachable = false,
                latencyMs = System.currentTimeMillis() - start,
                statusText = "unreachable",
                errorDetail = formatApiError(e)
            )
        }
    }

    // ==================== Auth & Firebase Bridge ====================

    suspend fun login(usernameOrEmail: String, password: String): Result<UserMeDto> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val authRes = api.login(LoginRequestDto(usernameOrEmail.trim(), password))
            cachedAccessToken.set(authRes.accessToken)
            cachedRefreshToken.set(authRes.refreshToken.orEmpty())
            configStore.saveTokens(authRes.accessToken, authRes.refreshToken)

            val me = authRes.user ?: api.getCurrentUser()
            configStore.saveUserProfile(me)
            runCatching { syncSocialGraphInternal(me.username) }
            me
        }
    }

    suspend fun signup(request: SignupRequestDto): Result<UserMeDto> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val normalized = request.copy(openTo = OpenToOptions.toWire(request.openTo))
            val authRes = api.signup(normalized)
            cachedAccessToken.set(authRes.accessToken)
            cachedRefreshToken.set(authRes.refreshToken.orEmpty())
            configStore.saveTokens(authRes.accessToken, authRes.refreshToken)

            val me = authRes.user ?: api.getCurrentUser()
            configStore.saveUserProfile(me)
            me
        }
    }

    suspend fun refreshMyProfile(): Result<UserMeDto> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val me = api.getCurrentUser()
            configStore.saveUserProfile(me)
            me
        }
    }

    suspend fun logout(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val deviceToken = session.fcmDeviceToken.takeIf { it.isNotBlank() }
            if (deviceToken != null) {
                runCatching { api.unregisterDevice(deviceToken) }
            }
            runCatching { api.logout(deviceToken) }
            chatManager.signOutFirebase()
            cachedAccessToken.set("")
            cachedRefreshToken.set("")
            configStore.clearSession(keepBaseUrl = true)
            database.postDao().clearAll()
            database.creatorDao().clearAll()
        }
    }

    suspend fun bridgeFirebaseSession(): FirebaseBridgeStatus = withContext(Dispatchers.IO) {
        if (!chatManager.isFirebaseAvailable()) {
            return@withContext FirebaseBridgeStatus.NotConfiguredOnDevice
        }
        syncRuntimeCredentials()
        try {
            val tokenRes = api.getFirebaseCustomToken()
            val signInResult = chatManager.signInWithCustomToken(tokenRes.firebaseToken)
            signInResult.fold(
                onSuccess = { uid ->
                    // Register FCM token with backend if available
                    val fcmToken = chatManager.fetchFcmToken()
                    if (!fcmToken.isNullOrBlank()) {
                        configStore.saveFcmDeviceToken(fcmToken)
                        runCatching { api.registerDevice(DeviceRegisterRequestDto(fcmToken, "android")) }
                    }
                    FirebaseBridgeStatus.Ready(uid)
                },
                onFailure = { err ->
                    FirebaseBridgeStatus.Error(err.message ?: "Firebase sign-in failed")
                }
            )
        } catch (e: HttpException) {
            if (e.code() == 503) {
                FirebaseBridgeStatus.ServerDisabled
            } else {
                FirebaseBridgeStatus.Error(formatApiError(e))
            }
        } catch (e: Exception) {
            FirebaseBridgeStatus.Error(formatApiError(e))
        }
    }

    // ==================== Feed, Posts & Comments ====================

    suspend fun refreshFeed(
        tab: FeedTab = FeedTab.FOR_YOU,
        hashtag: String? = null,
        postType: PostType? = null,
        authorOpenTo: String? = null,
        query: String? = null,
        cursor: Int? = null,
        offset: Int? = null,
        limit: Int = 15
    ): Result<FeedPageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val isFirstPage = cursor == null && (offset == null || offset == 0)
            if (session.currentUsername.isNotBlank() && isFirstPage) {
                runCatching { syncSocialGraphInternal(session.currentUsername) }
            }

            val envelope = api.getPosts(
                tab = tab.apiValue,
                hashtag = hashtag?.takeIf { it.isNotBlank() },
                postType = postType?.apiValue,
                authorOpenTo = OpenToOptions.toWire(authorOpenTo),
                query = query?.takeIf { it.isNotBlank() },
                cursor = cursor,
                offset = offset,
                limit = limit
            )

            val existingCreators = database.creatorDao().getAllCreatorsSnapshot().associateBy { it.id }
            if (isFirstPage) {
                database.postDao().clearAll()
            }

            val postEntities = mutableListOf<CachedPostEntity>()
            val discoveredCreators = mutableMapOf<Int, CachedCreatorEntity>()

            for (dto in envelope.data) {
                val author = dto.user
                val authorId = author?.id ?: dto.userId ?: continue
                val authorUsername = author?.username ?: "member_$authorId"
                val authorName = author?.name?.takeIf { it.isNotBlank() } ?: authorUsername

                postEntities += dto.toCachedEntity(authorId, authorUsername, authorName)

                val prev = existingCreators[authorId]
                discoveredCreators[authorId] = CachedCreatorEntity(
                    id = authorId,
                    username = authorUsername,
                    name = authorName,
                    headline = author?.headline ?: prev?.headline,
                    bio = prev?.bio,
                    location = prev?.location,
                    openTo = author?.openTo ?: prev?.openTo,
                    profilePic = author?.profilePic ?: prev?.profilePic,
                    isPrivate = author?.isPrivate ?: prev?.isPrivate ?: false,
                    isVerified = author?.isVerified ?: prev?.isVerified ?: false,
                    followersCount = prev?.followersCount ?: 0,
                    followingCount = prev?.followingCount ?: 0,
                    postsCount = prev?.postsCount ?: 0,
                    followStatus = prev?.followStatus ?: FollowStatus.NOT_FOLLOWING.wireValue,
                    connectionStatus = prev?.connectionStatus,
                    isBlocked = prev?.isBlocked ?: false,
                    isFollowerOfMe = prev?.isFollowerOfMe ?: false
                )
            }

            if (postEntities.isNotEmpty()) {
                database.postDao().upsertPosts(postEntities)
            }
            if (discoveredCreators.isNotEmpty()) {
                database.creatorDao().upsertCreators(discoveredCreators.values.toList())
            }
            FeedPageResult(
                fetchedCount = postEntities.size,
                nextCursor = envelope.nextCursor,
                nextOffset = envelope.nextOffset
            )
        }
    }

    suspend fun getPostDetail(postId: Int): Result<FeedPost> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val dto = api.getPostDetail(postId)
            dto.toDomain(session.baseUrl, database.creatorDao().getCreatorById(dto.user?.id ?: dto.userId ?: -1))
        }
    }

    suspend fun getMyPosts(): Result<List<FeedPost>> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val creators = database.creatorDao().getAllCreatorsSnapshot().associateBy { it.id }
            api.getMyPosts().data.map { it.toDomain(session.baseUrl, creators[it.user?.id ?: it.userId ?: -1]) }
        }
    }

    suspend fun getMyBookmarks(): Result<List<FeedPost>> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val creators = database.creatorDao().getAllCreatorsSnapshot().associateBy { it.id }
            api.getMyBookmarks().data.map { it.toDomain(session.baseUrl, creators[it.user?.id ?: it.userId ?: -1]) }
        }
    }

    suspend fun getUserPosts(username: String, cursor: Int? = null): Result<List<FeedPost>> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val creators = database.creatorDao().getAllCreatorsSnapshot().associateBy { it.id }
            api.getUserPosts(username, cursor).data.map { it.toDomain(session.baseUrl, creators[it.user?.id ?: it.userId ?: -1]) }
        }
    }

    suspend fun createPost(
        title: String,
        content: String,
        hashtags: String?,
        postType: PostType,
        visibility: String,
        repostOfId: Int? = null,
        mediaSelections: List<LocalMediaSelection> = emptyList(),
        onUploadProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<FeedPost> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val textPlain = "text/plain".toMediaTypeOrNull()

            // Direct-to-storage signed uploads (with 503-only legacy fallback inside ResumableUploader).
            // Always send attachments_json (no multipart files fallback on /posts/).
            var attachmentsJsonBody: okhttp3.RequestBody? = null

            if (mediaSelections.isNotEmpty()) {
                val uploadedAttachments = uploader.uploadAttachments(
                    selections = mediaSelections,
                    folder = "posts",
                    onProgress = onUploadProgress
                ).getOrThrow()
                if (uploadedAttachments.isNotEmpty()) {
                    attachmentsJsonBody = attachmentsListAdapter.toJson(uploadedAttachments).toRequestBody(textPlain)
                }
            }

            onUploadProgress(0.95f, "Publishing post…")
            val created = api.createPost(
                title = title.trim().toRequestBody(textPlain),
                content = content.trim().toRequestBody(textPlain),
                hashtags = hashtags?.trim()?.takeIf { it.isNotBlank() }?.toRequestBody(textPlain),
                published = "true".toRequestBody(textPlain),
                postType = postType.apiValue.toRequestBody(textPlain),
                visibility = visibility.toRequestBody(textPlain),
                repostOfId = repostOfId?.toString()?.toRequestBody(textPlain),
                attachmentsJson = attachmentsJsonBody,
                files = emptyList()
            )

            val creator = database.creatorDao().getCreatorById(created.user?.id ?: created.userId ?: session.currentUserId)
            val entity = created.toCachedEntity(
                authorId = created.user?.id ?: created.userId ?: session.currentUserId,
                authorUsername = created.user?.username ?: session.currentUsername,
                authorName = created.user?.name ?: session.currentName.ifBlank { session.currentUsername }
            )
            database.postDao().upsertPosts(listOf(entity))
            created.toDomain(session.baseUrl, creator)
        }
    }

    suspend fun deletePost(postId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val response = api.deletePost(postId)
            if (!response.isSuccessful) throw HttpException(response)
            database.postDao().deletePostById(postId)
        }
    }

    suspend fun toggleLike(post: FeedPost): Result<RateResponseDto> = withContext(Dispatchers.IO) {
        syncRuntimeCredentials()
        val prevLiked = post.isLiked
        val prevLikes = post.likesCount
        val optimisticLiked = !prevLiked
        val optimisticLikes = if (optimisticLiked) prevLikes + 1 else maxOf(0, prevLikes - 1)
        database.postDao().updateLikeState(post.id, optimisticLikes, optimisticLiked)
        try {
            val res = api.toggleRatePost(post.id)
            val finalLikes = res.likesCount ?: res.newRating ?: optimisticLikes
            val finalLiked = res.isLiked ?: optimisticLiked
            database.postDao().updateLikeState(post.id, finalLikes, finalLiked)
            Result.success(res)
        } catch (e: Exception) {
            database.postDao().updateLikeState(post.id, prevLikes, prevLiked)
            Result.failure(IOException(formatApiError(e), e))
        }
    }

    suspend fun toggleBookmark(post: FeedPost): Result<BookmarkResponseDto> = withContext(Dispatchers.IO) {
        syncRuntimeCredentials()
        val prevBookmarked = post.isBookmarked
        val prevCount = post.bookmarksCount
        val optimisticBookmarked = !prevBookmarked
        val optimisticCount = if (optimisticBookmarked) prevCount + 1 else maxOf(0, prevCount - 1)
        database.postDao().updateBookmarkState(post.id, optimisticCount, optimisticBookmarked)
        try {
            val res = api.toggleBookmarkPost(post.id)
            database.postDao().updateBookmarkState(
                post.id,
                res.bookmarksCount ?: optimisticCount,
                res.isBookmarked ?: optimisticBookmarked
            )
            Result.success(res)
        } catch (e: Exception) {
            database.postDao().updateBookmarkState(post.id, prevCount, prevBookmarked)
            Result.failure(IOException(formatApiError(e), e))
        }
    }

    suspend fun reportPost(postId: Int, reason: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            api.reportPost(postId, ReportRequestDto(reason.trim())).message ?: "Report submitted"
        }
    }

    suspend fun generateShareLink(post: FeedPost): Result<SharePostResponseDto> = withContext(Dispatchers.IO) {
        val session = syncRuntimeCredentials()
        val base = session.baseUrl.ifBlank { SessionConfig.DEFAULT_BASE_URL }.trimEnd('/')
        try {
            val res = api.generatePostShareLink(post.id)
            Result.success(res)
        } catch (_: Exception) {
            val fallbackUrl = post.shareUrl?.takeIf { it.isNotBlank() } ?: "$base/p/${post.id}"
            val fallbackText = buildString {
                if (post.title.isNotBlank()) append("${post.title}\n")
                append("by @${post.authorUsername} on BlogIn\n$fallbackUrl")
            }
            Result.success(
                SharePostResponseDto(
                    postId = post.id,
                    shareUrl = fallbackUrl,
                    deepLink = "blogin://post/${post.id}",
                    title = post.title,
                    authorUsername = post.authorUsername,
                    shareText = fallbackText
                )
            )
        }
    }

    suspend fun getComments(postId: Int): Result<List<PostComment>> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val list = api.getComments(postId).map { dto ->
                PostComment(
                    id = dto.id,
                    postId = dto.postId,
                    parentId = dto.parentId,
                    content = dto.content,
                    createdAt = dto.createdAt,
                    updatedAt = dto.updatedAt,
                    authorId = dto.author?.id ?: 0,
                    authorUsername = dto.author?.username ?: "member",
                    authorName = dto.author?.name?.takeIf { it.isNotBlank() } ?: dto.author?.username ?: "Member",
                    authorHeadline = dto.author?.headline,
                    authorProfilePic = resolveMediaUrl(session.baseUrl, dto.author?.profilePic),
                    authorIsVerified = dto.author?.isVerified ?: false
                )
            }
            database.postDao().updateCommentsCount(postId, list.size)
            list
        }
    }

    suspend fun addComment(postId: Int, content: String, parentId: Int? = null): Result<PostComment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val session = syncRuntimeCredentials()
                val dto = api.addComment(postId, CommentCreateRequestDto(content.trim(), parentId))
                PostComment(
                    id = dto.id,
                    postId = dto.postId,
                    parentId = dto.parentId ?: parentId,
                    content = dto.content,
                    createdAt = dto.createdAt,
                    updatedAt = dto.updatedAt,
                    authorId = dto.author?.id ?: session.currentUserId,
                    authorUsername = dto.author?.username ?: session.currentUsername,
                    authorName = dto.author?.name?.takeIf { it.isNotBlank() } ?: session.currentName.ifBlank { session.currentUsername },
                    authorHeadline = dto.author?.headline ?: session.currentHeadline.takeIf { it.isNotBlank() },
                    authorProfilePic = resolveMediaUrl(session.baseUrl, dto.author?.profilePic ?: session.currentProfilePic),
                    authorIsVerified = dto.author?.isVerified ?: session.currentIsVerified
                )
            }
        }

    suspend fun updateComment(postId: Int, commentId: Int, content: String): Result<PostComment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val session = syncRuntimeCredentials()
                val dto = api.updateComment(postId, commentId, CommentUpdateRequestDto(content.trim()))
                PostComment(
                    id = dto.id,
                    postId = dto.postId,
                    parentId = dto.parentId,
                    content = dto.content,
                    createdAt = dto.createdAt,
                    updatedAt = dto.updatedAt,
                    authorId = dto.author?.id ?: session.currentUserId,
                    authorUsername = dto.author?.username ?: session.currentUsername,
                    authorName = dto.author?.name ?: session.currentName,
                    authorHeadline = dto.author?.headline,
                    authorProfilePic = resolveMediaUrl(session.baseUrl, dto.author?.profilePic),
                    authorIsVerified = dto.author?.isVerified ?: false
                )
            }
        }

    suspend fun deleteComment(postId: Int, commentId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val response = api.deleteComment(postId, commentId)
            if (!response.isSuccessful) throw HttpException(response)
        }
    }

    // ==================== Profile, Projects & Network ====================

    suspend fun updateMyProfile(body: ProfileUpdateRequestDto): Result<UserMeDto> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val normalizedOpenTo = when {
                body.openTo == null -> null
                body.openTo.isBlank() || body.openTo.equals("none", ignoreCase = true) -> "none"
                else -> OpenToOptions.toWire(body.openTo) ?: "none"
            }
            val res = api.updateMyProfile(body.copy(openTo = normalizedOpenTo))
            val updated = res.user ?: api.getCurrentUser()
            configStore.saveUserProfile(updated)
            updated
        }
    }

    suspend fun updateMyHashtags(hashtags: List<String>): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            api.updateMyHashtags(HashtagsUpdateRequestDto(hashtags))
            refreshMyProfile()
            Unit
        }
    }

    suspend fun uploadAvatar(uri: Uri): Result<UserMeDto> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val selection = uploader.inspectUri(uri)
            val res = try {
                val uploaded = uploader.uploadSingleDirectSigned(selection = selection, folder = "avatars")
                api.updateAvatarUrl(AvatarUrlRequestDto(url = uploaded.url))
            } catch (httpErr: HttpException) {
                if (httpErr.code() == 503) {
                    val parts = uploader.buildMultipartParts(listOf(selection), fieldName = "file")
                    val part = parts.firstOrNull() ?: throw IOException("Could not read selected avatar image")
                    api.uploadAvatarMultipart(part)
                } else {
                    throw httpErr
                }
            }
            val updated = res.user ?: api.getCurrentUser()
            configStore.saveUserProfile(updated)
            updated
        }
    }

    suspend fun createProject(title: String, summary: String, techTags: List<String>, linkUrl: String?): Result<UserProject> =
        withContext(Dispatchers.IO) {
            runCatching {
                syncRuntimeCredentials()
                val dto = api.createProject(
                    UserProjectCreateDto(
                        title = title.trim(),
                        summary = summary.trim(),
                        techTags = techTags.filter { it.isNotBlank() },
                        linkUrl = linkUrl?.trim()?.takeIf { it.isNotBlank() }
                    )
                )
                UserProject(
                    id = dto.id,
                    title = dto.title,
                    summary = dto.summary,
                    techTags = dto.techTags,
                    linkUrl = dto.linkUrl,
                    createdAt = dto.createdAt
                )
            }
        }

    suspend fun deleteProject(projectId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val response = api.deleteProject(projectId)
            if (!response.isSuccessful) throw HttpException(response)
        }
    }

    suspend fun fetchFullUserProfile(username: String): Result<CreatorProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val dto = api.getUserProfile(username)
            val existing = database.creatorDao().getCreatorById(dto.id)
            val profile = dto.toDomain(
                baseUrl = session.baseUrl,
                fallbackFollowStatus = FollowStatus.fromWire(existing?.followStatus)
            )
            database.creatorDao().upsertCreators(listOf(profile.toCachedEntity(existing?.isFollowerOfMe ?: false)))
            profile
        }
    }

    suspend fun syncSocialGraph(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val username = session.currentUsername.ifBlank {
                val me = api.getCurrentUser()
                configStore.saveUserProfile(me)
                me.username
            }
            syncSocialGraphInternal(username)
        }
    }

    private suspend fun syncSocialGraphInternal(username: String) {
        val existing = database.creatorDao().getAllCreatorsSnapshot().associateBy { it.id }.toMutableMap()
        val followingList = runCatching { api.getFollowing(username).following }.getOrDefault(emptyList())
        val followersList = runCatching { api.getFollowers(username).followers }.getOrDefault(emptyList())

        val followingIds = followingList.map { it.id }.toSet()
        val followerIds = followersList.map { it.id }.toSet()

        existing.replaceAll { id, entity ->
            val updatedStatus = when {
                id in followingIds -> FollowStatus.FOLLOWING.wireValue
                entity.followStatus == FollowStatus.REQUESTED.wireValue -> FollowStatus.REQUESTED.wireValue
                else -> FollowStatus.NOT_FOLLOWING.wireValue
            }
            entity.copy(followStatus = updatedStatus, isFollowerOfMe = id in followerIds)
        }

        fun mergeUser(u: UserProfileDto, isFollowed: Boolean, isFollower: Boolean) {
            val prev = existing[u.id]
            existing[u.id] = CachedCreatorEntity(
                id = u.id,
                username = u.username,
                name = u.name?.takeIf { it.isNotBlank() } ?: u.username,
                headline = u.headline ?: prev?.headline,
                bio = u.bio ?: prev?.bio,
                location = u.location ?: prev?.location,
                openTo = u.openTo ?: prev?.openTo,
                profilePic = u.profilePic ?: prev?.profilePic,
                isPrivate = u.isPrivate ?: prev?.isPrivate ?: false,
                isVerified = u.isVerified ?: prev?.isVerified ?: false,
                followersCount = u.followersCount ?: prev?.followersCount ?: 0,
                followingCount = u.followingCount ?: prev?.followingCount ?: 0,
                postsCount = u.postsCount ?: prev?.postsCount ?: 0,
                followStatus = if (isFollowed) FollowStatus.FOLLOWING.wireValue else (prev?.followStatus ?: FollowStatus.NOT_FOLLOWING.wireValue),
                connectionStatus = u.connectionStatus ?: prev?.connectionStatus,
                isBlocked = u.isBlocked ?: prev?.isBlocked ?: false,
                isFollowerOfMe = isFollower || (prev?.isFollowerOfMe ?: false)
            )
        }

        followingList.forEach { mergeUser(it, isFollowed = true, isFollower = it.id in followerIds) }
        followersList.forEach { mergeUser(it, isFollowed = it.id in followingIds, isFollower = true) }

        if (existing.isNotEmpty()) {
            database.creatorDao().upsertCreators(existing.values.toList())
        }
    }

    suspend fun toggleFollow(
        creator: CreatorProfile,
        kind: String = "follow",
        note: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        syncRuntimeCredentials()
        val previousStatus = creator.followStatus
        val shouldUnfollow = previousStatus == FollowStatus.FOLLOWING || previousStatus == FollowStatus.REQUESTED
        val optimisticStatus = when {
            shouldUnfollow -> FollowStatus.NOT_FOLLOWING
            creator.isPrivate || kind == "connect" -> FollowStatus.REQUESTED
            else -> FollowStatus.FOLLOWING
        }

        val existing = database.creatorDao().getCreatorById(creator.id)
        if (existing != null) {
            database.creatorDao().updateFollowStatus(creator.id, optimisticStatus.wireValue)
        } else {
            database.creatorDao().upsertCreators(
                listOf(creator.copy(followStatus = optimisticStatus).toCachedEntity(creator.isFollowerOfMe))
            )
        }

        try {
            if (shouldUnfollow) {
                val res = api.unfollowUser(creator.id)
                database.creatorDao().updateFollowStatus(creator.id, FollowStatus.NOT_FOLLOWING.wireValue)
                Result.success(res.message?.takeIf { it.isNotBlank() } ?: "Unfollowed @${creator.username}")
            } else {
                val res = api.followUser(
                    userId = creator.id,
                    body = FollowRequestBodyDto(kind = kind, note = note?.trim()?.takeIf { it.isNotBlank() })
                )
                val resolved = when {
                    res.status.equals("pending", ignoreCase = true) -> FollowStatus.REQUESTED
                    res.status.equals("accepted", ignoreCase = true) -> FollowStatus.FOLLOWING
                    res.message?.contains("request", ignoreCase = true) == true -> FollowStatus.REQUESTED
                    else -> FollowStatus.FOLLOWING
                }
                database.creatorDao().updateFollowStatus(creator.id, resolved.wireValue)
                Result.success(
                    res.message?.takeIf { it.isNotBlank() } ?: when (resolved) {
                        FollowStatus.FOLLOWING -> "Following @${creator.username}"
                        FollowStatus.REQUESTED -> "Request sent to @${creator.username}"
                        FollowStatus.NOT_FOLLOWING -> "Updated"
                    }
                )
            }
        } catch (e: Exception) {
            database.creatorDao().updateFollowStatus(creator.id, previousStatus.wireValue)
            Result.failure(IOException(formatApiError(e), e))
        }
    }

    suspend fun toggleBlock(creator: CreatorProfile): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val targetBlock = !creator.isBlocked
            val res = if (targetBlock) api.blockUser(creator.id) else api.unblockUser(creator.id)
            database.creatorDao().updateBlockState(creator.id, targetBlock)
            if (targetBlock) {
                database.creatorDao().updateFollowStatus(creator.id, FollowStatus.NOT_FOLLOWING.wireValue)
            }
            res.message ?: if (targetBlock) "Blocked @${creator.username}" else "Unblocked @${creator.username}"
        }
    }

    suspend fun getIncomingFollowRequests(): Result<List<IncomingFollowRequest>> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val res = api.getIncomingFollowRequests()
            val rawItems = (res.requests.orEmpty() + res.data.orEmpty()).distinctBy { it.followerId ?: it.follower?.id ?: it.user?.id ?: it.id }
            rawItems.mapNotNull { item ->
                val user = item.follower ?: item.user
                val fid = item.followerId ?: user?.id ?: item.id ?: return@mapNotNull null
                IncomingFollowRequest(
                    followerId = fid,
                    username = user?.username ?: "member_$fid",
                    name = user?.name?.takeIf { it.isNotBlank() } ?: user?.username ?: "Member",
                    headline = user?.headline,
                    profilePic = resolveMediaUrl(session.baseUrl, user?.profilePic),
                    isVerified = user?.isVerified ?: false,
                    kind = item.kind ?: "follow",
                    note = item.note,
                    createdAt = item.createdAt
                )
            }
        }
    }

    suspend fun acceptFollowRequest(followerId: Int): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val res = api.acceptFollowRequest(followerId)
            runCatching { syncSocialGraph() }
            res.message ?: "Request accepted"
        }
    }

    suspend fun declineFollowRequest(followerId: Int): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val res = api.declineFollowRequest(followerId)
            res.message ?: "Request declined"
        }
    }

    suspend fun searchUsers(query: String): Result<List<CreatorProfile>> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@runCatching emptyList()
            val existing = database.creatorDao().getAllCreatorsSnapshot().associateBy { it.id }
            val profiles = api.searchUsers(trimmed).users.map { dto ->
                dto.toDomain(session.baseUrl, FollowStatus.fromWire(existing[dto.id]?.followStatus))
            }
            if (profiles.isNotEmpty()) {
                database.creatorDao().upsertCreators(
                    profiles.map { it.toCachedEntity(existing[it.id]?.isFollowerOfMe ?: false) }
                )
            }
            profiles
        }
    }

    // ==================== Explore & Notifications ====================

    suspend fun getExploreTrending(): Result<ExploreTrendingPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val creators = database.creatorDao().getAllCreatorsSnapshot().associateBy { it.id }
            val res = api.getExploreTrending()
            val rawTags = (res.hashtags.orEmpty() + res.trendingHashtags.orEmpty())
            val tags = rawTags.mapNotNull { dto ->
                val raw = (dto.tag ?: dto.hashtag ?: dto.name)?.trim()?.removePrefix("#")
                if (raw.isNullOrBlank()) null else TrendingTag(raw, dto.count ?: dto.postsCount ?: 0)
            }.distinctBy { it.tag.lowercase() }
            val trendingPosts = res.posts.orEmpty().map {
                it.toDomain(session.baseUrl, creators[it.user?.id ?: it.userId ?: -1])
            }
            ExploreTrendingPayload(hashtags = tags, posts = trendingPosts)
        }
    }

    suspend fun getExplorePeople(
        openTo: String? = null,
        skill: String? = null,
        hashtag: String? = null,
        query: String? = null
    ): Result<List<CreatorProfile>> = withContext(Dispatchers.IO) {
        runCatching {
            val session = syncRuntimeCredentials()
            val existing = database.creatorDao().getAllCreatorsSnapshot().associateBy { it.id }
            val res = api.getExplorePeople(
                openTo = OpenToOptions.toWire(openTo),
                skill = skill?.takeIf { it.isNotBlank() },
                hashtag = hashtag?.takeIf { it.isNotBlank() },
                query = query?.takeIf { it.isNotBlank() }
            )
            val raw = (res.people.orEmpty() + res.users.orEmpty() + res.data.orEmpty()).distinctBy { it.id }
            val profiles = raw.map { dto ->
                dto.toDomain(session.baseUrl, FollowStatus.fromWire(existing[dto.id]?.followStatus))
            }
            if (profiles.isNotEmpty()) {
                database.creatorDao().upsertCreators(
                    profiles.map { it.toCachedEntity(existing[it.id]?.isFollowerOfMe ?: false) }
                )
            }
            profiles
        }
    }

    suspend fun getNotifications(): Result<NotificationsPayload> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val res = api.getNotifications()
            NotificationsPayload(
                unreadCount = res.unreadCount,
                items = res.notifications.map { dto ->
                    AppNotification(
                        id = dto.id,
                        recipientId = dto.recipientId,
                        actorId = dto.actorId,
                        type = dto.type,
                        message = dto.message,
                        isRead = dto.isRead,
                        createdAt = dto.createdAt
                    )
                }
            )
        }
    }

    suspend fun markNotificationRead(notifId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            api.markNotificationRead(notifId)
            Unit
        }
    }

    suspend fun markAllNotificationsRead(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            api.markAllNotificationsRead()
            Unit
        }
    }

    // ==================== Chat Helpers ====================

    suspend fun getChatContacts(query: String? = null): Result<List<UserSummaryDto>> = withContext(Dispatchers.IO) {
        runCatching {
            syncRuntimeCredentials()
            val res = api.getChatContacts(query?.takeIf { it.isNotBlank() })
            (res.contacts.orEmpty() + res.users.orEmpty()).distinctBy { it.id }
        }
    }

    fun observeConversations(uid: String): Flow<List<ChatConversation>> = chatManager.observeConversations(uid)

    fun observeConversationMessages(convId: String, uid: String): Flow<List<ChatMessage>> =
        chatManager.observeConversationMessages(convId, uid)

    fun observeRoomMessages(roomSlug: String, uid: String): Flow<List<ChatMessage>> =
        chatManager.observeRoomMessages(roomSlug, uid)

    suspend fun sendDirectMessageWithAttachments(
        convId: String,
        senderUid: String,
        senderName: String,
        recipientId: Int?,
        recipientUid: String,
        recipientName: String,
        text: String,
        mediaSelections: List<LocalMediaSelection> = emptyList(),
        sharedPostId: Int? = null,
        onUploadProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<String> = withContext(Dispatchers.IO) {
        val session = syncRuntimeCredentials()
        val uploaded = if (mediaSelections.isNotEmpty()) {
            uploader.uploadAttachments(mediaSelections, folder = "chat", onProgress = onUploadProgress)
                .getOrElse { return@withContext Result.failure(it) }
                .map { dto ->
                    AttachmentItem(
                        url = resolveMediaUrl(session.baseUrl, dto.url) ?: dto.url,
                        type = dto.type,
                        name = dto.name,
                        mimeType = dto.mimeType,
                        size = dto.size
                    )
                }
        } else emptyList()

        val result = chatManager.sendDirectMessage(
            convId = convId,
            senderUid = senderUid,
            senderName = senderName,
            recipientUid = recipientUid,
            recipientName = recipientName,
            text = text,
            attachments = uploaded,
            sharedPostId = sharedPostId
        )

        if (result.isSuccess && recipientId != null) {
            runCatching {
                api.notifyChatMessage(
                    ChatNotifyRequestDto(
                        recipientId = recipientId,
                        conversationId = convId,
                        text = text.ifBlank { "Sent ${uploaded.size} attachment(s)" }.take(240),
                        senderName = senderName
                    )
                )
            }
        }
        result
    }

    suspend fun sendRoomMessageWithAttachments(
        roomSlug: String,
        senderUid: String,
        senderName: String,
        text: String,
        mediaSelections: List<LocalMediaSelection> = emptyList(),
        sharedPostId: Int? = null,
        onUploadProgress: (Float, String) -> Unit = { _, _ -> }
    ): Result<String> = withContext(Dispatchers.IO) {
        val session = syncRuntimeCredentials()
        val uploaded = if (mediaSelections.isNotEmpty()) {
            uploader.uploadAttachments(mediaSelections, folder = "chat", onProgress = onUploadProgress)
                .getOrElse { return@withContext Result.failure(it) }
                .map { dto ->
                    AttachmentItem(
                        url = resolveMediaUrl(session.baseUrl, dto.url) ?: dto.url,
                        type = dto.type,
                        name = dto.name,
                        mimeType = dto.mimeType,
                        size = dto.size
                    )
                }
        } else emptyList()

        chatManager.sendRoomMessage(
            roomSlug = roomSlug,
            senderUid = senderUid,
            senderName = senderName,
            text = text,
            attachments = uploaded,
            sharedPostId = sharedPostId
        )
    }

    suspend fun deleteChatMessageForEveryone(
        convId: String?,
        roomSlug: String?,
        messageId: String,
        recipientId: Int?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val res = chatManager.deleteMessageForEveryone(convId, roomSlug, messageId)
        if (res.isSuccess && !convId.isNullOrBlank()) {
            runCatching {
                api.notifyChatMessageDeleted(
                    ChatMessageDeletedRequestDto(
                        conversationId = convId,
                        messageId = messageId,
                        recipientId = recipientId
                    )
                )
            }
        }
        res
    }

    suspend fun deleteChatMessageAttachment(
        convId: String?,
        roomSlug: String?,
        message: ChatMessage,
        attachmentUrl: String,
        recipientId: Int?
    ): Result<Int> = withContext(Dispatchers.IO) {
        syncRuntimeCredentials()
        val res = chatManager.deleteMessageAttachment(
            convId = convId,
            roomSlug = roomSlug,
            message = message,
            attachmentUrl = attachmentUrl
        )
        res.onSuccess { remainingCount ->
            runCatching {
                api.notifyChatAttachmentDeleted(
                    ChatAttachmentDeletedRequestDto(
                        conversationId = convId,
                        roomSlug = roomSlug,
                        messageId = message.id,
                        attachmentUrl = attachmentUrl,
                        remainingCount = remainingCount,
                        recipientId = recipientId
                    )
                )
            }
        }
        res
    }

    suspend fun toggleChatMessageReaction(
        convId: String?,
        roomSlug: String?,
        message: ChatMessage,
        currentUid: String,
        chosenEmoji: String,
        recipientId: Int?
    ): Result<String?> = withContext(Dispatchers.IO) {
        syncRuntimeCredentials()
        val existingMyEmoji = message.reactions[currentUid]
        val res = chatManager.toggleMessageReaction(
            convId = convId,
            roomSlug = roomSlug,
            messageId = message.id,
            currentUid = currentUid,
            chosenEmoji = chosenEmoji,
            existingMyEmoji = existingMyEmoji
        )
        res.onSuccess { appliedEmoji ->
            if (appliedEmoji != null && !convId.isNullOrBlank() && recipientId != null) {
                val preview = message.text.trim().takeIf { it.isNotBlank() }?.take(80)
                    ?: if (message.attachments.isNotEmpty()) "an attachment" else "a message"
                runCatching {
                    api.notifyChatReaction(
                        ChatReactionRequestDto(
                            recipientId = recipientId,
                            conversationId = convId,
                            roomSlug = roomSlug,
                            messageId = message.id,
                            emoji = appliedEmoji,
                            messagePreview = preview
                        )
                    )
                }
            }
        }
        res
    }

    // ==================== Private Mapping Helpers ====================

    private fun PostDto.toCachedEntity(
        authorId: Int,
        authorUsername: String,
        authorName: String
    ): CachedPostEntity {
        val likes = likesCount ?: ratings ?: 0
        return CachedPostEntity(
            id = id,
            title = title.orEmpty(),
            content = extractReadableContent(content),
            postType = postType ?: "insight",
            visibility = visibility ?: "public",
            rawHashtags = hashtags,
            imageUrl = imageUrl,
            attachmentsJson = attachments?.takeIf { it.isNotEmpty() }?.let { attachmentsListAdapter.toJson(it) },
            ratings = ratings ?: likes,
            likesCount = likes,
            commentsCount = commentsCount ?: 0,
            bookmarksCount = bookmarksCount ?: 0,
            repostsCount = repostsCount ?: 0,
            isLiked = isLiked ?: false,
            isBookmarked = isBookmarked ?: false,
            publishedAt = publishedAt,
            shareUrl = shareUrl,
            authorId = authorId,
            authorUsername = authorUsername,
            authorName = authorName,
            authorHeadline = user?.headline,
            authorProfilePic = user?.profilePic,
            authorIsPrivate = user?.isPrivate ?: false,
            authorIsVerified = user?.isVerified ?: false,
            authorOpenTo = user?.openTo,
            repostJson = repostOf?.let { repostAdapter.toJson(it) }
        )
    }

    private fun PostDto.toDomain(baseUrl: String, cachedCreator: CachedCreatorEntity?): FeedPost {
        val aId = user?.id ?: userId ?: 0
        val aUsername = user?.username ?: cachedCreator?.username ?: "member_$aId"
        val aName = user?.name?.takeIf { it.isNotBlank() } ?: cachedCreator?.name ?: aUsername
        val likes = likesCount ?: ratings ?: 0
        val resolvedAttachments = attachments.orEmpty().map {
            AttachmentItem(
                url = resolveMediaUrl(baseUrl, it.url) ?: it.url,
                type = it.type,
                name = it.name,
                mimeType = it.mimeType,
                size = it.size
            )
        }
        return FeedPost(
            id = id,
            title = title.orEmpty(),
            content = extractReadableContent(content),
            postType = PostType.fromApi(postType),
            visibility = visibility ?: "public",
            hashtags = parseHashtags(hashtags),
            rawHashtags = hashtags,
            imageUrl = resolveMediaUrl(baseUrl, imageUrl),
            attachments = resolvedAttachments,
            ratings = ratings ?: likes,
            likesCount = likes,
            commentsCount = commentsCount ?: 0,
            bookmarksCount = bookmarksCount ?: 0,
            repostsCount = repostsCount ?: 0,
            isLiked = isLiked ?: false,
            isBookmarked = isBookmarked ?: false,
            publishedAt = publishedAt,
            shareUrl = shareUrl,
            authorId = aId,
            authorUsername = aUsername,
            authorName = aName,
            authorHeadline = user?.headline ?: cachedCreator?.headline,
            authorProfilePic = resolveMediaUrl(baseUrl, user?.profilePic ?: cachedCreator?.profilePic),
            authorIsPrivate = user?.isPrivate ?: cachedCreator?.isPrivate ?: false,
            authorIsVerified = user?.isVerified ?: cachedCreator?.isVerified ?: false,
            authorOpenTo = user?.openTo ?: cachedCreator?.openTo,
            authorFollowStatus = FollowStatus.fromWire(cachedCreator?.followStatus),
            repostOf = repostOf?.toSummary(baseUrl)
        )
    }

    private fun PostRepostDto.toSummary(baseUrl: String): RepostSummary = RepostSummary(
        id = id,
        title = title.orEmpty(),
        content = extractReadableContent(content),
        postType = PostType.fromApi(postType),
        imageUrl = resolveMediaUrl(baseUrl, imageUrl ?: attachments?.firstOrNull { it.type == "image" }?.url),
        publishedAt = publishedAt,
        shareUrl = shareUrl,
        authorUsername = user?.username ?: "member",
        authorName = user?.name?.takeIf { it.isNotBlank() } ?: user?.username ?: "Member",
        authorHeadline = user?.headline,
        authorProfilePic = resolveMediaUrl(baseUrl, user?.profilePic)
    )

    private fun CreatorProfile.toCachedEntity(isFollower: Boolean) = CachedCreatorEntity(
        id = id,
        username = username,
        name = name,
        headline = headline,
        bio = bio,
        location = location,
        openTo = openTo,
        profilePic = profilePic,
        isPrivate = isPrivate,
        isVerified = isVerified,
        followersCount = followersCount,
        followingCount = followingCount,
        postsCount = postsCount,
        followStatus = followStatus.wireValue,
        connectionStatus = connectionStatus,
        isBlocked = isBlocked,
        isFollowerOfMe = isFollower
    )

    private fun decodeAttachments(json: String?, baseUrl: String): List<AttachmentItem> {
        if (json.isNullOrBlank()) return emptyList()
        val dtos = runCatching { attachmentsListAdapter.fromJson(json) }.getOrNull().orEmpty()
        return dtos.map {
            AttachmentItem(
                url = resolveMediaUrl(baseUrl, it.url) ?: it.url,
                type = it.type,
                name = it.name,
                mimeType = it.mimeType,
                size = it.size
            )
        }
    }

    private fun decodeRepost(json: String?, baseUrl: String): RepostSummary? {
        if (json.isNullOrBlank()) return null
        return runCatching { repostAdapter.fromJson(json)?.toSummary(baseUrl) }.getOrNull()
    }

    companion object {
        fun formatApiError(error: Throwable): String = when (error) {
            is HttpException -> {
                val code = error.code()
                val rawBody = runCatching { error.response()?.errorBody()?.string() }.getOrNull().orEmpty()
                val parsedDetail = parseFastApiDetail(rawBody)
                when {
                    !parsedDetail.isNullOrBlank() -> "HTTP $code: $parsedDetail"
                    code == 401 -> "HTTP 401: Session expired. Please sign in again."
                    code == 404 -> "HTTP 404: Resource not found on your BlogIn API."
                    code == 503 -> "HTTP 503: Optional service (e.g. Firebase) is not enabled on the server."
                    else -> "HTTP $code: ${error.message()}"
                }
            }
            is IOException -> error.message ?: "Network unreachable. Check your server URL."
            else -> error.message ?: "Unexpected error"
        }

        private fun parseFastApiDetail(rawBody: String): String? {
            if (rawBody.isBlank()) return null
            return runCatching {
                val root = org.json.JSONObject(rawBody)
                when (val detail = root.opt("detail")) {
                    is String -> detail.takeIf { it.isNotBlank() }
                    is org.json.JSONArray -> {
                        val messages = mutableListOf<String>()
                        for (i in 0 until detail.length()) {
                            val item = detail.optJSONObject(i) ?: continue
                            val msg = item.optString("msg").takeIf { it.isNotBlank() }
                            val locArr = item.optJSONArray("loc")
                            val field = if (locArr != null && locArr.length() > 0) {
                                locArr.optString(locArr.length() - 1)
                            } else ""
                            if (msg != null) {
                                messages += if (field.isNotBlank() && field != "body") "$field: $msg" else msg
                            }
                        }
                        messages.take(3).joinToString(" · ").takeIf { it.isNotBlank() }
                    }
                    else -> null
                }
            }.getOrNull() ?: Regex("\"detail\"\\s*:\\s*\"([^\"]+)\"").find(rawBody)?.groupValues?.getOrNull(1)
        }
    }
}

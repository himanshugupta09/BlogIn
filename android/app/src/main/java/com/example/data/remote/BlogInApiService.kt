package com.example.data.remote

import com.example.data.model.AuthResponseDto
import com.example.data.model.AvatarUploadResponseDto
import com.example.data.model.AvatarUrlRequestDto
import com.example.data.model.BookmarkResponseDto
import com.example.data.model.ChatAttachmentDeletedRequestDto
import com.example.data.model.ChatContactsResponseDto
import com.example.data.model.ChatMessageDeletedRequestDto
import com.example.data.model.ChatNotifyRequestDto
import com.example.data.model.ChatReactionRequestDto
import com.example.data.model.CommentCreateRequestDto
import com.example.data.model.CommentDto
import com.example.data.model.CommentUpdateRequestDto
import com.example.data.model.DeviceRegisterRequestDto
import com.example.data.model.ExplorePeopleResponseDto
import com.example.data.model.ExploreTrendingResponseDto
import com.example.data.model.FirebaseTokenResponseDto
import com.example.data.model.FollowActionResponseDto
import com.example.data.model.FollowRequestBodyDto
import com.example.data.model.FollowRequestsResponseDto
import com.example.data.model.FollowersResponseDto
import com.example.data.model.FollowingResponseDto
import com.example.data.model.HashtagsUpdateRequestDto
import com.example.data.model.HealthResponseDto
import com.example.data.model.LoginRequestDto
import com.example.data.model.MediaConfirmRequestDto
import com.example.data.model.MediaConfirmResponseDto
import com.example.data.model.MediaDeleteRequestDto
import com.example.data.model.MediaSignRequestDto
import com.example.data.model.MediaSignResponseDto
import com.example.data.model.MessageResponseDto
import com.example.data.model.NotificationsResponseDto
import com.example.data.model.PostDto
import com.example.data.model.PostUpdateRequestDto
import com.example.data.model.PostsEnvelopeDto
import com.example.data.model.ProfileUpdateRequestDto
import com.example.data.model.ProfileUpdateResponseDto
import com.example.data.model.RateResponseDto
import com.example.data.model.RefreshTokenRequestDto
import com.example.data.model.ReportRequestDto
import com.example.data.model.SearchUsersResponseDto
import com.example.data.model.SharePostResponseDto
import com.example.data.model.SignupRequestDto
import com.example.data.model.UploadBatchResponseDto
import com.example.data.model.UploadCompleteResponseDto
import com.example.data.model.UploadInitRequestDto
import com.example.data.model.UploadInitResponseDto
import com.example.data.model.UploadStatusResponseDto
import com.example.data.model.UserMeDto
import com.example.data.model.UserProfileDto
import com.example.data.model.UserProjectCreateDto
import com.example.data.model.UserProjectDto
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

interface BlogInApiService {

    // ==================== Health & Auth ====================

    @GET("/health")
    suspend fun getHealth(): HealthResponseDto

    @GET("/")
    suspend fun pingRoot(): HealthResponseDto

    @POST("/auth/login")
    suspend fun login(@Body body: LoginRequestDto): AuthResponseDto

    @POST("/auth/signup")
    suspend fun signup(@Body body: SignupRequestDto): AuthResponseDto

    @POST("/auth/refresh")
    suspend fun refreshToken(@Body body: RefreshTokenRequestDto): AuthResponseDto

    @POST("/auth/logout")
    suspend fun logout(@Query("device_token") deviceToken: String? = null): MessageResponseDto

    @POST("/auth/firebase-token")
    suspend fun getFirebaseCustomToken(): FirebaseTokenResponseDto

    // ==================== Profile & Network ====================

    @GET("/users/me")
    suspend fun getCurrentUser(): UserMeDto

    @PUT("/users/me/profile")
    suspend fun updateMyProfile(@Body body: ProfileUpdateRequestDto): ProfileUpdateResponseDto

    @PUT("/users/me/hashtags")
    suspend fun updateMyHashtags(@Body body: HashtagsUpdateRequestDto): MessageResponseDto

    @POST("/users/me/avatar")
    suspend fun updateAvatarUrl(@Body body: AvatarUrlRequestDto): AvatarUploadResponseDto

    @Multipart
    @POST("/users/me/avatar")
    suspend fun uploadAvatarMultipart(@Part file: MultipartBody.Part): AvatarUploadResponseDto

    @POST("/users/me/projects")
    suspend fun createProject(@Body body: UserProjectCreateDto): UserProjectDto

    @DELETE("/users/me/projects/{project_id}")
    suspend fun deleteProject(@Path("project_id") projectId: Int): retrofit2.Response<Unit>

    @GET("/users/{username}/profile")
    suspend fun getUserProfile(@Path("username") username: String): UserProfileDto

    @GET("/users/{username}/posts")
    suspend fun getUserPosts(
        @Path("username") username: String,
        @Query("cursor") cursor: Int? = null,
        @Query("limit") limit: Int = 15
    ): PostsEnvelopeDto

    @GET("/users/search")
    suspend fun searchUsers(@Query("query") query: String): SearchUsersResponseDto

    @POST("/users/{user_id}/follow")
    suspend fun followUser(
        @Path("user_id") userId: Int,
        @Body body: FollowRequestBodyDto = FollowRequestBodyDto()
    ): FollowActionResponseDto

    @DELETE("/users/{user_id}/follow")
    suspend fun unfollowUser(@Path("user_id") userId: Int): MessageResponseDto

    @GET("/users/me/follow-requests")
    suspend fun getIncomingFollowRequests(): FollowRequestsResponseDto

    @POST("/users/requests/{follower_id}/accept")
    suspend fun acceptFollowRequest(@Path("follower_id") followerId: Int): MessageResponseDto

    @POST("/users/requests/{follower_id}/decline")
    suspend fun declineFollowRequest(@Path("follower_id") followerId: Int): MessageResponseDto

    @GET("/users/{username}/followers")
    suspend fun getFollowers(@Path("username") username: String): FollowersResponseDto

    @GET("/users/{username}/following")
    suspend fun getFollowing(@Path("username") username: String): FollowingResponseDto

    @POST("/users/{user_id}/block")
    suspend fun blockUser(@Path("user_id") userId: Int): MessageResponseDto

    @DELETE("/users/{user_id}/block")
    suspend fun unblockUser(@Path("user_id") userId: Int): MessageResponseDto

    @POST("/users/me/devices")
    suspend fun registerDevice(@Body body: DeviceRegisterRequestDto): MessageResponseDto

    @DELETE("/users/me/devices")
    suspend fun unregisterDevice(@Query("token") token: String): MessageResponseDto

    // ==================== Posts & Engagement ====================

    @GET("/posts/")
    suspend fun getPosts(
        @Query("tab") tab: String? = "for_you",
        @Query("hashtag") hashtag: String? = null,
        @Query("post_type") postType: String? = null,
        @Query("author_open_to") authorOpenTo: String? = null,
        @Query("q") query: String? = null,
        @Query("cursor") cursor: Int? = null,
        @Query("offset") offset: Int? = null,
        @Query("limit") limit: Int = 15
    ): PostsEnvelopeDto

    @GET("/posts/me/")
    suspend fun getMyPosts(): PostsEnvelopeDto

    @GET("/posts/me/bookmarks")
    suspend fun getMyBookmarks(): PostsEnvelopeDto

    @GET("/posts/{post_id}")
    suspend fun getPostDetail(@Path("post_id") postId: Int): PostDto

    @Multipart
    @POST("/posts/")
    suspend fun createPost(
        @Part("title") title: RequestBody,
        @Part("content") content: RequestBody,
        @Part("hashtags") hashtags: RequestBody?,
        @Part("published") published: RequestBody,
        @Part("post_type") postType: RequestBody,
        @Part("visibility") visibility: RequestBody,
        @Part("repost_of_id") repostOfId: RequestBody? = null,
        @Part("attachments_json") attachmentsJson: RequestBody? = null,
        @Part files: List<MultipartBody.Part> = emptyList()
    ): PostDto

    @PUT("/posts/{post_id}")
    suspend fun updatePost(
        @Path("post_id") postId: Int,
        @Body body: PostUpdateRequestDto
    ): PostDto

    @DELETE("/posts/{post_id}")
    suspend fun deletePost(@Path("post_id") postId: Int): retrofit2.Response<Unit>

    @POST("/posts/{post_id}/rate")
    suspend fun toggleRatePost(@Path("post_id") postId: Int): RateResponseDto

    @POST("/posts/{post_id}/bookmark")
    suspend fun toggleBookmarkPost(@Path("post_id") postId: Int): BookmarkResponseDto

    @GET("/posts/{post_id}/comments")
    suspend fun getComments(@Path("post_id") postId: Int): List<CommentDto>

    @POST("/posts/{post_id}/comments")
    suspend fun addComment(
        @Path("post_id") postId: Int,
        @Body body: CommentCreateRequestDto
    ): CommentDto

    @PUT("/posts/{post_id}/comments/{comment_id}")
    suspend fun updateComment(
        @Path("post_id") postId: Int,
        @Path("comment_id") commentId: Int,
        @Body body: CommentUpdateRequestDto
    ): CommentDto

    @DELETE("/posts/{post_id}/comments/{comment_id}")
    suspend fun deleteComment(
        @Path("post_id") postId: Int,
        @Path("comment_id") commentId: Int
    ): retrofit2.Response<Unit>

    @POST("/posts/{post_id}/report")
    suspend fun reportPost(
        @Path("post_id") postId: Int,
        @Body body: ReportRequestDto
    ): MessageResponseDto

    @POST("/posts/{post_id}/share")
    suspend fun generatePostShareLink(@Path("post_id") postId: Int): SharePostResponseDto

    @GET("/posts/{post_id}/share")
    suspend fun getPostShareLink(@Path("post_id") postId: Int): SharePostResponseDto

    // ==================== Direct-to-Storage Signed & Legacy Resumable Uploads ====================

    @POST("/media/sign")
    suspend fun signMediaUpload(@Body body: MediaSignRequestDto): MediaSignResponseDto

    @POST("/media/confirm")
    suspend fun confirmMediaUpload(@Body body: MediaConfirmRequestDto): MediaConfirmResponseDto

    @Multipart
    @POST("/media/upload-batch")
    suspend fun uploadBatch(
        @Query("folder") folder: String = "posts",
        @Part files: List<MultipartBody.Part>
    ): UploadBatchResponseDto

    @POST("/media/uploads/init")
    suspend fun initResumableUpload(@Body body: UploadInitRequestDto): UploadInitResponseDto

    @GET("/media/uploads/{session_id}")
    suspend fun getResumableUploadStatus(@Path("session_id") sessionId: String): UploadStatusResponseDto

    @PATCH("/media/uploads/{session_id}")
    suspend fun uploadChunk(
        @Path("session_id") sessionId: String,
        @Query("offset") offset: Long,
        @Body chunk: RequestBody
    ): retrofit2.Response<UploadStatusResponseDto>

    @POST("/media/uploads/{session_id}/complete")
    suspend fun completeResumableUpload(@Path("session_id") sessionId: String): UploadCompleteResponseDto

    @DELETE("/media/uploads/{session_id}")
    suspend fun cancelResumableUpload(@Path("session_id") sessionId: String): retrofit2.Response<Unit>

    @POST("/media/delete")
    suspend fun deleteMedia(@Body body: MediaDeleteRequestDto): MessageResponseDto

    // ==================== Explore, Notifications & Chat Helpers ====================

    @GET("/explore/trending")
    suspend fun getExploreTrending(): ExploreTrendingResponseDto

    @GET("/explore/people")
    suspend fun getExplorePeople(
        @Query("open_to") openTo: String? = null,
        @Query("skill") skill: String? = null,
        @Query("hashtag") hashtag: String? = null,
        @Query("q") query: String? = null,
        @Query("limit") limit: Int = 20
    ): ExplorePeopleResponseDto

    @GET("/notifications")
    suspend fun getNotifications(): NotificationsResponseDto

    @POST("/notifications/{notif_id}/read")
    suspend fun markNotificationRead(@Path("notif_id") notifId: Int): MessageResponseDto

    @POST("/notifications/read-all")
    suspend fun markAllNotificationsRead(): MessageResponseDto

    @GET("/chat/contacts")
    suspend fun getChatContacts(@Query("q") query: String? = null): ChatContactsResponseDto

    @POST("/chat/notify")
    suspend fun notifyChatMessage(@Body body: ChatNotifyRequestDto): MessageResponseDto

    @POST("/chat/message-deleted")
    suspend fun notifyChatMessageDeleted(@Body body: ChatMessageDeletedRequestDto): MessageResponseDto

    @POST("/chat/attachment-deleted")
    suspend fun notifyChatAttachmentDeleted(@Body body: ChatAttachmentDeletedRequestDto): MessageResponseDto

    @POST("/chat/react")
    suspend fun notifyChatReaction(@Body body: ChatReactionRequestDto): MessageResponseDto
}

/**
 * Rewrites every request's host/scheme/port dynamically to the user's configured FastAPI Base URL
 * and injects Authorization: Bearer <token> whenever signed in.
 */
class DynamicBlogInInterceptor(
    private val baseUrlProvider: () -> String,
    private val tokenProvider: () -> String
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val rawBase = baseUrlProvider().trim()
        if (rawBase.isBlank()) {
            throw IOException("Server URL is not configured yet. Open Server Settings to enter your BlogIn FastAPI URL.")
        }
        val parsedBase = rawBase.toHttpUrlOrNull()
            ?: throw IOException("Invalid server URL: '$rawBase'. Use https://... or http://10.0.2.2:8000")

        val basePath = parsedBase.encodedPath.trimEnd('/')
        val requestPath = original.url.encodedPath
        val combinedPath = if (basePath.isNotEmpty() && !requestPath.startsWith(basePath)) {
            "$basePath$requestPath"
        } else {
            requestPath
        }

        val newUrl = original.url.newBuilder()
            .scheme(parsedBase.scheme)
            .host(parsedBase.host)
            .port(parsedBase.port)
            .encodedPath(combinedPath)
            .build()

        val builder = original.newBuilder().url(newUrl)
        val token = tokenProvider().trim()
        val isAuthPublicRoute = requestPath.endsWith("/auth/login") ||
            requestPath.endsWith("/auth/signup") ||
            requestPath.endsWith("/auth/refresh") ||
            requestPath.endsWith("/health")
        if (token.isNotBlank() && !isAuthPublicRoute && original.header("Authorization") == null) {
            builder.header("Authorization", "Bearer $token")
        }
        return chain.proceed(builder.build())
    }
}

/**
 * Automatically intercepts HTTP 401 responses, calls POST /auth/refresh with the stored
 * refresh_token, updates tokens in memory + DataStore, and retries the original request once.
 */
class TokenRefreshAuthenticator(
    private val accessTokenProvider: () -> String,
    private val refreshTokenProvider: () -> String,
    private val onRefreshTokens: (refreshToken: String) -> Pair<String, String?>?,
    private val onAuthExpired: () -> Unit
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val path = response.request.url.encodedPath
        if (path.endsWith("/auth/login") || path.endsWith("/auth/signup") || path.endsWith("/auth/refresh")) {
            return null
        }
        if (responseCount(response) >= 2) {
            return null
        }

        synchronized(lock) {
            val currentAccess = accessTokenProvider().trim()
            val reqAuthHeader = response.request.header("Authorization")
            // Another concurrent request may have already refreshed the token.
            if (currentAccess.isNotBlank() && reqAuthHeader != "Bearer $currentAccess") {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $currentAccess")
                    .build()
            }

            val refresh = refreshTokenProvider().trim()
            if (refresh.isBlank()) {
                onAuthExpired()
                return null
            }

            val refreshed = onRefreshTokens(refresh)
            if (refreshed == null || refreshed.first.isBlank()) {
                onAuthExpired()
                return null
            }

            return response.request.newBuilder()
                .header("Authorization", "Bearer ${refreshed.first}")
                .build()
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}

object BlogInNetworkFactory {
    private const val PLACEHOLDER_BASE_URL = "https://placeholder.invalid/"

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    fun create(
        baseUrlProvider: () -> String,
        accessTokenProvider: () -> String,
        refreshTokenProvider: () -> String,
        onTokensRefreshed: (accessToken: String, refreshToken: String?) -> Unit,
        onAuthExpired: () -> Unit
    ): BlogInApiService {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }

        // Dedicated lightweight client for synchronous token refresh inside Authenticator
        val refreshClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(DynamicBlogInInterceptor(baseUrlProvider) { "" })
            .build()

        val refreshApi = Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(refreshClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(SyncRefreshApi::class.java)

        val authenticator = TokenRefreshAuthenticator(
            accessTokenProvider = accessTokenProvider,
            refreshTokenProvider = refreshTokenProvider,
            onRefreshTokens = { refreshToken ->
                runCatching {
                    val call = refreshApi.refreshTokenSync(RefreshTokenRequestDto(refreshToken))
                    val res = call.execute()
                    if (res.isSuccessful) {
                        val body = res.body()
                        if (body != null && body.accessToken.isNotBlank()) {
                            onTokensRefreshed(body.accessToken, body.refreshToken)
                            body.accessToken to body.refreshToken
                        } else null
                    } else null
                }.getOrNull()
            },
            onAuthExpired = onAuthExpired
        )

        val okHttp = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor(DynamicBlogInInterceptor(baseUrlProvider, accessTokenProvider))
            .authenticator(authenticator)
            .addInterceptor(logging)
            .build()

        return Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(BlogInApiService::class.java)
    }

    private interface SyncRefreshApi {
        @POST("/auth/refresh")
        fun refreshTokenSync(@Body body: RefreshTokenRequestDto): retrofit2.Call<AuthResponseDto>
    }
}

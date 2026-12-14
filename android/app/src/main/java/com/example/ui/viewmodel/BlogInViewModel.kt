package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.BlogInMessagingService
import com.example.data.firebase.ChatConversation
import com.example.data.firebase.ChatMessage
import com.example.data.firebase.FirebaseBridgeStatus
import com.example.data.local.BlogInCacheDatabase
import com.example.data.local.ServerConfigStore
import com.example.data.model.AppNotification
import com.example.data.model.CreatorProfile
import com.example.data.model.FeedPost
import com.example.data.model.FeedTab
import com.example.data.model.FollowStatus
import com.example.data.model.IncomingFollowRequest
import com.example.data.model.PostComment
import com.example.data.model.PostType
import com.example.data.model.ProfileUpdateRequestDto
import com.example.data.model.SessionConfig
import com.example.data.model.SharePostResponseDto
import com.example.data.model.SignupRequestDto
import com.example.data.model.ThemePreference
import com.example.data.model.TrendingTag
import com.example.data.model.UserProject
import com.example.data.model.UserSummaryDto
import com.example.data.remote.LocalMediaSelection
import com.example.data.repository.BlogInRepository
import com.example.data.repository.HealthCheckResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PeopleFilter { DISCOVER, FOLLOWING, FOLLOWERS }

sealed class ActiveChatTarget {
    data class Direct(
        val conversationId: String,
        val peerUid: String,
        val peerUserId: Int?,
        val peerName: String
    ) : ActiveChatTarget()

    data class Room(
        val slug: String,
        val title: String,
        val subtitle: String
    ) : ActiveChatTarget()
}

data class MainUiState(
    // Feed
    val activeFeedTab: FeedTab = FeedTab.FOR_YOU,
    val selectedHashtag: String? = null,
    val selectedPostType: PostType? = null,
    val selectedAuthorOpenTo: String? = null,
    val feedSearchQuery: String = "",
    val showBookmarksOnly: Boolean = false,
    val bookmarkedPosts: List<FeedPost> = emptyList(),
    val isFeedLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isColdStartWaking: Boolean = false,
    val nextCursor: Int? = null,
    val nextOffset: Int? = null,
    val feedError: String? = null,

    // Composer & Uploads
    val isCreatingPost: Boolean = false,
    val uploadProgress: Float = 0f,
    val uploadStatusText: String = "",
    val repostTarget: FeedPost? = null,

    // Post Detail & Threaded Comments
    val activeDetailPost: FeedPost? = null,
    val comments: List<PostComment> = emptyList(),
    val isCommentsLoading: Boolean = false,
    val isSubmittingComment: Boolean = false,

    // People & Explore
    val peopleFilter: PeopleFilter = PeopleFilter.DISCOVER,
    val userSearchQuery: String = "",
    val exploreOpenToFilter: String? = null,
    val exploreSkillFilter: String = "",
    val isSearchingUsers: Boolean = false,
    val trendingTags: List<TrendingTag> = emptyList(),
    val suggestedBuilders: List<CreatorProfile> = emptyList(),
    val searchResults: List<CreatorProfile> = emptyList(),
    val selectedCreator: CreatorProfile? = null,
    val selectedCreatorPosts: List<FeedPost> = emptyList(),
    val followInFlightIds: Set<Int> = emptySet(),

    // Activity & Requests
    val incomingRequests: List<IncomingFollowRequest> = emptyList(),
    val notifications: List<AppNotification> = emptyList(),
    val unreadNotificationsCount: Int = 0,
    val isNotificationsLoading: Boolean = false,

    // Own Craft Profile & Projects
    val myPosts: List<FeedPost> = emptyList(),
    val myProjects: List<UserProject> = emptyList(),
    val isUpdatingProfile: Boolean = false,

    // Chat & Firebase
    val firebaseStatus: FirebaseBridgeStatus = FirebaseBridgeStatus.NotConfiguredOnDevice,
    val firebaseUid: String = "",
    val conversations: List<ChatConversation> = emptyList(),
    val chatContacts: List<UserSummaryDto> = emptyList(),
    val activeChatTarget: ActiveChatTarget? = null,
    val activeChatMessages: List<ChatMessage> = emptyList(),
    val isSendingChatMessage: Boolean = false,

    // Share Link Sheet
    val activeSharePost: FeedPost? = null,
    val activeShareData: SharePostResponseDto? = null,
    val isGeneratingShareLink: Boolean = false,

    // Startup Splash & Health / Auth
    val isSessionBootstrapDone: Boolean = false,
    val isPingingServer: Boolean = false,
    val lastHealthCheck: HealthCheckResult? = null,
    val isAuthenticating: Boolean = false,
    val authError: String? = null
)

class BlogInViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = BlogInRepository(
        context = application,
        configStore = ServerConfigStore(application),
        database = BlogInCacheDatabase.getInstance(application)
    )

    val session: StateFlow<SessionConfig> = repository.sessionFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SessionConfig()
    )

    val posts: StateFlow<List<FeedPost>> = repository.postsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val creators: StateFlow<List<CreatorProfile>> = repository.creatorsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private var coldStartJob: Job? = null
    private var searchDebounceJob: Job? = null
    private var feedSearchJob: Job? = null
    private var conversationsJob: Job? = null
    private var activeMessagesJob: Job? = null
    private var pendingDeepLinkPostId: Int? = null
    private var hasInitializedAlerts: Boolean = false
    private var lastKnownAlertTotal: Int = 0
    private var hasInitializedConversations: Boolean = false
    private var lastKnownConversationTimestamp: Long = 0L

    init {
        viewModelScope.launch {
            val current = repository.syncRuntimeCredentials()
            _uiState.update { it.copy(isSessionBootstrapDone = true) }
            if (current.isAuthenticated) {
                bootstrapAuthenticatedSession()
            }
        }
    }

    private fun bootstrapAuthenticatedSession() {
        viewModelScope.launch {
            repository.refreshMyProfile().onSuccess { me ->
                _uiState.update {
                    it.copy(
                        myProjects = me.projects.orEmpty().map { p ->
                            UserProject(p.id, p.title, p.summary, p.techTags, p.linkUrl, p.createdAt)
                        }
                    )
                }
            }
            refreshFeed(silent = false)
            refreshActivityAndRequests()
            refreshExplore()
            refreshMyProfileCollections()
            connectFirebaseBridge()
            pendingDeepLinkPostId?.let { deepId ->
                pendingDeepLinkPostId = null
                openPostById(deepId)
            }
        }
    }

    fun connectFirebaseBridge() {
        if (!session.value.isAuthenticated) return
        viewModelScope.launch {
            val status = repository.bridgeFirebaseSession()
            _uiState.update {
                it.copy(
                    firebaseStatus = status,
                    firebaseUid = (status as? FirebaseBridgeStatus.Ready)?.uid.orEmpty()
                )
            }
            if (status is FirebaseBridgeStatus.Ready) {
                startObservingConversations(status.uid)
            }
            refreshChatContacts()
        }
    }

    private fun startObservingConversations(uid: String) {
        conversationsJob?.cancel()
        hasInitializedConversations = false
        conversationsJob = viewModelScope.launch {
            repository.observeConversations(uid).collect { list ->
                val latestTs = list.maxOfOrNull { it.updatedAtMillis } ?: 0L
                val newestFromPeer = list.maxByOrNull { it.updatedAtMillis }
                if (hasInitializedConversations && latestTs > lastKnownConversationTimestamp && newestFromPeer != null) {
                    BlogInMessagingService.playForegroundAlertSound(getApplication())
                }
                if (latestTs > lastKnownConversationTimestamp) {
                    lastKnownConversationTimestamp = latestTs
                }
                hasInitializedConversations = true
                _uiState.update { it.copy(conversations = list) }
            }
        }
    }

    private fun startColdStartWatcher() {
        coldStartJob?.cancel()
        coldStartJob = viewModelScope.launch {
            delay(4000)
            _uiState.update { it.copy(isColdStartWaking = true) }
        }
    }

    private fun stopColdStartWatcher() {
        coldStartJob?.cancel()
        _uiState.update { it.copy(isColdStartWaking = false) }
    }

    // ==================== Feed Controls ====================

    fun selectFeedTab(tab: FeedTab) {
        _uiState.update { it.copy(activeFeedTab = tab, showBookmarksOnly = false) }
        if (session.value.isAuthenticated) refreshFeed()
    }

    fun toggleBookmarksShortcut() {
        val next = !_uiState.value.showBookmarksOnly
        _uiState.update { it.copy(showBookmarksOnly = next) }
        if (next && session.value.isAuthenticated) {
            viewModelScope.launch {
                repository.getMyBookmarks().onSuccess { list ->
                    _uiState.update { it.copy(bookmarkedPosts = list) }
                }
            }
        }
    }

    fun selectPostTypeFilter(postType: PostType?) {
        val next = if (_uiState.value.selectedPostType == postType) null else postType
        _uiState.update { it.copy(selectedPostType = next) }
        if (session.value.isAuthenticated) refreshFeed()
    }

    fun selectAuthorOpenToFilter(openTo: String?) {
        val next = if (_uiState.value.selectedAuthorOpenTo == openTo) null else openTo
        _uiState.update { it.copy(selectedAuthorOpenTo = next) }
        if (session.value.isAuthenticated) refreshFeed()
    }

    fun selectHashtagFilter(hashtag: String?) {
        val clean = hashtag?.trim()?.removePrefix("#")
        val next = if (_uiState.value.selectedHashtag == clean) null else clean
        _uiState.update { it.copy(selectedHashtag = next, showBookmarksOnly = false) }
        if (session.value.isAuthenticated) refreshFeed()
    }

    fun updateFeedSearchQuery(query: String) {
        _uiState.update { it.copy(feedSearchQuery = query) }
        feedSearchJob?.cancel()
        if (!session.value.isAuthenticated) return
        feedSearchJob = viewModelScope.launch {
            delay(380)
            refreshFeed()
        }
    }

    fun refreshFeed(silent: Boolean = false) {
        if (!session.value.isAuthenticated) return
        val state = _uiState.value
        viewModelScope.launch {
            if (!silent) _uiState.update { it.copy(isFeedLoading = true, feedError = null) }
            startColdStartWatcher()
            val result = repository.refreshFeed(
                tab = state.activeFeedTab,
                hashtag = state.selectedHashtag,
                postType = state.selectedPostType,
                authorOpenTo = state.selectedAuthorOpenTo,
                query = state.feedSearchQuery.takeIf { it.isNotBlank() },
                cursor = null,
                offset = null
            )
            stopColdStartWatcher()
            result.fold(
                onSuccess = { page ->
                    _uiState.update {
                        it.copy(
                            isFeedLoading = false,
                            nextCursor = page.nextCursor,
                            nextOffset = page.nextOffset,
                            feedError = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isFeedLoading = false,
                            feedError = BlogInRepository.formatApiError(err)
                        )
                    }
                }
            )
        }
    }

    fun loadMorePosts() {
        val state = _uiState.value
        if (state.isLoadingMore || !session.value.isAuthenticated) return
        if (state.nextCursor == null && state.nextOffset == null) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            val result = repository.refreshFeed(
                tab = state.activeFeedTab,
                hashtag = state.selectedHashtag,
                postType = state.selectedPostType,
                authorOpenTo = state.selectedAuthorOpenTo,
                query = state.feedSearchQuery.takeIf { it.isNotBlank() },
                cursor = state.nextCursor,
                offset = state.nextOffset
            )
            result.fold(
                onSuccess = { page ->
                    _uiState.update {
                        it.copy(
                            isLoadingMore = false,
                            nextCursor = page.nextCursor,
                            nextOffset = page.nextOffset
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isLoadingMore = false) }
                    _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err))
                }
            )
        }
    }

    // ==================== Post Actions & Composer ====================

    fun inspectMediaUri(uri: Uri): LocalMediaSelection = repository.uploader.inspectUri(uri)

    fun startRepost(post: FeedPost?) {
        _uiState.update { it.copy(repostTarget = post) }
    }

    fun createPost(
        title: String,
        content: String,
        hashtags: String?,
        postType: PostType,
        visibility: String,
        repostOfId: Int?,
        mediaSelections: List<LocalMediaSelection>,
        onDone: () -> Unit
    ) {
        if (title.isBlank() || content.isBlank()) {
            _snackbarMessages.tryEmit("Headline and post body are required.")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(isCreatingPost = true, uploadProgress = 0.05f, uploadStatusText = "Preparing post…")
            }
            val result = repository.createPost(
                title = title,
                content = content,
                hashtags = hashtags,
                postType = postType,
                visibility = visibility,
                repostOfId = repostOfId,
                mediaSelections = mediaSelections,
                onUploadProgress = { progress, status ->
                    _uiState.update { it.copy(uploadProgress = progress, uploadStatusText = status) }
                }
            )
            _uiState.update {
                it.copy(isCreatingPost = false, uploadProgress = 0f, uploadStatusText = "", repostTarget = null)
            }
            result.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Published to BlogIn")
                    refreshFeed(silent = true)
                    refreshMyProfileCollections()
                    onDone()
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err))
                }
            )
        }
    }

    fun toggleLike(post: FeedPost) {
        viewModelScope.launch {
            repository.toggleLike(post).onSuccess { res ->
                val detail = _uiState.value.activeDetailPost
                if (detail?.id == post.id) {
                    _uiState.update {
                        it.copy(
                            activeDetailPost = detail.copy(
                                isLiked = res.isLiked ?: !detail.isLiked,
                                likesCount = res.likesCount ?: res.newRating ?: detail.likesCount
                            )
                        )
                    }
                }
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Failed to update like")
            }
        }
    }

    fun toggleBookmark(post: FeedPost) {
        viewModelScope.launch {
            repository.toggleBookmark(post).onSuccess { res ->
                val saved = res.isBookmarked ?: !post.isBookmarked
                _snackbarMessages.tryEmit(if (saved) "Saved to Bookmarks" else "Removed from Bookmarks")
                val detail = _uiState.value.activeDetailPost
                if (detail?.id == post.id) {
                    _uiState.update {
                        it.copy(
                            activeDetailPost = detail.copy(
                                isBookmarked = saved,
                                bookmarksCount = res.bookmarksCount ?: detail.bookmarksCount
                            )
                        )
                    }
                }
                if (_uiState.value.showBookmarksOnly) {
                    repository.getMyBookmarks().onSuccess { list ->
                        _uiState.update { it.copy(bookmarkedPosts = list) }
                    }
                }
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Bookmark failed")
            }
        }
    }

    fun deletePost(postId: Int) {
        viewModelScope.launch {
            repository.deletePost(postId).fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Post deleted")
                    if (_uiState.value.activeDetailPost?.id == postId) {
                        _uiState.update { it.copy(activeDetailPost = null) }
                    }
                    refreshMyProfileCollections()
                },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    fun reportPost(postId: Int, reason: String) {
        viewModelScope.launch {
            repository.reportPost(postId, reason).fold(
                onSuccess = { msg -> _snackbarMessages.tryEmit(msg) },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    fun openShareSheet(post: FeedPost) {
        _uiState.update {
            it.copy(
                activeSharePost = post,
                activeShareData = null,
                isGeneratingShareLink = true
            )
        }
        viewModelScope.launch {
            repository.generateShareLink(post).fold(
                onSuccess = { data ->
                    _uiState.update {
                        it.copy(
                            activeShareData = data,
                            isGeneratingShareLink = false
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isGeneratingShareLink = false) }
                    _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err))
                }
            )
        }
    }

    fun dismissShareSheet() {
        _uiState.update {
            it.copy(activeSharePost = null, activeShareData = null, isGeneratingShareLink = false)
        }
    }

    fun handleDeepLinkPost(postId: Int) {
        if (postId <= 0) return
        if (!session.value.isAuthenticated) {
            pendingDeepLinkPostId = postId
            _snackbarMessages.tryEmit("Sign in to view shared post #$postId")
            return
        }
        openPostById(postId)
    }

    fun openPostById(postId: Int) {
        val cached = posts.value.firstOrNull { it.id == postId }
        if (cached != null) {
            openPostDetail(cached)
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCommentsLoading = true) }
            repository.getPostDetail(postId).fold(
                onSuccess = { post ->
                    openPostDetail(post)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isCommentsLoading = false) }
                    _snackbarMessages.tryEmit("Could not open shared post #$postId: ${BlogInRepository.formatApiError(err)}")
                }
            )
        }
    }

    // ==================== Post Detail & Threaded Comments ====================

    fun openPostDetail(post: FeedPost) {
        _uiState.update { it.copy(activeDetailPost = post, comments = emptyList(), isCommentsLoading = true) }
        viewModelScope.launch {
            repository.getPostDetail(post.id).onSuccess { fresh ->
                _uiState.update { it.copy(activeDetailPost = fresh) }
            }
            repository.getComments(post.id).fold(
                onSuccess = { list ->
                    _uiState.update { it.copy(comments = list, isCommentsLoading = false) }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isCommentsLoading = false) }
                    _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err))
                }
            )
        }
    }

    fun dismissPostDetail() {
        _uiState.update { it.copy(activeDetailPost = null, comments = emptyList()) }
    }

    fun submitComment(text: String, parentId: Int? = null) {
        val post = _uiState.value.activeDetailPost ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingComment = true) }
            repository.addComment(post.id, text, parentId).fold(
                onSuccess = { created ->
                    _uiState.update {
                        it.copy(
                            comments = it.comments + created,
                            isSubmittingComment = false,
                            activeDetailPost = it.activeDetailPost?.copy(commentsCount = it.comments.size + 1)
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSubmittingComment = false) }
                    _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err))
                }
            )
        }
    }

    fun editComment(commentId: Int, newContent: String) {
        val post = _uiState.value.activeDetailPost ?: return
        if (newContent.isBlank()) return
        viewModelScope.launch {
            repository.updateComment(post.id, commentId, newContent).fold(
                onSuccess = { updated ->
                    _uiState.update { state ->
                        state.copy(comments = state.comments.map { if (it.id == commentId) updated else it })
                    }
                    _snackbarMessages.tryEmit("Comment updated")
                },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    fun deleteComment(commentId: Int) {
        val post = _uiState.value.activeDetailPost ?: return
        viewModelScope.launch {
            repository.deleteComment(post.id, commentId).fold(
                onSuccess = {
                    _uiState.update { state ->
                        val remaining = state.comments.filterNot { it.id == commentId || it.parentId == commentId }
                        state.copy(
                            comments = remaining,
                            activeDetailPost = state.activeDetailPost?.copy(commentsCount = remaining.size)
                        )
                    }
                    _snackbarMessages.tryEmit("Comment deleted")
                },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    // ==================== Network, People & Explore ====================

    fun refreshExplore() {
        if (!session.value.isAuthenticated) return
        val state = _uiState.value
        viewModelScope.launch {
            repository.getExploreTrending().onSuccess { trending ->
                _uiState.update { it.copy(trendingTags = trending.hashtags) }
            }
            repository.getExplorePeople(
                openTo = state.exploreOpenToFilter,
                skill = state.exploreSkillFilter.takeIf { it.isNotBlank() }
            ).onSuccess { builders ->
                _uiState.update { it.copy(suggestedBuilders = builders) }
            }
        }
    }

    fun setPeopleFilter(filter: PeopleFilter) {
        _uiState.update { it.copy(peopleFilter = filter) }
    }

    fun setExploreOpenToFilter(openTo: String?) {
        val next = if (_uiState.value.exploreOpenToFilter == openTo) null else openTo
        _uiState.update { it.copy(exploreOpenToFilter = next) }
        refreshExplore()
    }

    fun setExploreSkillFilter(skill: String) {
        _uiState.update { it.copy(exploreSkillFilter = skill) }
        refreshExplore()
    }

    fun updateUserSearchQuery(query: String) {
        _uiState.update { it.copy(userSearchQuery = query) }
        searchDebounceJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearchingUsers = false) }
            return
        }
        if (!session.value.isAuthenticated) return
        searchDebounceJob = viewModelScope.launch {
            delay(350)
            _uiState.update { it.copy(isSearchingUsers = true) }
            repository.searchUsers(query).fold(
                onSuccess = { results -> _uiState.update { it.copy(searchResults = results, isSearchingUsers = false) } },
                onFailure = { err ->
                    _uiState.update { it.copy(isSearchingUsers = false) }
                    _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err))
                }
            )
        }
    }

    fun refreshSocialGraph() {
        if (!session.value.isAuthenticated) return
        viewModelScope.launch {
            repository.syncSocialGraph().fold(
                onSuccess = {
                    refreshExplore()
                    _snackbarMessages.tryEmit("Network synced")
                },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    fun toggleFollowFromPost(post: FeedPost) {
        val existing = creators.value.find { it.id == post.authorId }
        val profile = existing ?: CreatorProfile(
            id = post.authorId,
            username = post.authorUsername,
            name = post.authorName,
            headline = post.authorHeadline,
            profilePic = post.authorProfilePic,
            isPrivate = post.authorIsPrivate,
            isVerified = post.authorIsVerified,
            openTo = post.authorOpenTo,
            followStatus = post.authorFollowStatus
        )
        toggleFollow(profile)
    }

    fun toggleFollow(creator: CreatorProfile, kind: String = "follow", note: String? = null) {
        if (creator.id == session.value.currentUserId) {
            _snackbarMessages.tryEmit("You cannot follow yourself.")
            return
        }
        if (creator.id in _uiState.value.followInFlightIds) return
        viewModelScope.launch {
            _uiState.update { it.copy(followInFlightIds = it.followInFlightIds + creator.id) }
            val result = repository.toggleFollow(creator, kind = kind, note = note)
            val updated = creators.value.find { it.id == creator.id }
            _uiState.update { state ->
                state.copy(
                    followInFlightIds = state.followInFlightIds - creator.id,
                    selectedCreator = if (state.selectedCreator?.id == creator.id && updated != null) {
                        state.selectedCreator.copy(followStatus = updated.followStatus)
                    } else state.selectedCreator,
                    suggestedBuilders = state.suggestedBuilders.map {
                        if (it.id == creator.id && updated != null) it.copy(followStatus = updated.followStatus) else it
                    },
                    searchResults = state.searchResults.map {
                        if (it.id == creator.id && updated != null) it.copy(followStatus = updated.followStatus) else it
                    }
                )
            }
            result.fold(
                onSuccess = { msg -> _snackbarMessages.tryEmit(msg) },
                onFailure = { err -> _snackbarMessages.tryEmit(err.message ?: "Follow action failed") }
            )
        }
    }

    fun toggleBlockCreator(creator: CreatorProfile) {
        viewModelScope.launch {
            repository.toggleBlock(creator).fold(
                onSuccess = { msg ->
                    _snackbarMessages.tryEmit(msg)
                    _uiState.update { it.copy(selectedCreator = null) }
                    refreshFeed(silent = true)
                },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    fun openCreatorProfile(creator: CreatorProfile) {
        _uiState.update { it.copy(selectedCreator = creator, selectedCreatorPosts = emptyList()) }
        if (!session.value.isAuthenticated) return
        viewModelScope.launch {
            repository.fetchFullUserProfile(creator.username).onSuccess { full ->
                _uiState.update { it.copy(selectedCreator = full) }
            }
            repository.getUserPosts(creator.username).onSuccess { userPosts ->
                _uiState.update { it.copy(selectedCreatorPosts = userPosts) }
            }
        }
    }

    fun openCreatorProfileByPost(post: FeedPost) {
        val creator = creators.value.find { it.id == post.authorId } ?: CreatorProfile(
            id = post.authorId,
            username = post.authorUsername,
            name = post.authorName,
            headline = post.authorHeadline,
            profilePic = post.authorProfilePic,
            isPrivate = post.authorIsPrivate,
            isVerified = post.authorIsVerified,
            openTo = post.authorOpenTo,
            followStatus = post.authorFollowStatus
        )
        openCreatorProfile(creator)
    }

    fun dismissCreatorProfile() {
        _uiState.update { it.copy(selectedCreator = null, selectedCreatorPosts = emptyList()) }
    }

    // ==================== Activity, Notifications & Requests ====================

    fun refreshActivityAndRequests() {
        if (!session.value.isAuthenticated) return
        viewModelScope.launch {
            _uiState.update { it.copy(isNotificationsLoading = true) }
            var reqCount = _uiState.value.incomingRequests.size
            repository.getIncomingFollowRequests().onSuccess { reqs ->
                reqCount = reqs.size
                _uiState.update { it.copy(incomingRequests = reqs) }
            }
            repository.getNotifications().fold(
                onSuccess = { payload ->
                    val newTotal = payload.unreadCount + reqCount
                    if (hasInitializedAlerts && newTotal > lastKnownAlertTotal) {
                        BlogInMessagingService.playForegroundAlertSound(getApplication())
                    }
                    lastKnownAlertTotal = newTotal
                    hasInitializedAlerts = true
                    _uiState.update {
                        it.copy(
                            notifications = payload.items,
                            unreadNotificationsCount = payload.unreadCount,
                            isNotificationsLoading = false
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isNotificationsLoading = false) }
                    _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err))
                }
            )
        }
    }

    fun acceptFollowRequest(followerId: Int) {
        viewModelScope.launch {
            repository.acceptFollowRequest(followerId).fold(
                onSuccess = { msg ->
                    _snackbarMessages.tryEmit(msg)
                    _uiState.update { state ->
                        state.copy(incomingRequests = state.incomingRequests.filterNot { it.followerId == followerId })
                    }
                    refreshActivityAndRequests()
                },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    fun declineFollowRequest(followerId: Int) {
        viewModelScope.launch {
            repository.declineFollowRequest(followerId).fold(
                onSuccess = { msg ->
                    _snackbarMessages.tryEmit(msg)
                    _uiState.update { state ->
                        state.copy(incomingRequests = state.incomingRequests.filterNot { it.followerId == followerId })
                    }
                },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    fun markNotificationRead(notifId: Int) {
        viewModelScope.launch {
            repository.markNotificationRead(notifId).onSuccess {
                _uiState.update { state ->
                    val updated = state.notifications.map { if (it.id == notifId) it.copy(isRead = true) else it }
                    state.copy(
                        notifications = updated,
                        unreadNotificationsCount = updated.count { !it.isRead }
                    )
                }
            }
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead().fold(
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(
                            notifications = state.notifications.map { it.copy(isRead = true) },
                            unreadNotificationsCount = 0
                        )
                    }
                    _snackbarMessages.tryEmit("All notifications marked as read")
                },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    // ==================== Own Profile & Projects ====================

    fun refreshMyProfileCollections() {
        if (!session.value.isAuthenticated) return
        viewModelScope.launch {
            repository.refreshMyProfile().onSuccess { me ->
                _uiState.update {
                    it.copy(
                        myProjects = me.projects.orEmpty().map { p ->
                            UserProject(p.id, p.title, p.summary, p.techTags, p.linkUrl, p.createdAt)
                        }
                    )
                }
            }
            repository.getMyPosts().onSuccess { list ->
                _uiState.update { it.copy(myPosts = list) }
            }
            repository.getMyBookmarks().onSuccess { list ->
                _uiState.update { it.copy(bookmarkedPosts = list) }
            }
        }
    }

    fun updateMyProfile(request: ProfileUpdateRequestDto, onDone: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingProfile = true) }
            repository.updateMyProfile(request).fold(
                onSuccess = {
                    _uiState.update { it.copy(isUpdatingProfile = false) }
                    _snackbarMessages.tryEmit("Profile updated")
                    onDone()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isUpdatingProfile = false) }
                    _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err))
                }
            )
        }
    }

    fun uploadAvatar(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingProfile = true) }
            repository.uploadAvatar(uri).fold(
                onSuccess = {
                    _uiState.update { it.copy(isUpdatingProfile = false) }
                    _snackbarMessages.tryEmit("Avatar updated")
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isUpdatingProfile = false) }
                    _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err))
                }
            )
        }
    }

    fun addShowcaseProject(title: String, summary: String, techTagsCsv: String, linkUrl: String?, onDone: () -> Unit) {
        if (title.isBlank() || summary.isBlank()) {
            _snackbarMessages.tryEmit("Project title and summary are required.")
            return
        }
        val tags = techTagsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
        viewModelScope.launch {
            repository.createProject(title, summary, tags, linkUrl).fold(
                onSuccess = { project ->
                    _uiState.update { it.copy(myProjects = listOf(project) + it.myProjects) }
                    _snackbarMessages.tryEmit("Project added to Showcase")
                    onDone()
                },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    fun deleteShowcaseProject(projectId: Int) {
        viewModelScope.launch {
            repository.deleteProject(projectId).fold(
                onSuccess = {
                    _uiState.update { it.copy(myProjects = it.myProjects.filterNot { p -> p.id == projectId }) }
                    _snackbarMessages.tryEmit("Project removed")
                },
                onFailure = { err -> _snackbarMessages.tryEmit(BlogInRepository.formatApiError(err)) }
            )
        }
    }

    // ==================== Realtime Chat ====================

    fun refreshChatContacts(query: String? = null) {
        if (!session.value.isAuthenticated) return
        viewModelScope.launch {
            repository.getChatContacts(query).onSuccess { list ->
                _uiState.update { it.copy(chatContacts = list) }
            }
        }
    }

    fun openDirectChatWithContact(contact: UserSummaryDto) {
        val myUid = _uiState.value.firebaseUid.ifBlank { session.value.currentUserId.toString() }
        val peerUid = contact.id.toString()
        val convId = repository.chatManager.buildConversationId(myUid, peerUid)
        openChatTarget(
            ActiveChatTarget.Direct(
                conversationId = convId,
                peerUid = peerUid,
                peerUserId = contact.id,
                peerName = contact.name?.takeIf { it.isNotBlank() } ?: "@${contact.username}"
            )
        )
    }

    fun openExistingConversation(conv: ChatConversation) {
        val myUid = _uiState.value.firebaseUid.ifBlank { session.value.currentUserId.toString() }
        val peerUid = conv.participants.firstOrNull { it != myUid } ?: conv.participants.firstOrNull().orEmpty()
        val peerName = conv.participantNames[peerUid]?.takeIf { it.isNotBlank() } ?: "Member $peerUid"
        openChatTarget(
            ActiveChatTarget.Direct(
                conversationId = conv.id,
                peerUid = peerUid,
                peerUserId = peerUid.toIntOrNull(),
                peerName = peerName
            )
        )
    }

    fun openTopicRoom(slug: String, title: String, subtitle: String) {
        openChatTarget(ActiveChatTarget.Room(slug, title, subtitle))
    }

    private fun openChatTarget(target: ActiveChatTarget) {
        _uiState.update { it.copy(activeChatTarget = target, activeChatMessages = emptyList()) }
        activeMessagesJob?.cancel()
        val uid = _uiState.value.firebaseUid.ifBlank { session.value.currentUserId.toString() }
        activeMessagesJob = viewModelScope.launch {
            val flow = when (target) {
                is ActiveChatTarget.Direct -> repository.observeConversationMessages(target.conversationId, uid)
                is ActiveChatTarget.Room -> repository.observeRoomMessages(target.slug, uid)
            }
            flow.collect { msgs ->
                _uiState.update { it.copy(activeChatMessages = msgs) }
            }
        }
    }

    fun closeActiveChat() {
        activeMessagesJob?.cancel()
        _uiState.update { it.copy(activeChatTarget = null, activeChatMessages = emptyList()) }
    }

    fun sendChatMessage(text: String, attachments: List<LocalMediaSelection> = emptyList(), sharedPostId: Int? = null) {
        val target = _uiState.value.activeChatTarget ?: return
        if (text.isBlank() && attachments.isEmpty() && sharedPostId == null) return
        val myUid = _uiState.value.firebaseUid.ifBlank { session.value.currentUserId.toString() }
        val myName = session.value.currentName.ifBlank { "@${session.value.currentUsername}" }

        viewModelScope.launch {
            _uiState.update { it.copy(isSendingChatMessage = true) }
            val result = when (target) {
                is ActiveChatTarget.Direct -> repository.sendDirectMessageWithAttachments(
                    convId = target.conversationId,
                    senderUid = myUid,
                    senderName = myName,
                    recipientId = target.peerUserId,
                    recipientUid = target.peerUid,
                    recipientName = target.peerName,
                    text = text,
                    mediaSelections = attachments,
                    sharedPostId = sharedPostId
                )
                is ActiveChatTarget.Room -> repository.sendRoomMessageWithAttachments(
                    roomSlug = target.slug,
                    senderUid = myUid,
                    senderName = myName,
                    text = text,
                    mediaSelections = attachments,
                    sharedPostId = sharedPostId
                )
            }
            _uiState.update { it.copy(isSendingChatMessage = false) }
            result.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Failed to send message")
            }
        }
    }

    fun deleteChatMessageForMe(messageId: String) {
        val target = _uiState.value.activeChatTarget ?: return
        val myUid = _uiState.value.firebaseUid.ifBlank { session.value.currentUserId.toString() }
        viewModelScope.launch {
            val res = when (target) {
                is ActiveChatTarget.Direct -> repository.chatManager.deleteMessageForMe(target.conversationId, null, messageId, myUid)
                is ActiveChatTarget.Room -> repository.chatManager.deleteMessageForMe(null, target.slug, messageId, myUid)
            }
            res.fold(
                onSuccess = { _snackbarMessages.tryEmit("Deleted for you") },
                onFailure = { err -> _snackbarMessages.tryEmit(err.message ?: "Delete failed") }
            )
        }
    }

    fun deleteChatMessageForEveryone(messageId: String) {
        val target = _uiState.value.activeChatTarget ?: return
        viewModelScope.launch {
            val res = when (target) {
                is ActiveChatTarget.Direct -> repository.deleteChatMessageForEveryone(target.conversationId, null, messageId, target.peerUserId)
                is ActiveChatTarget.Room -> repository.deleteChatMessageForEveryone(null, target.slug, messageId, null)
            }
            res.fold(
                onSuccess = { _snackbarMessages.tryEmit("Deleted for everyone") },
                onFailure = { err -> _snackbarMessages.tryEmit(err.message ?: "Delete failed") }
            )
        }
    }

    fun deleteChatAttachment(message: ChatMessage, attachmentUrl: String) {
        val target = _uiState.value.activeChatTarget ?: return
        viewModelScope.launch {
            val res = when (target) {
                is ActiveChatTarget.Direct -> repository.deleteChatMessageAttachment(
                    convId = target.conversationId,
                    roomSlug = null,
                    message = message,
                    attachmentUrl = attachmentUrl,
                    recipientId = target.peerUserId
                )
                is ActiveChatTarget.Room -> repository.deleteChatMessageAttachment(
                    convId = null,
                    roomSlug = target.slug,
                    message = message,
                    attachmentUrl = attachmentUrl,
                    recipientId = null
                )
            }
            res.fold(
                onSuccess = { _snackbarMessages.tryEmit("Attachment deleted") },
                onFailure = { err -> _snackbarMessages.tryEmit(err.message ?: "Failed to delete attachment") }
            )
        }
    }

    fun toggleChatReaction(message: ChatMessage, emoji: String) {
        val target = _uiState.value.activeChatTarget ?: return
        val myUid = _uiState.value.firebaseUid.ifBlank { session.value.currentUserId.toString() }
        viewModelScope.launch {
            val res = when (target) {
                is ActiveChatTarget.Direct -> repository.toggleChatMessageReaction(
                    convId = target.conversationId,
                    roomSlug = null,
                    message = message,
                    currentUid = myUid,
                    chosenEmoji = emoji,
                    recipientId = target.peerUserId
                )
                is ActiveChatTarget.Room -> repository.toggleChatMessageReaction(
                    convId = null,
                    roomSlug = target.slug,
                    message = message,
                    currentUid = myUid,
                    chosenEmoji = emoji,
                    recipientId = null
                )
            }
            res.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Reaction update failed")
            }
        }
    }

    // ==================== Appearance / Day-Night Theme ====================

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            repository.saveThemePreference(preference)
        }
    }

    fun toggleDayNight(isCurrentlyDark: Boolean) {
        val next = if (isCurrentlyDark) ThemePreference.LIGHT else ThemePreference.DARK
        setThemePreference(next)
    }

    // ==================== Server Health & Authentication ====================

    fun saveAndCheckHealth(url: String) {
        val trimmed = url.trim().trimEnd('/')
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            _uiState.update {
                it.copy(
                    lastHealthCheck = HealthCheckResult(
                        reachable = false,
                        latencyMs = 0,
                        statusText = "invalid_url",
                        errorDetail = "URL must start with https:// (production) or http://10.0.2.2:8000 (emulator)."
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isPingingServer = true, lastHealthCheck = null) }
            repository.saveBaseUrl(trimmed)
            startColdStartWatcher()
            val health = repository.checkHealth(trimmed)
            stopColdStartWatcher()
            _uiState.update { it.copy(isPingingServer = false, lastHealthCheck = health) }
            if (health.reachable) {
                _snackbarMessages.tryEmit("Server online (${health.latencyMs} ms)")
            }
        }
    }

    fun login(baseUrl: String, usernameOrEmail: String, password: String) {
        if (usernameOrEmail.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(authError = "Enter username/email and password.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthenticating = true, authError = null) }
            if (baseUrl.isNotBlank()) repository.saveBaseUrl(baseUrl)
            startColdStartWatcher()
            val res = repository.login(usernameOrEmail, password)
            stopColdStartWatcher()
            res.fold(
                onSuccess = { me ->
                    _uiState.update { it.copy(isAuthenticating = false, authError = null) }
                    _snackbarMessages.tryEmit("Welcome back, @${me.username}")
                    bootstrapAuthenticatedSession()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isAuthenticating = false, authError = BlogInRepository.formatApiError(err)) }
                }
            )
        }
    }

    fun signup(baseUrl: String, request: SignupRequestDto) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthenticating = true, authError = null) }
            if (baseUrl.isNotBlank()) repository.saveBaseUrl(baseUrl)
            startColdStartWatcher()
            val res = repository.signup(request)
            stopColdStartWatcher()
            res.fold(
                onSuccess = { me ->
                    _uiState.update { it.copy(isAuthenticating = false, authError = null) }
                    _snackbarMessages.tryEmit("Account created: @${me.username}")
                    bootstrapAuthenticatedSession()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isAuthenticating = false, authError = BlogInRepository.formatApiError(err)) }
                }
            )
        }
    }

    fun logout() {
        conversationsJob?.cancel()
        activeMessagesJob?.cancel()
        hasInitializedAlerts = false
        lastKnownAlertTotal = 0
        hasInitializedConversations = false
        lastKnownConversationTimestamp = 0L
        viewModelScope.launch {
            repository.logout()
            _uiState.value = MainUiState(isSessionBootstrapDone = true)
            _snackbarMessages.tryEmit("Signed out cleanly")
        }
    }
}

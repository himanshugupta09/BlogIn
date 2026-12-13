package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.UserSummaryDto
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AuthOnboardingScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CreatorProfileBottomSheet
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.MultiAttachmentComposerSheet
import com.example.ui.screens.PeopleScreen
import com.example.ui.screens.PostDetailSheet
import com.example.ui.screens.ProfileAndDeployScreen
import com.example.ui.theme.BlogInTheme
import com.example.ui.viewmodel.BlogInViewModel
import kotlinx.coroutines.launch

enum class AppDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    FEED("feed", R.string.nav_feed, Icons.Filled.Newspaper, Icons.AutoMirrored.Outlined.Article),
    PEOPLE("people", R.string.nav_people, Icons.Filled.People, Icons.Outlined.People),
    CHAT("chat", R.string.nav_chat, Icons.Filled.Forum, Icons.Outlined.Forum),
    ACTIVITY("activity", R.string.nav_activity, Icons.Filled.Notifications, Icons.Outlined.Notifications),
    PROFILE("profile", R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BlogInTheme {
                BlogInApp()
            }
        }
    }
}

@Composable
fun BlogInApp(
    viewModel: BlogInViewModel = viewModel()
) {
    val context = LocalContext.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val posts by viewModel.posts.collectAsStateWithLifecycle()
    val creators by viewModel.creators.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.FEED) }
    var showCreatePostSheet by remember { mutableStateOf(false) }
    var requestedNotifPermission by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Permission outcome handled gracefully; push notifications degrade silently if denied
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Request Android 13+ notification permission once signed in
    LaunchedEffect(session.isAuthenticated) {
        if (session.isAuthenticated && !requestedNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            requestedNotifPermission = true
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    if (!session.isAuthenticated) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            AuthOnboardingScreen(
                session = session,
                uiState = uiState,
                onSaveAndCheckHealth = viewModel::saveAndCheckHealth,
                onLogin = viewModel::login,
                onSignup = viewModel::signup,
                modifier = Modifier.padding(innerPadding)
            )
        }
        return
    }

    val activityBadgeCount = uiState.unreadNotificationsCount + uiState.incomingRequests.size
    val inActiveChatConversation =
        currentDestination == AppDestination.CHAT && uiState.activeChatTarget != null

    // Handle system Back button cleanly from secondary tabs back to Feed
    BackHandler(enabled = currentDestination != AppDestination.FEED && !inActiveChatConversation) {
        currentDestination = AppDestination.FEED
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (currentDestination == AppDestination.FEED) {
                    ExtendedFloatingActionButton(
                        onClick = { showCreatePostSheet = true },
                        icon = { Icon(Icons.Filled.Create, contentDescription = null) },
                        text = { Text(stringResource(R.string.action_new_post)) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_new_post")
                    )
                }
            },
            bottomBar = {
                if (!useNavigationRail && !inActiveChatConversation) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    NavDestinationIcon(
                                        dest = dest,
                                        selected = selected,
                                        badgeCount = if (dest == AppDestination.ACTIVITY) activityBadgeCount else 0
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_bar_${dest.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    NavDestinationIcon(
                                        dest = dest,
                                        selected = selected,
                                        badgeCount = if (dest == AppDestination.ACTIVITY) activityBadgeCount else 0
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_rail_${dest.route}")
                            )
                        }
                    }
                }

                when (currentDestination) {
                    AppDestination.FEED -> {
                        FeedScreen(
                            session = session,
                            posts = posts,
                            uiState = uiState,
                            onSelectTab = viewModel::selectFeedTab,
                            onToggleBookmarksShortcut = viewModel::toggleBookmarksShortcut,
                            onSelectPostType = viewModel::selectPostTypeFilter,
                            onSelectOpenTo = viewModel::selectAuthorOpenToFilter,
                            onSelectHashtag = viewModel::selectHashtagFilter,
                            onSearchQueryChange = viewModel::updateFeedSearchQuery,
                            onRefresh = { viewModel.refreshFeed(silent = false) },
                            onLoadMore = viewModel::loadMorePosts,
                            onPostClick = viewModel::openPostDetail,
                            onAuthorClick = viewModel::openCreatorProfileByPost,
                            onToggleFollow = viewModel::toggleFollowFromPost,
                            onToggleLike = viewModel::toggleLike,
                            onToggleBookmark = viewModel::toggleBookmark,
                            onRepostClick = { post ->
                                viewModel.startRepost(post)
                                showCreatePostSheet = true
                            },
                            onDeletePost = viewModel::deletePost,
                            onReportPost = viewModel::reportPost,
                            onOpenNotifications = { currentDestination = AppDestination.ACTIVITY }
                        )
                    }

                    AppDestination.PEOPLE -> {
                        PeopleScreen(
                            session = session,
                            creators = creators,
                            uiState = uiState,
                            onSelectFilter = viewModel::setPeopleFilter,
                            onSearchQueryChange = viewModel::updateUserSearchQuery,
                            onSelectOpenToFilter = viewModel::setExploreOpenToFilter,
                            onSkillFilterChange = viewModel::setExploreSkillFilter,
                            onTrendingTagClick = { tag ->
                                viewModel.selectHashtagFilter(tag)
                                currentDestination = AppDestination.FEED
                            },
                            onSyncGraph = viewModel::refreshSocialGraph,
                            onFollowOrUnfollow = { creator -> viewModel.toggleFollow(creator) },
                            onConnectWithNote = { creator, note ->
                                viewModel.toggleFollow(creator, kind = "connect", note = note)
                            },
                            onCreatorClick = viewModel::openCreatorProfile
                        )
                    }

                    AppDestination.CHAT -> {
                        ChatScreen(
                            session = session,
                            uiState = uiState,
                            onRetryFirebaseBridge = viewModel::connectFirebaseBridge,
                            onRefreshContacts = viewModel::refreshChatContacts,
                            onOpenContactDm = viewModel::openDirectChatWithContact,
                            onOpenConversation = viewModel::openExistingConversation,
                            onOpenTopicRoom = viewModel::openTopicRoom,
                            onCloseActiveChat = viewModel::closeActiveChat,
                            onInspectUri = viewModel::inspectMediaUri,
                            onSendMessage = { text, media ->
                                viewModel.sendChatMessage(text = text, attachments = media)
                            },
                            onDeleteForMe = viewModel::deleteChatMessageForMe,
                            onDeleteForEveryone = viewModel::deleteChatMessageForEveryone,
                            onCopiedFeedback = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }

                    AppDestination.ACTIVITY -> {
                        ActivityScreen(
                            uiState = uiState,
                            onRefresh = viewModel::refreshActivityAndRequests,
                            onAcceptRequest = viewModel::acceptFollowRequest,
                            onDeclineRequest = viewModel::declineFollowRequest,
                            onMarkNotificationRead = viewModel::markNotificationRead,
                            onMarkAllRead = viewModel::markAllNotificationsRead
                        )
                    }

                    AppDestination.PROFILE -> {
                        ProfileAndDeployScreen(
                            session = session,
                            uiState = uiState,
                            onUploadAvatar = viewModel::uploadAvatar,
                            onUpdateProfile = viewModel::updateMyProfile,
                            onAddProject = viewModel::addShowcaseProject,
                            onDeleteProject = viewModel::deleteShowcaseProject,
                            onOpenPost = viewModel::openPostDetail,
                            onSaveAndCheckHealth = viewModel::saveAndCheckHealth,
                            onSignOut = viewModel::logout,
                            onCopyFeedback = { msg ->
                                scope.launch { snackbarHostState.showSnackbar(msg) }
                            }
                        )
                    }
                }
            }
        }
    }

    // Post Detail & Threaded Comments Sheet
    uiState.activeDetailPost?.let { post ->
        PostDetailSheet(
            post = post,
            currentUserId = session.currentUserId,
            comments = uiState.comments,
            isLoadingComments = uiState.isCommentsLoading,
            isSubmittingComment = uiState.isSubmittingComment,
            onDismiss = viewModel::dismissPostDetail,
            onToggleLike = { viewModel.toggleLike(post) },
            onToggleBookmark = { viewModel.toggleBookmark(post) },
            onSubmitComment = viewModel::submitComment,
            onEditComment = viewModel::editComment,
            onDeleteComment = viewModel::deleteComment
        )
    }

    // Creator Profile Sheet
    uiState.selectedCreator?.let { creator ->
        val fallbackPosts = remember(posts, creator.id) {
            posts.filter { it.authorId == creator.id }
        }
        val creatorPosts = uiState.selectedCreatorPosts.ifEmpty { fallbackPosts }
        CreatorProfileBottomSheet(
            creator = creator,
            creatorPosts = creatorPosts,
            isOwnAccount = creator.id == session.currentUserId,
            isFollowLoading = creator.id in uiState.followInFlightIds,
            onDismiss = viewModel::dismissCreatorProfile,
            onToggleFollow = { viewModel.toggleFollow(creator) },
            onToggleBlock = { viewModel.toggleBlockCreator(creator) },
            onMessageCreator = {
                viewModel.dismissCreatorProfile()
                currentDestination = AppDestination.CHAT
                viewModel.openDirectChatWithContact(
                    UserSummaryDto(
                        id = creator.id,
                        username = creator.username,
                        name = creator.name,
                        headline = creator.headline,
                        profilePic = creator.profilePic,
                        isPrivate = creator.isPrivate,
                        isVerified = creator.isVerified,
                        openTo = creator.openTo
                    )
                )
            }
        )
    }

    // Multi-Attachment Composer & Repost Sheet
    if (showCreatePostSheet || uiState.repostTarget != null) {
        MultiAttachmentComposerSheet(
            isSubmitting = uiState.isCreatingPost,
            uploadProgress = uiState.uploadProgress,
            uploadStatusText = uiState.uploadStatusText,
            repostTarget = uiState.repostTarget,
            onInspectUri = viewModel::inspectMediaUri,
            onDismiss = {
                showCreatePostSheet = false
                viewModel.startRepost(null)
            },
            onPublish = { title, content, hashtags, postType, visibility, repostOfId, media ->
                viewModel.createPost(
                    title = title,
                    content = content,
                    hashtags = hashtags,
                    postType = postType,
                    visibility = visibility,
                    repostOfId = repostOfId,
                    mediaSelections = media
                ) {
                    showCreatePostSheet = false
                }
            }
        )
    }
}

@Composable
private fun NavDestinationIcon(
    dest: AppDestination,
    selected: Boolean,
    badgeCount: Int
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    val label = stringResource(dest.labelRes)
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}

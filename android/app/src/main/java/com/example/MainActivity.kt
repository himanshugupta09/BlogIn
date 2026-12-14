package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.firebase.BlogInMessagingService
import com.example.data.model.ThemePreference
import com.example.data.model.UserSummaryDto
import com.example.ui.components.SharePostBottomSheet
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.BlogInViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    private val _deepLinkPostId = MutableStateFlow<Int?>(null)
    private val deepLinkPostId: StateFlow<Int?> = _deepLinkPostId.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Register high-importance notification channel ("blogram_default") with sound + vibration early
        BlogInMessagingService.ensureNotificationChannel(this)
        extractDeepLinkPostId(intent)?.let { _deepLinkPostId.value = it }

        enableEdgeToEdge()
        setContent {
            BlogInApp(
                deepLinkPostIdFlow = deepLinkPostId,
                onDeepLinkConsumed = { _deepLinkPostId.value = null },
                onDarkThemeResolved = { isDark ->
                    enableEdgeToEdge(
                        statusBarStyle = if (isDark) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        },
                        navigationBarStyle = if (isDark) {
                            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                        }
                    )
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLinkPostId(intent)?.let { _deepLinkPostId.value = it }
    }

    private fun extractDeepLinkPostId(intent: Intent?): Int? {
        val data: Uri = intent?.data ?: return null
        return when {
            data.scheme.equals("blogin", ignoreCase = true) &&
                data.host.equals("post", ignoreCase = true) -> {
                data.pathSegments.firstOrNull()?.toIntOrNull()
            }
            data.scheme.equals("https", ignoreCase = true) ||
                data.scheme.equals("http", ignoreCase = true) -> {
                val segments = data.pathSegments
                if (segments.size >= 2 && segments[0].equals("p", ignoreCase = true)) {
                    segments[1].toIntOrNull()
                } else null
            }
            else -> null
        }
    }
}

@Composable
fun BlogInApp(
    deepLinkPostIdFlow: StateFlow<Int?> = MutableStateFlow(null),
    onDeepLinkConsumed: () -> Unit = {},
    onDarkThemeResolved: (Boolean) -> Unit = {},
    viewModel: BlogInViewModel = viewModel()
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val posts by viewModel.posts.collectAsStateWithLifecycle()
    val creators by viewModel.creators.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val incomingDeepLinkPostId by deepLinkPostIdFlow.collectAsStateWithLifecycle()

    val systemDark = isSystemInDarkTheme()
    val isDarkTheme = when (session.themePreference) {
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
        ThemePreference.SYSTEM -> systemDark
    }

    DisposableEffect(isDarkTheme) {
        onDarkThemeResolved(isDarkTheme)
        onDispose {}
    }

    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.FEED) }
    var showCreatePostSheet by remember { mutableStateOf(false) }
    var requestedNotifPermission by rememberSaveable { mutableStateOf(false) }
    var splashMinElapsed by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Permission outcome handled gracefully; push notifications degrade silently if denied
    }

    LaunchedEffect(Unit) {
        delay(850)
        splashMinElapsed = true
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(incomingDeepLinkPostId, uiState.isSessionBootstrapDone) {
        val targetId = incomingDeepLinkPostId
        if (targetId != null && uiState.isSessionBootstrapDone) {
            currentDestination = AppDestination.FEED
            viewModel.handleDeepLinkPost(targetId)
            onDeepLinkConsumed()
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

    val showSplash = !splashMinElapsed || !uiState.isSessionBootstrapDone

    BlogInTheme(darkTheme = isDarkTheme) {
    Box(modifier = Modifier.fillMaxSize()) {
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
                    isDarkTheme = isDarkTheme,
                    onToggleDayNight = { viewModel.toggleDayNight(isDarkTheme) },
                    onSaveAndCheckHealth = viewModel::saveAndCheckHealth,
                    onLogin = viewModel::login,
                    onSignup = viewModel::signup,
                    modifier = Modifier.padding(innerPadding)
                )
            }
        } else {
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
                                    isDarkTheme = isDarkTheme,
                                    onToggleDayNight = { viewModel.toggleDayNight(isDarkTheme) },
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
                                    onSharePost = viewModel::openShareSheet,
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
                                    onDeleteAttachment = viewModel::deleteChatAttachment,
                                    onToggleReaction = viewModel::toggleChatReaction,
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
                                    onSelectThemePreference = viewModel::setThemePreference,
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
                    onShareClick = { viewModel.openShareSheet(post) },
                    onSubmitComment = viewModel::submitComment,
                    onEditComment = viewModel::editComment,
                    onDeleteComment = viewModel::deleteComment
                )
            }

            // Shareable Link Bottom Sheet
            uiState.activeSharePost?.let { post ->
                SharePostBottomSheet(
                    post = post,
                    shareData = uiState.activeShareData,
                    isLoading = uiState.isGeneratingShareLink,
                    onDismiss = viewModel::dismissShareSheet,
                    onCopyLink = { url ->
                        clipboard.setText(AnnotatedString(url))
                        scope.launch { snackbarHostState.showSnackbar("Share link copied") }
                    },
                    onShareViaApps = { shareText ->
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Post"))
                    }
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

        // Iconic Pinterest/LinkedIn-inspired Branded BlogIn Splash Overlay
        AnimatedVisibility(
            visible = showSplash,
            exit = fadeOut(animationSpec = tween(durationMillis = 280))
        ) {
            BlogInSplashOverlay()
        }
    }
    }
}

@Composable
private fun BlogInSplashOverlay() {
    val badgeScale = remember { Animatable(0.84f) }
    val badgeAlpha = remember { Animatable(0f) }
    val footerAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            badgeScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        launch {
            badgeAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )
        }
        delay(140)
        footerAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing)
        )
    }

    val pulseTransition = rememberInfiniteTransition(label = "splash_glow")
    val glowScale by pulseTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_scale"
    )

    val brandGlowColor = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.background

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            brandGlowColor.copy(alpha = 0.14f),
                            brandGlowColor.copy(alpha = 0.04f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = size.minDimension * 0.42f * glowScale
                    ),
                    radius = size.minDimension * 0.42f * glowScale,
                    center = center
                )
            }
            .testTag("blogin_splash_overlay")
    ) {
        // Centerpiece iconic B-nib monogram squircle (Pinterest / LinkedIn style)
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .scale(badgeScale.value)
                .alpha(badgeAlpha.value),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFFB63F1D),
                shadowElevation = 14.dp,
                tonalElevation = 0.dp,
                modifier = Modifier.size(96.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_blogin_brand_mark),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Bottom-anchored editorial brand lockup
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 42.dp, start = 24.dp, end = 24.dp)
                .alpha(footerAlpha.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append("Blog")
                    }
                    withStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append("In")
                    }
                },
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = stringResource(R.string.feed_masthead_subtitle).uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    letterSpacing = 1.4.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .width(96.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(50))
            )
        }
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

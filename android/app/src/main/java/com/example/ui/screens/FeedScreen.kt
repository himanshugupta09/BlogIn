package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FeedPost
import com.example.data.model.FeedTab
import com.example.data.model.OpenToOptions
import com.example.data.model.PostType
import com.example.data.model.SessionConfig
import com.example.data.remote.LocalMediaSelection
import com.example.ui.components.EditorialPostCard
import com.example.ui.components.formatFileSize
import com.example.ui.viewmodel.MainUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    session: SessionConfig,
    posts: List<FeedPost>,
    uiState: MainUiState,
    isDarkTheme: Boolean,
    onToggleDayNight: () -> Unit,
    onSelectTab: (FeedTab) -> Unit,
    onToggleBookmarksShortcut: () -> Unit,
    onSelectPostType: (PostType?) -> Unit,
    onSelectOpenTo: (String?) -> Unit,
    onSelectHashtag: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onPostClick: (FeedPost) -> Unit,
    onAuthorClick: (FeedPost) -> Unit,
    onToggleFollow: (FeedPost) -> Unit,
    onToggleLike: (FeedPost) -> Unit,
    onToggleBookmark: (FeedPost) -> Unit,
    onRepostClick: (FeedPost) -> Unit,
    onSharePost: (FeedPost) -> Unit,
    onDeletePost: (Int) -> Unit,
    onReportPost: (Int, String) -> Unit,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSearchBar by remember { mutableStateOf(false) }
    var reportTargetPostId by remember { mutableStateOf<Int?>(null) }

    val displayedPosts = if (uiState.showBookmarksOnly) uiState.bookmarkedPosts else posts

    PullToRefreshBox(
        isRefreshing = uiState.isFeedLoading,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Masthead + Actions (Search, Bookmarks, Notifications Badge)
                item(key = "feed_masthead") {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!uiState.showBookmarksOnly) {
                                    Image(
                                        painter = painterResource(id = R.drawable.ic_blogin_brand_mark),
                                        contentDescription = stringResource(R.string.app_name),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (uiState.showBookmarksOnly) "Saved Bookmarks" else "BlogIn",
                                        style = MaterialTheme.typography.displaySmall,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = session.currentHeadline.ifBlank { "@${session.currentUsername} · Niche Craft Network" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onToggleDayNight,
                                    modifier = Modifier.testTag("feed_theme_toggle_btn")
                                ) {
                                    Icon(
                                        imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                        contentDescription = stringResource(R.string.cd_toggle_theme)
                                    )
                                }
                                IconButton(
                                    onClick = { showSearchBar = !showSearchBar },
                                    modifier = Modifier.testTag("feed_search_toggle_btn")
                                ) {
                                    Icon(
                                        imageVector = if (showSearchBar) Icons.Filled.Close else Icons.Filled.Search,
                                        contentDescription = "Search posts"
                                    )
                                }
                                IconButton(
                                    onClick = onToggleBookmarksShortcut,
                                    modifier = Modifier.testTag("feed_bookmarks_btn")
                                ) {
                                    Icon(
                                        imageVector = if (uiState.showBookmarksOnly) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                        contentDescription = "Saved bookmarks",
                                        tint = if (uiState.showBookmarksOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    onClick = onOpenNotifications,
                                    modifier = Modifier.testTag("feed_notifications_btn")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (uiState.unreadNotificationsCount > 0) {
                                                Badge {
                                                    Text("${uiState.unreadNotificationsCount.coerceAtMost(99)}")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (uiState.unreadNotificationsCount > 0) {
                                                Icons.Filled.Notifications
                                            } else {
                                                Icons.Outlined.Notifications
                                            },
                                            contentDescription = "Notifications"
                                        )
                                    }
                                }
                            }
                        }

                        // Expandable Search Field
                        AnimatedVisibility(visible = showSearchBar) {
                            OutlinedTextField(
                                value = uiState.feedSearchQuery,
                                onValueChange = onSearchQueryChange,
                                placeholder = { Text("Search posts, ideas, build logs…") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (uiState.feedSearchQuery.isNotBlank()) {
                                        IconButton(onClick = { onSearchQueryChange("") }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp)
                                    .testTag("feed_search_input")
                            )
                        }

                        if (!uiState.showBookmarksOnly) {
                            Spacer(Modifier.height(12.dp))
                            val tabs = listOf(FeedTab.FOR_YOU, FeedTab.NETWORK, FeedTab.TRENDING)
                            SingleChoiceSegmentedButtonRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("feed_tabs_segmented")
                            ) {
                                tabs.forEachIndexed { idx, tab ->
                                    SegmentedButton(
                                        selected = uiState.activeFeedTab == tab,
                                        onClick = { onSelectTab(tab) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, tabs.size),
                                        modifier = Modifier.testTag("feed_tab_${tab.apiValue}")
                                    ) {
                                        Text(tab.label, maxLines = 1)
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            // PostType & Open-To Filter Chips
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(PostType.entries) { type ->
                                    FilterChip(
                                        selected = uiState.selectedPostType == type,
                                        onClick = { onSelectPostType(type) },
                                        label = { Text(type.label) }
                                    )
                                }
                                items(OpenToOptions.all.take(4)) { openOption ->
                                    FilterChip(
                                        selected = uiState.selectedAuthorOpenTo == openOption,
                                        onClick = { onSelectOpenTo(openOption) },
                                        label = { Text("Open: $openOption") }
                                    )
                                }
                            }
                        }

                        // Active Hashtag Filter Chip
                        AnimatedVisibility(visible = !uiState.selectedHashtag.isNullOrBlank()) {
                            Row(modifier = Modifier.padding(top = 8.dp)) {
                                InputChip(
                                    selected = true,
                                    onClick = { onSelectHashtag(null) },
                                    label = { Text("#${uiState.selectedHashtag}") },
                                    trailingIcon = {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear hashtag", modifier = Modifier.size(16.dp))
                                    }
                                )
                            }
                        }
                    }
                }

                // Cold-Start Indicator
                if (uiState.isColdStartWaking) {
                    item(key = "cold_start_banner") {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.HourglassTop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Waking up your free-tier FastAPI Space… this can take up to 45s after idle sleep.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                // Error Banner
                if (!uiState.feedError.isNullOrBlank()) {
                    item(key = "feed_error") {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = uiState.feedError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = onRefresh) { Text("Retry") }
                            }
                        }
                    }
                }

                if (displayedPosts.isEmpty() && !uiState.isFeedLoading) {
                    item(key = "empty_feed") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = if (uiState.showBookmarksOnly) {
                                        "No saved bookmarks yet"
                                    } else {
                                        "No posts match this view yet"
                                    },
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = if (uiState.showBookmarksOnly) {
                                        "Tap the bookmark icon on any post to save it for later reference."
                                    } else {
                                        "Switch tabs, clear active filters, or publish your first craft update with the + button."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(12.dp))
                                FilledTonalButton(onClick = onRefresh) {
                                    Text("Refresh Feed")
                                }
                            }
                        }
                    }
                } else {
                    items(displayedPosts, key = { it.id }) { post ->
                        EditorialPostCard(
                            post = post,
                            isOwnPost = post.authorId == session.currentUserId,
                            isFollowLoading = post.authorId in uiState.followInFlightIds,
                            onPostClick = { onPostClick(post) },
                            onAuthorClick = { onAuthorClick(post) },
                            onToggleFollow = { onToggleFollow(post) },
                            onToggleLike = { onToggleLike(post) },
                            onToggleBookmark = { onToggleBookmark(post) },
                            onOpenComments = { onPostClick(post) },
                            onRepostClick = { onRepostClick(post) },
                            onShareClick = { onSharePost(post) },
                            onHashtagClick = { tag -> onSelectHashtag(tag) },
                            onDeletePost = if (post.authorId == session.currentUserId) {
                                { onDeletePost(post.id) }
                            } else null,
                            onReportPost = if (post.authorId != session.currentUserId) {
                                { reportTargetPostId = post.id }
                            } else null
                        )
                    }

                    if (!uiState.showBookmarksOnly && (uiState.nextCursor != null || uiState.nextOffset != null)) {
                        item(key = "load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    enabled = !uiState.isLoadingMore,
                                    modifier = Modifier.testTag("load_more_posts_btn")
                                ) {
                                    if (uiState.isLoadingMore) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text("Load More Posts")
                                }
                            }
                        }
                    }
                }

                item(key = "bottom_fab_spacer") {
                    Spacer(Modifier.height(76.dp))
                }
            }
        }
    }

    reportTargetPostId?.let { targetId ->
        ReportPostDialog(
            onDismiss = { reportTargetPostId = null },
            onConfirm = { reason ->
                onReportPost(targetId, reason)
                reportTargetPostId = null
            }
        )
    }
}

@Composable
private fun ReportPostDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var reason by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report Post", style = MaterialTheme.typography.headlineSmall) },
        text = {
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Reason (e.g. spam, harassment, off-topic)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason.ifBlank { "Community guideline concern" }) }
            ) {
                Text("Submit Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiAttachmentComposerSheet(
    isSubmitting: Boolean,
    uploadProgress: Float,
    uploadStatusText: String,
    repostTarget: FeedPost?,
    onInspectUri: (android.net.Uri) -> LocalMediaSelection,
    onDismiss: () -> Unit,
    onPublish: (
        title: String,
        content: String,
        hashtags: String?,
        postType: PostType,
        visibility: String,
        repostOfId: Int?,
        media: List<LocalMediaSelection>
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var hashtags by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(PostType.INSIGHT) }
    var visibility by remember { mutableStateOf("public") }
    var mediaItems by remember { mutableStateOf<List<LocalMediaSelection>>(emptyList()) }

    // Zero-permission Photo Picker for multiple images/videos
    val visualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 6)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val inspected = uris.map(onInspectUri)
            mediaItems = (mediaItems + inspected).distinctBy { it.uri }
        }
    }

    // Zero-permission SAF Document Picker for PDFs, audio, or other craft artifacts
    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val inspected = uris.map(onInspectUri)
            mediaItems = (mediaItems + inspected).distinctBy { it.uri }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (repostTarget != null) "Quote Repost" else "Create Craft Post",
                style = MaterialTheme.typography.headlineSmall
            )

            repostTarget?.let { target ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Quoting @${target.authorUsername}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = target.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Post Type Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PostType.entries) { type ->
                    FilterChip(
                        selected = selectedType == type,
                        onClick = { selectedType = type },
                        label = { Text(type.label) }
                    )
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Headline") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("compose_title_input")
            )
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Share an insight, build log, question, or resource…") },
                minLines = 3,
                maxLines = 7,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("compose_content_input")
            )
            OutlinedTextField(
                value = hashtags,
                onValueChange = { hashtags = it },
                label = { Text("Hashtags (e.g. kotlin fastapi design)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("compose_hashtags_input")
            )

            // Visibility Toggle
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = visibility == "public",
                    onClick = { visibility = "public" },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) {
                    Text("Public")
                }
                SegmentedButton(
                    selected = visibility == "followers",
                    onClick = { visibility = "followers" },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) {
                    Text("Followers Only")
                }
            }

            // Attached Files List
            if (mediaItems.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    mediaItems.forEach { item ->
                        InputChip(
                            selected = true,
                            onClick = { mediaItems = mediaItems.filterNot { it.uri == item.uri } },
                            label = {
                                Text(
                                    "${item.fileName.take(18)} (${formatFileSize(item.sizeBytes)})",
                                    maxLines = 1
                                )
                            },
                            trailingIcon = {
                                Icon(Icons.Filled.Close, contentDescription = "Remove file", modifier = Modifier.size(15.dp))
                            }
                        )
                    }
                }
            }

            // Resumable Upload Progress Bar
            if (isSubmitting && uploadProgress > 0f) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { uploadProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = uploadStatusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            visualPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("pick_media_btn")
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Media")
                    }
                    OutlinedButton(
                        onClick = {
                            documentPicker.launch(arrayOf("application/pdf", "audio/*", "text/*", "*/*"))
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("pick_doc_btn")
                    ) {
                        Icon(Icons.Filled.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("File")
                    }
                }

                Button(
                    onClick = {
                        onPublish(
                            title,
                            content,
                            hashtags.ifBlank { null },
                            selectedType,
                            visibility,
                            repostTarget?.id,
                            mediaItems
                        )
                    },
                    enabled = title.isNotBlank() && content.isNotBlank() && !isSubmitting,
                    modifier = Modifier.testTag("publish_post_btn")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text("Publish")
                }
            }
        }
    }
}

package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AttachmentItem
import com.example.data.model.FeedPost
import com.example.data.model.FollowStatus
import com.example.data.model.OpenToOptions
import com.example.data.model.PostType
import com.example.data.model.RepostSummary

@Composable
fun EditorialAvatar(
    name: String,
    imageUrl: String?,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier
) {
    val initials = name.trim()
        .split(Regex("\\s+"))
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { "?" }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(
                model = imageUrl,
                contentDescription = "$name avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PostTypeBadge(postType: PostType, modifier: Modifier = Modifier) {
    val (bg, fg) = when (postType) {
        PostType.INSIGHT -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        PostType.SHOWCASE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        PostType.QUESTION -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        PostType.OPPORTUNITY -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        PostType.RESOURCE -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        modifier = modifier
    ) {
        Text(
            text = postType.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun OpenToPill(openTo: String, modifier: Modifier = Modifier) {
    val label = OpenToOptions.toDisplay(openTo) ?: return
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun FollowActionButton(
    status: FollowStatus,
    isLoading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labelOverride: String? = null,
    testTagName: String = "follow_action_button"
) {
    val targetContainer by animateColorAsState(
        targetValue = when (status) {
            FollowStatus.NOT_FOLLOWING -> MaterialTheme.colorScheme.primary
            FollowStatus.FOLLOWING -> MaterialTheme.colorScheme.secondaryContainer
            FollowStatus.REQUESTED -> MaterialTheme.colorScheme.tertiaryContainer
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "follow_bg"
    )
    val targetContent by animateColorAsState(
        targetValue = when (status) {
            FollowStatus.NOT_FOLLOWING -> MaterialTheme.colorScheme.onPrimary
            FollowStatus.FOLLOWING -> MaterialTheme.colorScheme.onSecondaryContainer
            FollowStatus.REQUESTED -> MaterialTheme.colorScheme.onTertiaryContainer
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "follow_fg"
    )

    val label = labelOverride ?: when (status) {
        FollowStatus.NOT_FOLLOWING -> stringResource(R.string.action_follow)
        FollowStatus.FOLLOWING -> stringResource(R.string.action_following)
        FollowStatus.REQUESTED -> stringResource(R.string.action_requested)
    }
    val icon = when (status) {
        FollowStatus.NOT_FOLLOWING -> Icons.Filled.PersonAddAlt1
        FollowStatus.FOLLOWING -> Icons.Filled.Check
        FollowStatus.REQUESTED -> Icons.Filled.HourglassTop
    }

    OutlinedButton(
        onClick = onClick,
        enabled = !isLoading,
        shape = RoundedCornerShape(50),
        border = when (status) {
            FollowStatus.NOT_FOLLOWING -> null
            FollowStatus.FOLLOWING -> BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
            FollowStatus.REQUESTED -> BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f))
        },
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = targetContainer,
            contentColor = targetContent
        ),
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 5.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTagName)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = targetContent
            )
        } else {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.width(5.dp))
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun AttachmentsGallery(
    imageUrl: String?,
    attachments: List<AttachmentItem>,
    modifier: Modifier = Modifier,
    onOpenAttachment: ((List<AttachmentItem>, Int) -> Unit)? = null,
    onDeleteAttachment: ((AttachmentItem) -> Unit)? = null
) {
    val mediaItems = remember(imageUrl, attachments) {
        val list = mutableListOf<AttachmentItem>()
        if (attachments.isNotEmpty()) {
            list += attachments
        } else if (!imageUrl.isNullOrBlank()) {
            list += AttachmentItem(url = imageUrl, type = "image")
        }
        list
    }
    if (mediaItems.isEmpty()) return

    var localLightboxIndex by remember(mediaItems) { mutableStateOf<Int?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<AttachmentItem?>(null) }

    val openItem: (AttachmentItem) -> Unit = { clicked ->
        val idx = mediaItems.indexOf(clicked).coerceAtLeast(0)
        if (onOpenAttachment != null) {
            onOpenAttachment(mediaItems, idx)
        } else {
            localLightboxIndex = idx
        }
    }

    val visualItems = mediaItems.filter { it.type == "image" || it.type == "video" }
    val docOrAudioItems = mediaItems.filter { it.type != "image" && it.type != "video" }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (visualItems.size == 1) {
            val item = visualItems.first()
            MediaTile(
                item = item,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f),
                onOpen = { openItem(item) },
                onRequestDelete = onDeleteAttachment?.let { { pendingDeleteItem = item } }
            )
        } else if (visualItems.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(visualItems) { item ->
                    MediaTile(
                        item = item,
                        modifier = Modifier
                            .width(240.dp)
                            .aspectRatio(4f / 3f),
                        onOpen = { openItem(item) },
                        onRequestDelete = onDeleteAttachment?.let { { pendingDeleteItem = item } }
                    )
                }
            }
        }

        docOrAudioItems.forEach { doc ->
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable { openItem(doc) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when (doc.type) {
                            "audio" -> Icons.Filled.Audiotrack
                            "document" -> Icons.Filled.Description
                            else -> Icons.Filled.AttachFile
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = doc.name?.takeIf { it.isNotBlank() } ?: doc.url.substringAfterLast('/'),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildString {
                            append(doc.type.uppercase())
                            doc.size?.takeIf { it > 0 }?.let {
                                append(" · ")
                                append(formatFileSize(it.toLong()))
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (onDeleteAttachment != null) {
                        IconButton(
                            onClick = { pendingDeleteItem = doc },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Remove attachment",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    localLightboxIndex?.let { index ->
        MediaLightboxDialog(
            items = mediaItems,
            initialIndex = index,
            onDismiss = { localLightboxIndex = null },
            onDeleteAttachment = onDeleteAttachment
        )
    }

    pendingDeleteItem?.let { itemToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("Remove attachment?") },
            text = {
                Text("This removes the file from the message and deletes it from cloud storage for everyone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteItem = null
                        onDeleteAttachment?.invoke(itemToDelete)
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MediaTile(
    item: AttachmentItem,
    modifier: Modifier,
    onOpen: () -> Unit,
    onRequestDelete: (() -> Unit)? = null
) {
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onOpen),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = item.url,
            contentDescription = item.name ?: "Post media",
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize()
        )
        if (item.type == "video") {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayCircleOutline,
                    contentDescription = "Open video",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(6.dp)
                        .size(34.dp)
                )
            }
        }
        if (onRequestDelete != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.68f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRequestDelete)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Remove attachment",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun RepostQuoteBox(
    repost: RepostSummary,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EditorialAvatar(name = repost.authorName, imageUrl = repost.authorProfilePic, size = 24.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = repost.authorName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "@${repost.authorUsername}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (repost.title.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = repost.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (repost.content.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = repost.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorialPostCard(
    post: FeedPost,
    isOwnPost: Boolean,
    isFollowLoading: Boolean,
    onPostClick: () -> Unit,
    onAuthorClick: () -> Unit,
    onToggleFollow: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenComments: () -> Unit,
    onRepostClick: () -> Unit,
    onShareClick: () -> Unit,
    onHashtagClick: (String) -> Unit,
    onDeletePost: (() -> Unit)? = null,
    onReportPost: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onPostClick)
            .testTag("post_card_${post.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        tonalElevation = 1.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Author Header + Follow + Overflow
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onAuthorClick)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditorialAvatar(
                        name = post.authorName,
                        imageUrl = post.authorProfilePic,
                        size = 44.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = post.authorName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (post.authorIsVerified) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.Verified,
                                    contentDescription = "Verified builder",
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                            if (post.authorIsPrivate) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = "Private account",
                                    modifier = Modifier.size(13.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (!post.authorHeadline.isNullOrBlank()) {
                            Text(
                                text = post.authorHeadline,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = buildString {
                                append("@${post.authorUsername}")
                                formatShortDate(post.publishedAt)?.let {
                                    append(" · ")
                                    append(it)
                                }
                                if (post.visibility.equals("followers", ignoreCase = true)) {
                                    append(" · Network")
                                }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!isOwnPost) {
                    FollowActionButton(
                        status = post.authorFollowStatus,
                        isLoading = isFollowLoading,
                        onClick = onToggleFollow,
                        testTagName = "post_follow_btn_${post.authorId}"
                    )
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "More options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Share post") },
                            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onShareClick()
                            }
                        )
                        if (isOwnPost && onDeletePost != null) {
                            DropdownMenuItem(
                                text = { Text("Delete post") },
                                leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onDeletePost()
                                }
                            )
                        } else if (onReportPost != null) {
                            DropdownMenuItem(
                                text = { Text("Report post") },
                                leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onReportPost()
                                }
                            )
                        }
                    }
                }
            }

            // Type Badge & Open-To Pill
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PostTypeBadge(post.postType)
                if (!post.authorOpenTo.isNullOrBlank()) {
                    OpenToPill(post.authorOpenTo)
                }
            }

            // Editorial Headline (Newsreader Serif)
            if (post.title.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = post.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Body Content
            if (post.content.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = post.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f),
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Multi-Attachment Gallery / Doc Chips
            if (post.attachments.isNotEmpty() || !post.imageUrl.isNullOrBlank()) {
                Spacer(Modifier.height(12.dp))
                AttachmentsGallery(imageUrl = post.imageUrl, attachments = post.attachments)
            }

            // Quoted Repost Preview
            post.repostOf?.let { repost ->
                Spacer(Modifier.height(12.dp))
                RepostQuoteBox(repost = repost)
            }

            // Hashtag Chips
            if (post.hashtags.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    post.hashtags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onHashtagClick(tag) }
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(4.dp))

            // LinkedIn-Style Action Bar: Like, Comment, Repost, Bookmark, Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ActionCounterPill(
                    icon = if (post.isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    label = "${post.likesCount}",
                    active = post.isLiked,
                    contentDesc = if (post.isLiked) "Unlike" else "Like",
                    onClick = onToggleLike,
                    testTagName = "like_btn_${post.id}"
                )
                ActionCounterPill(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    label = "${post.commentsCount}",
                    active = false,
                    contentDesc = "Comments",
                    onClick = onOpenComments,
                    testTagName = "comments_btn_${post.id}"
                )
                ActionCounterPill(
                    icon = Icons.Filled.Repeat,
                    label = "${post.repostsCount}",
                    active = false,
                    contentDesc = "Repost or quote",
                    onClick = onRepostClick,
                    testTagName = "repost_btn_${post.id}"
                )
                ActionCounterPill(
                    icon = if (post.isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    label = if (post.bookmarksCount > 0) "${post.bookmarksCount}" else "",
                    active = post.isBookmarked,
                    contentDesc = if (post.isBookmarked) "Remove bookmark" else "Save bookmark",
                    onClick = onToggleBookmark,
                    testTagName = "bookmark_btn_${post.id}"
                )
                IconButton(
                    onClick = onShareClick,
                    modifier = Modifier.testTag("share_btn_${post.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share post",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionCounterPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    contentDesc: String,
    onClick: () -> Unit,
    testTagName: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(testTagName)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(19.dp)
        )
        if (label.isNotBlank()) {
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun formatShortDate(isoTimestamp: String?): String? {
    if (isoTimestamp.isNullOrBlank()) return null
    val datePart = isoTimestamp.substringBefore("T").substringBefore(" ")
    return if (datePart.length >= 10) datePart else isoTimestamp.take(16)
}

fun formatFileSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}

fun openExternalUrl(context: android.content.Context, url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    }
}

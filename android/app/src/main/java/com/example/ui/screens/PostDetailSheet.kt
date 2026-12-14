package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.FeedPost
import com.example.data.model.PostComment
import com.example.ui.components.AttachmentsGallery
import com.example.ui.components.AvatarZoomTarget
import com.example.ui.components.EditorialAvatar
import com.example.ui.components.PostTypeBadge
import com.example.ui.components.ProfileAvatarLightboxDialog
import com.example.ui.components.RepostQuoteBox
import com.example.ui.components.formatShortDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostDetailSheet(
    post: FeedPost,
    currentUserId: Int,
    comments: List<PostComment>,
    isLoadingComments: Boolean,
    isSubmittingComment: Boolean,
    onDismiss: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleBookmark: () -> Unit,
    onShareClick: () -> Unit,
    onSubmitComment: (text: String, parentId: Int?) -> Unit,
    onEditComment: (commentId: Int, newContent: String) -> Unit,
    onDeleteComment: (commentId: Int) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<PostComment?>(null) }
    var editingComment by remember { mutableStateOf<PostComment?>(null) }
    var showAvatarZoom by remember { mutableStateOf(false) }

    // Group comments into top-level threads and indented replies by parentId
    val topLevel = remember(comments) { comments.filter { it.parentId == null } }
    val repliesByParent = remember(comments) {
        comments.filter { it.parentId != null }.groupBy { it.parentId }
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
                .padding(bottom = 24.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Full Post Body
                item(key = "detail_post_body") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EditorialAvatar(
                                name = post.authorName,
                                imageUrl = post.authorProfilePic,
                                size = 40.dp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showAvatarZoom = true }
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(post.authorName, style = MaterialTheme.typography.titleSmall)
                                    if (post.authorIsVerified) {
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            Icons.Filled.Verified,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "@${post.authorUsername}" + (formatShortDate(post.publishedAt)?.let { " · $it" }.orEmpty()),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            PostTypeBadge(post.postType)
                        }

                        if (post.title.isNotBlank()) {
                            Text(post.title, style = MaterialTheme.typography.headlineSmall)
                        }
                        if (post.content.isNotBlank()) {
                            Text(post.content, style = MaterialTheme.typography.bodyLarge)
                        }
                        if (post.attachments.isNotEmpty() || !post.imageUrl.isNullOrBlank()) {
                            AttachmentsGallery(imageUrl = post.imageUrl, attachments = post.attachments)
                        }
                        post.repostOf?.let { RepostQuoteBox(it) }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = onToggleLike) {
                                Icon(
                                    imageVector = if (post.isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (post.isLiked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text("${post.likesCount} Likes")
                            }
                            TextButton(onClick = onToggleBookmark) {
                                Icon(
                                    imageVector = if (post.isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = null,
                                    tint = if (post.isBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(if (post.isBookmarked) "Saved" else "Save")
                            }
                            TextButton(
                                onClick = onShareClick,
                                modifier = Modifier.testTag("detail_share_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share post",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text("Share")
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "Threaded Discussion (${comments.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }

                if (isLoadingComments) {
                    item(key = "comments_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (comments.isEmpty()) {
                    item(key = "comments_empty") {
                        Text(
                            text = "No comments yet. Share your thoughts below.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                } else {
                    items(topLevel, key = { it.id }) { comment ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThreadedCommentRow(
                                comment = comment,
                                isOwn = comment.authorId == currentUserId,
                                isReply = false,
                                onReply = { replyingTo = comment },
                                onEdit = { editingComment = comment },
                                onDelete = { onDeleteComment(comment.id) }
                            )
                            repliesByParent[comment.id].orEmpty().forEach { reply ->
                                ThreadedCommentRow(
                                    comment = reply,
                                    isOwn = reply.authorId == currentUserId,
                                    isReply = true,
                                    onReply = { replyingTo = comment },
                                    onEdit = { editingComment = reply },
                                    onDelete = { onDeleteComment(reply.id) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Active Reply Indicator
            replyingTo?.let { parent ->
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InputChip(
                        selected = true,
                        onClick = { replyingTo = null },
                        label = { Text("Replying to @${parent.authorUsername}") },
                        trailingIcon = {
                            Icon(Icons.Filled.Close, contentDescription = "Cancel reply", modifier = Modifier.size(15.dp))
                        }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text(if (replyingTo != null) "Write a reply…" else "Add a comment…")
                    },
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("comment_input_field")
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            onSubmitComment(draft, replyingTo?.id)
                            draft = ""
                            replyingTo = null
                        }
                    },
                    enabled = draft.isNotBlank() && !isSubmittingComment,
                    modifier = Modifier.testTag("send_comment_btn")
                ) {
                    if (isSubmittingComment) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send comment",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    if (showAvatarZoom) {
        ProfileAvatarLightboxDialog(
            avatar = AvatarZoomTarget(
                name = post.authorName,
                username = post.authorUsername,
                headline = post.authorHeadline,
                imageUrl = post.authorProfilePic,
                isOwnAccount = post.authorId == currentUserId
            ),
            onDismiss = { showAvatarZoom = false }
        )
    }

    editingComment?.let { target ->
        var editedText by remember(target.id) { mutableStateOf(target.content) }
        AlertDialog(
            onDismissRequest = { editingComment = null },
            title = { Text("Edit Comment", style = MaterialTheme.typography.titleLarge) },
            text = {
                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editedText.isNotBlank()) {
                            onEditComment(target.id, editedText)
                            editingComment = null
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingComment = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ThreadedCommentRow(
    comment: PostComment,
    isOwn: Boolean,
    isReply: Boolean,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (isReply) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (isReply) 28.dp else 0.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EditorialAvatar(
                    name = comment.authorName,
                    imageUrl = comment.authorProfilePic,
                    size = if (isReply) 26.dp else 32.dp
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${comment.authorUsername}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    formatShortDate(comment.createdAt)?.let { date ->
                        Text(
                            text = date + if (!comment.updatedAt.isNullOrBlank()) " (edited)" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onReply, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = "Reply",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
                if (isOwn) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit comment",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Delete comment",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(text = comment.content, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

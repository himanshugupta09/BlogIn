package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.CircleShape
import com.example.data.firebase.ChatConversation
import com.example.data.firebase.ChatMessage
import com.example.data.firebase.DefaultTopicRooms
import com.example.data.firebase.FirebaseBridgeStatus
import com.example.data.model.SessionConfig
import com.example.data.model.UserSummaryDto
import com.example.data.model.resolveMediaUrl
import com.example.data.remote.LocalMediaSelection
import com.example.ui.components.AttachmentsGallery
import com.example.ui.components.AvatarZoomTarget
import com.example.ui.components.EditorialAvatar
import com.example.ui.components.ProfileAvatarLightboxDialog
import com.example.ui.viewmodel.ActiveChatTarget
import com.example.ui.viewmodel.MainUiState
import java.text.BreakIterator

private val QuickReactionEmojis = listOf("❤️", "😂", "😮", "😢", "🙏", "👍")

private data class EmojiCategory(val label: String, val emojis: List<String>)

private val ExtendedEmojiCategories = listOf(
    EmojiCategory(
        label = "Smileys",
        emojis = listOf(
            "😂", "😭", "🥳", "😎", "🤯", "🤩", "🥺", "🤔", "😮", "😢",
            "😡", "💀", "🫡", "🫠", "😅", "😁", "🥹", "🤗", "😴", "🤪"
        )
    ),
    EmojiCategory(
        label = "Gestures",
        emojis = listOf(
            "👍", "👏", "🙌", "🙏", "🤝", "🫶", "👀", "✌️", "👌", "💪",
            "🤙", "🤞", "👋", "🫵", "👎", "🤟"
        )
    ),
    EmojiCategory(
        label = "Hearts",
        emojis = listOf(
            "❤️", "❤️‍🔥", "🧡", "💛", "💚", "💙", "💜", "🤍", "🖤", "💖",
            "💘", "✨", "🌟", "💫", "⚡", "🔥"
        )
    ),
    EmojiCategory(
        label = "Craft & Vibe",
        emojis = listOf(
            "🎉", "🚀", "💯", "💻", "☕", "💡", "✅", "❌", "🏆", "🎯",
            "📌", "🧠", "🛠️", "📱", "🎵", "📚"
        )
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    session: SessionConfig,
    uiState: MainUiState,
    onRetryFirebaseBridge: () -> Unit,
    onRefreshContacts: (String?) -> Unit,
    onOpenContactDm: (UserSummaryDto) -> Unit,
    onOpenConversation: (ChatConversation) -> Unit,
    onOpenTopicRoom: (slug: String, title: String, subtitle: String) -> Unit,
    onCloseActiveChat: () -> Unit,
    onInspectUri: (Uri) -> LocalMediaSelection,
    onSendMessage: (text: String, media: List<LocalMediaSelection>) -> Unit,
    onDeleteForMe: (String) -> Unit,
    onDeleteForEveryone: (String) -> Unit,
    onDeleteAttachment: (ChatMessage, String) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onCopiedFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTarget = uiState.activeChatTarget
    if (activeTarget != null) {
        BackHandler { onCloseActiveChat() }
        ActiveConversationView(
            target = activeTarget,
            currentUid = uiState.firebaseUid.ifBlank { session.currentUserId.toString() },
            messages = uiState.activeChatMessages,
            isSending = uiState.isSendingChatMessage,
            onBack = onCloseActiveChat,
            onInspectUri = onInspectUri,
            onSendMessage = onSendMessage,
            onDeleteForMe = onDeleteForMe,
            onDeleteForEveryone = onDeleteForEveryone,
            onDeleteAttachment = onDeleteAttachment,
            onToggleReaction = onToggleReaction,
            onCopiedFeedback = onCopiedFeedback,
            modifier = modifier
        )
        return
    }

    var selectedTab by remember { mutableStateOf(0) } // 0 = DMs, 1 = Topic Rooms
    var showContactPicker by remember { mutableStateOf(false) }
    var zoomedAvatar by remember { mutableStateOf<AvatarZoomTarget?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "chat_header") {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Chat", style = MaterialTheme.typography.displaySmall)
                            Text(
                                text = "Realtime Firestore DMs & Niche Craft Rooms",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                onRefreshContacts(null)
                                showContactPicker = true
                            },
                            modifier = Modifier.testTag("new_dm_btn")
                        ) {
                            Icon(Icons.Filled.AddComment, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New DM")
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) { Text("Direct Messages") }
                        SegmentedButton(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) { Text("Topic Rooms") }
                    }
                }
            }

            // Firebase Bridge Status Banner (Safe Guard when google-services.json or backend Firebase is not ready)
            if (uiState.firebaseStatus !is FirebaseBridgeStatus.Ready) {
                item(key = "firebase_status_card") {
                    val (headline, detail) = when (val st = uiState.firebaseStatus) {
                        FirebaseBridgeStatus.NotConfiguredOnDevice ->
                            "Firebase SDK Ready (Awaiting google-services.json)" to
                                "Add your Firebase project's google-services.json into app/ and rebuild to activate realtime Firestore DMs & FCM push notifications."
                        FirebaseBridgeStatus.ServerDisabled ->
                            "Firebase Disabled on Server (HTTP 503)" to
                                "Your FastAPI backend reported Firebase is not yet configured. Add Firebase Admin credentials on your server, then tap Retry."
                        is FirebaseBridgeStatus.Error ->
                            "Chat Connection Paused" to st.message
                        is FirebaseBridgeStatus.Ready -> "" to ""
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = headline,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            FilledTonalButton(onClick = onRetryFirebaseBridge) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Retry Firebase Bridge")
                            }
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                if (uiState.conversations.isEmpty()) {
                    item(key = "empty_dms") {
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
                                Icon(
                                    Icons.Filled.Forum,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text("No Direct Messages yet", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Tap New DM to pick a builder from /chat/contacts and start a realtime conversation.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(uiState.conversations, key = { it.id }) { conv ->
                        val myUid = uiState.firebaseUid.ifBlank { session.currentUserId.toString() }
                        val peerUid = conv.participants.firstOrNull { it != myUid } ?: conv.participants.firstOrNull().orEmpty()
                        val peerName = conv.participantNames[peerUid]?.takeIf { it.isNotBlank() } ?: "Member #$peerUid"

                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onOpenConversation(conv) }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                EditorialAvatar(
                                    name = peerName,
                                    imageUrl = null,
                                    size = 44.dp,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            zoomedAvatar = AvatarZoomTarget(
                                                name = peerName,
                                                username = peerUid,
                                                imageUrl = null
                                            )
                                        }
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peerName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = conv.lastMessage.ifBlank { "Tap to open thread" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(DefaultTopicRooms.all, key = { it.slug }) { room ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onOpenTopicRoom(room.slug, room.title, room.subtitle) }
                            .testTag("topic_room_${room.slug}")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.Tag,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(room.title, style = MaterialTheme.typography.titleMedium)
                                Text(room.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showContactPicker) {
        ChatContactPickerSheet(
            baseUrl = session.baseUrl,
            contacts = uiState.chatContacts,
            onSearch = { q -> onRefreshContacts(q) },
            onSelectContact = { contact ->
                showContactPicker = false
                onOpenContactDm(contact)
            },
            onDismiss = { showContactPicker = false }
        )
    }

    zoomedAvatar?.let { avatar ->
        ProfileAvatarLightboxDialog(
            avatar = avatar,
            onDismiss = { zoomedAvatar = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatContactPickerSheet(
    baseUrl: String,
    contacts: List<UserSummaryDto>,
    onSearch: (String?) -> Unit,
    onSelectContact: (UserSummaryDto) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }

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
            Text("Start Direct Message", style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(
                value = query,
                onValueChange = {
                    query = it
                    onSearch(it.ifBlank { null })
                },
                placeholder = { Text("Filter contacts…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (contacts.isEmpty()) {
                Text(
                    text = "No contacts returned from /chat/contacts yet. Follow builders in the Network tab first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(contacts, key = { it.id }) { contact ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onSelectContact(contact) }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                EditorialAvatar(
                                    name = contact.name ?: contact.username,
                                    imageUrl = resolveMediaUrl(baseUrl, contact.profilePic),
                                    size = 38.dp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(contact.name ?: contact.username, style = MaterialTheme.typography.titleSmall)
                                    Text("@${contact.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ActiveConversationView(
    target: ActiveChatTarget,
    currentUid: String,
    messages: List<ChatMessage>,
    isSending: Boolean,
    onBack: () -> Unit,
    onInspectUri: (Uri) -> LocalMediaSelection,
    onSendMessage: (String, List<LocalMediaSelection>) -> Unit,
    onDeleteForMe: (String) -> Unit,
    onDeleteForEveryone: (String) -> Unit,
    onDeleteAttachment: (ChatMessage, String) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onCopiedFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var draft by remember { mutableStateOf("") }
    var pendingAttachments by remember { mutableStateOf<List<LocalMediaSelection>>(emptyList()) }
    var emojiPickerTargetMsg by remember { mutableStateOf<ChatMessage?>(null) }

    val visualPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 4)
    ) { uris ->
        if (uris.isNotEmpty()) {
            pendingAttachments = (pendingAttachments + uris.map(onInspectUri)).distinctBy { it.uri }
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            pendingAttachments = (pendingAttachments + uris.map(onInspectUri)).distinctBy { it.uri }
        }
    }

    val headerTitle = when (target) {
        is ActiveChatTarget.Direct -> target.peerName
        is ActiveChatTarget.Room -> target.title
    }
    val headerSubtitle = when (target) {
        is ActiveChatTarget.Direct -> "Direct Message · Long-press any bubble for options"
        is ActiveChatTarget.Room -> target.subtitle
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Conversation Header
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_btn")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chat list")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(headerTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(headerSubtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Messages List
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item(key = "chat_empty_thread") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No messages yet. Say hello!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == currentUid
                    val myReaction = msg.reactions[currentUid]
                    var menuOpen by remember(msg.id) { mutableStateOf(false) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
                    ) {
                        Column(
                            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                        ) {
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(
                                        topStart = 16.dp,
                                        topEnd = 16.dp,
                                        bottomStart = if (isMine) 16.dp else 4.dp,
                                        bottomEnd = if (isMine) 4.dp else 16.dp
                                    ),
                                    color = if (isMine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .widthIn(max = 300.dp)
                                        .combinedClickable(
                                            onClick = {},
                                            onLongClick = { menuOpen = true }
                                        )
                                        .testTag("chat_bubble_${msg.id}")
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        if (!isMine && msg.senderName.isNotBlank()) {
                                            Text(
                                                text = msg.senderName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary
                                            )
                                            Spacer(Modifier.height(2.dp))
                                        }
                                        if (msg.isDeleted) {
                                            Text(
                                                text = "This message was deleted",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            if (msg.text.isNotBlank()) {
                                                Text(
                                                    text = msg.text,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (isMine) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                            if (msg.attachments.isNotEmpty()) {
                                                Spacer(Modifier.height(6.dp))
                                                AttachmentsGallery(
                                                    imageUrl = null,
                                                    attachments = msg.attachments,
                                                    onDeleteAttachment = if (isMine) { item ->
                                                        onDeleteAttachment(msg, item.url)
                                                    } else null
                                                )
                                            }
                                        }
                                    }
                                }

                                DropdownMenu(
                                    expanded = menuOpen,
                                    onDismissRequest = { menuOpen = false }
                                ) {
                                    // WhatsApp-style floating emoji reaction tray
                                    if (!msg.isDeleted) {
                                        Row(
                                            modifier = Modifier
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                                .testTag("reaction_tray_${msg.id}"),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            QuickReactionEmojis.forEach { emoji ->
                                                val isSelected = myReaction == emoji
                                                Surface(
                                                    shape = CircleShape,
                                                    color = if (isSelected) {
                                                        MaterialTheme.colorScheme.primaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
                                                    },
                                                    border = if (isSelected) {
                                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                                    } else null,
                                                    modifier = Modifier
                                                        .size(38.dp)
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            menuOpen = false
                                                            onToggleReaction(msg, emoji)
                                                        }
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(text = emoji, fontSize = 18.sp)
                                                    }
                                                }
                                            }
                                            // WhatsApp-style '+' More Emojis button
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        menuOpen = false
                                                        emojiPickerTargetMsg = msg
                                                    }
                                                    .testTag("reaction_more_btn_${msg.id}")
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Add,
                                                        contentDescription = "More emojis",
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    }

                                    if (!msg.isDeleted && msg.text.isNotBlank()) {
                                        DropdownMenuItem(
                                            text = { Text("Copy") },
                                            leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                            onClick = {
                                                menuOpen = false
                                                clipboard.setText(AnnotatedString(msg.text))
                                                onCopiedFeedback("Message copied")
                                            }
                                        )
                                    }
                                    if (isMine && !msg.isDeleted && msg.attachments.isNotEmpty()) {
                                        msg.attachments.forEachIndexed { idx, att ->
                                            val label = if (msg.attachments.size == 1) {
                                                "Remove Attachment"
                                            } else {
                                                val name = att.name?.takeIf { it.isNotBlank() }?.take(18) ?: "Attachment ${idx + 1}"
                                                "Remove $name"
                                            }
                                            DropdownMenuItem(
                                                text = { Text(label) },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Filled.DeleteOutline,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                onClick = {
                                                    menuOpen = false
                                                    onDeleteAttachment(msg, att.url)
                                                }
                                            )
                                        }
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Delete for Me") },
                                        leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null) },
                                        onClick = {
                                            menuOpen = false
                                            onDeleteForMe(msg.id)
                                        }
                                    )
                                    if (isMine && !msg.isDeleted) {
                                        DropdownMenuItem(
                                            text = { Text("Delete for Everyone") },
                                            leadingIcon = { Icon(Icons.Filled.DeleteForever, contentDescription = null) },
                                            onClick = {
                                                menuOpen = false
                                                onDeleteForEveryone(msg.id)
                                            }
                                        )
                                    }
                                }
                            }

                            // Grouped interactive reaction pills beneath bubble
                            if (!msg.isDeleted && msg.reactions.isNotEmpty()) {
                                val grouped = remember(msg.reactions) {
                                    msg.reactions.values
                                        .groupingBy { it }
                                        .eachCount()
                                        .entries
                                        .sortedByDescending { it.value }
                                }
                                Spacer(Modifier.height(4.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.widthIn(max = 280.dp)
                                ) {
                                    grouped.forEach { (emoji, count) ->
                                        val isMineReaction = myReaction == emoji
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = if (isMineReaction) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                            border = BorderStroke(
                                                width = 1.dp,
                                                color = if (isMineReaction) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                }
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable { onToggleReaction(msg, emoji) }
                                                .testTag("reaction_pill_${msg.id}_$emoji")
                                        ) {
                                            Text(
                                                text = if (count > 1) "$emoji $count" else emoji,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isMineReaction) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Pending Attachments Strip
        if (pendingAttachments.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(pendingAttachments, key = { it.uri.toString() }) { item ->
                    InputChip(
                        selected = true,
                        onClick = { pendingAttachments = pendingAttachments.filterNot { it.uri == item.uri } },
                        label = { Text(item.fileName.take(18)) },
                        trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Remove", modifier = Modifier.size(14.dp)) }
                    )
                }
            }
        }

        // Composer Row
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    visualPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, contentDescription = "Attach media")
            }
            IconButton(
                onClick = { docPicker.launch(arrayOf("*/*")) }
            ) {
                Icon(Icons.Filled.AttachFile, contentDescription = "Attach document")
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = { Text("Message…") },
                maxLines = 3,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_message_input")
            )
            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = {
                    if (draft.isNotBlank() || pendingAttachments.isNotEmpty()) {
                        onSendMessage(draft, pendingAttachments)
                        draft = ""
                        pendingAttachments = emptyList()
                    }
                },
                enabled = !isSending && (draft.isNotBlank() || pendingAttachments.isNotEmpty()),
                modifier = Modifier.testTag("chat_send_btn")
            ) {
                if (isSending) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send message",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    emojiPickerTargetMsg?.let { targetMsg ->
        FullEmojiReactionSheet(
            currentMyReaction = targetMsg.reactions[currentUid],
            onSelectEmoji = { chosenEmoji ->
                emojiPickerTargetMsg = null
                onToggleReaction(targetMsg, chosenEmoji)
            },
            onDismiss = { emojiPickerTargetMsg = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullEmojiReactionSheet(
    currentMyReaction: String?,
    onSelectEmoji: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customInput by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }
    var selectedCategory by remember { mutableStateOf<String?>(null) } // null = All

    val displayedEmojis = remember(selectedCategory) {
        if (selectedCategory == null) {
            ExtendedEmojiCategories.flatMap { it.emojis }.distinct()
        } else {
            ExtendedEmojiCategories.firstOrNull { it.label == selectedCategory }?.emojis.orEmpty()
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
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Choose any reaction",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = if (currentMyReaction != null) {
                        "Current reaction: $currentMyReaction · Tap any emoji or enter one from your keyboard"
                    } else {
                        "Pick from below or switch to your keyboard's emoji panel"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Keyboard Any-Emoji Input Row (supports all Unicode, skin-tone & ZWJ emojis up to 32 UTF-8 bytes)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { raw ->
                        customInput = raw
                        inputError = null
                        val trimmed = raw.trim()
                        val extracted = extractSingleEmojiGrapheme(trimmed)
                        // Auto-apply immediately when the user taps a single valid emoji from system emoji keyboard
                        if (extracted != null && trimmed == extracted) {
                            onSelectEmoji(extracted)
                        }
                    },
                    placeholder = { Text("Pick any emoji from keyboard...") },
                    singleLine = true,
                    isError = inputError != null,
                    supportingText = inputError?.let { err -> { Text(err) } },
                    trailingIcon = {
                        if (customInput.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    customInput = ""
                                    inputError = null
                                }
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear emoji input")
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("emoji_keyboard_input")
                )
                FilledTonalButton(
                    onClick = {
                        val extracted = extractSingleEmojiGrapheme(customInput)
                        if (extracted != null) {
                            onSelectEmoji(extracted)
                        } else {
                            inputError = "Enter a valid emoji (up to 32 bytes)"
                        }
                    },
                    enabled = customInput.isNotBlank(),
                    modifier = Modifier.testTag("emoji_keyboard_submit_btn")
                ) {
                    Text("React")
                }
            }

            // Category Filter Strip
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "cat_all") {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") }
                    )
                }
                items(ExtendedEmojiCategories, key = { it.label }) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat.label,
                        onClick = { selectedCategory = cat.label },
                        label = { Text(cat.label) }
                    )
                }
            }

            // Scrollable Extended Emoji Grid
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .testTag("extended_emoji_grid")
            ) {
                gridItems(displayedEmojis, key = { it }) { emoji ->
                    val isSelected = currentMyReaction == emoji
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else null,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectEmoji(emoji) }
                            .testTag("emoji_grid_item_$emoji")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(text = emoji, fontSize = 24.sp)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Safely extracts the first valid Unicode emoji grapheme cluster using [BreakIterator]
 * (preserving surrogate pairs, skin-tone modifiers, flags, and ZWJ sequences like ❤️‍🔥),
 * rejects plain ASCII words/numbers, and verifies it fits within 32 UTF-8 bytes.
 */
private fun extractSingleEmojiGrapheme(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(trimmed)
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        val grapheme = trimmed.substring(start, end).trim()
        if (grapheme.isNotEmpty() && isValidEmojiGrapheme(grapheme)) {
            return grapheme
        }
        start = end
        end = iterator.next()
    }
    return null
}

private fun isValidEmojiGrapheme(grapheme: String): Boolean {
    if (grapheme.toByteArray(Charsets.UTF_8).size > 32) return false
    var hasEmojiOrSymbol = false
    var hasKeycapEnclosing = false
    var hasAsciiAlphaNum = false
    var index = 0
    while (index < grapheme.length) {
        val cp = Character.codePointAt(grapheme, index)
        index += Character.charCount(cp)
        when {
            cp == 0x20E3 -> {
                hasKeycapEnclosing = true
                hasEmojiOrSymbol = true
            }
            cp in 'a'.code..'z'.code || cp in 'A'.code..'Z'.code -> return false
            cp in '0'.code..'9'.code -> hasAsciiAlphaNum = true
            cp >= 0x1F000 ||
                cp in 0x2600..0x27BF ||
                cp in 0x2300..0x23FF ||
                cp in 0x2B00..0x2BFF ||
                cp == 0x00A9 || cp == 0x00AE || cp == 0x203C || cp == 0x2049 ||
                cp == 0x2122 || cp == 0x2139 || cp in 0x2194..0x21AA ||
                cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299 -> {
                hasEmojiOrSymbol = true
            }
            else -> {
                val type = Character.getType(cp)
                if (type == Character.OTHER_SYMBOL.toInt() || type == Character.MODIFIER_SYMBOL.toInt()) {
                    hasEmojiOrSymbol = true
                }
            }
        }
    }
    if (hasAsciiAlphaNum && !hasKeycapEnclosing) return false
    return hasEmojiOrSymbol
}

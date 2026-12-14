package com.example.ui.components

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.AttachmentItem
import com.example.data.model.FeedPost
import com.example.data.model.SharePostResponseDto
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.net.URLEncoder

private val LightboxScrim = Color(0xFF0D0C0B).copy(alpha = 0.95f)
private val LightboxBarBg = Color(0xFF0D0C0B).copy(alpha = 0.78f)
private val LightboxInk = Color(0xFFF6F2EC)
private val LightboxMuted = Color(0xFFC2B9AE)

data class AvatarZoomTarget(
    val name: String,
    val username: String,
    val headline: String? = null,
    val imageUrl: String? = null,
    val isOwnAccount: Boolean = false
)

@Composable
fun MediaLightboxDialog(
    items: List<AttachmentItem>,
    initialIndex: Int,
    onDismiss: () -> Unit,
    onDeleteAttachment: ((AttachmentItem) -> Unit)? = null
) {
    if (items.isEmpty()) return
    val context = LocalContext.current
    var currentIndex by remember(items, initialIndex) {
        mutableIntStateOf(initialIndex.coerceIn(0, items.lastIndex))
    }
    var pendingDeleteItem by remember { mutableStateOf<AttachmentItem?>(null) }
    val safeIndex = currentIndex.coerceIn(0, items.lastIndex)
    val current = items[safeIndex]
    val displayTitle = current.name?.takeIf { it.isNotBlank() }
        ?: current.url.substringAfterLast('/').substringBefore('?').ifBlank { current.type.uppercase() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LightboxScrim)
                .testTag("media_lightbox_dialog")
        ) {
            // Main Media Stage
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 64.dp, bottom = if (items.size > 1) 72.dp else 16.dp),
                contentAlignment = Alignment.Center
            ) {
                when (current.type.lowercase()) {
                    "image" -> ZoomableImageStage(
                        imageUrl = current.url,
                        contentDesc = displayTitle
                    )

                    "video" -> InlineVideoStage(
                        videoUrl = current.url,
                        onOpenExternally = { openExternalUrl(context, current.url) }
                    )

                    "audio" -> InlineAudioStage(
                        item = current,
                        displayTitle = displayTitle,
                        onOpenExternally = { openExternalUrl(context, current.url) }
                    )

                    else -> InlineDocumentStage(
                        item = current,
                        displayTitle = displayTitle,
                        onOpenExternally = { openExternalUrl(context, current.url) }
                    )
                }
            }

            // Translucent Top Toolbar
            Surface(
                color = LightboxBarBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("lightbox_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close media viewer",
                            tint = LightboxInk
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = LightboxInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            if (items.size > 1) append("${currentIndex + 1} / ${items.size} · ")
                            append(current.type.uppercase())
                            current.size?.takeIf { it > 0 }?.let {
                                append(" · ")
                                append(formatFileSize(it.toLong()))
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = LightboxMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (onDeleteAttachment != null) {
                        IconButton(
                            onClick = { pendingDeleteItem = current },
                            modifier = Modifier.testTag("lightbox_delete_attachment_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete attachment",
                                tint = Color(0xFFFFB4AB)
                            )
                        }
                    }
                    IconButton(
                        onClick = { openExternalUrl(context, current.url) },
                        modifier = Modifier.testTag("lightbox_open_external_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = "Open externally",
                            tint = LightboxInk
                        )
                    }
                }
            }

            // Multi-item Prev / Next Navigation Bar
            if (items.size > 1) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = LightboxBarBg,
                        border = BorderStroke(1.dp, LightboxInk.copy(alpha = 0.2f))
                    ) {
                        IconButton(
                            onClick = { if (currentIndex > 0) currentIndex-- },
                            enabled = currentIndex > 0,
                            modifier = Modifier.testTag("lightbox_prev_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous attachment",
                                tint = if (currentIndex > 0) LightboxInk else LightboxMuted.copy(alpha = 0.4f)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = LightboxBarBg,
                        border = BorderStroke(1.dp, LightboxInk.copy(alpha = 0.2f))
                    ) {
                        Text(
                            text = "${currentIndex + 1} / ${items.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = LightboxInk,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = LightboxBarBg,
                        border = BorderStroke(1.dp, LightboxInk.copy(alpha = 0.2f))
                    ) {
                        IconButton(
                            onClick = { if (currentIndex < items.lastIndex) currentIndex++ },
                            enabled = currentIndex < items.lastIndex,
                            modifier = Modifier.testTag("lightbox_next_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next attachment",
                                tint = if (currentIndex < items.lastIndex) LightboxInk else LightboxMuted.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDeleteItem?.let { itemToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("Delete attachment?") },
            text = {
                Text("This removes the file from the message and deletes it from cloud storage for everyone.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteItem = null
                        onDeleteAttachment?.invoke(itemToDelete)
                        if (items.size <= 1) {
                            onDismiss()
                        } else if (currentIndex >= items.lastIndex) {
                            currentIndex = (items.size - 2).coerceAtLeast(0)
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_attachment_btn")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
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
private fun ZoomableImageStage(
    imageUrl: String,
    contentDesc: String
) {
    var scale by remember(imageUrl) { mutableFloatStateOf(1f) }
    var offset by remember(imageUrl) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(imageUrl) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(imageUrl) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                    if (newScale <= 1.01f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        val maxX = (size.width * (newScale - 1f)) / 2f
                        val maxY = (size.height * (newScale - 1f)) / 2f
                        scale = newScale
                        offset = Offset(
                            x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                            y = (offset.y + pan.y).coerceIn(-maxY, maxY)
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = contentDesc,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
    }
}

@Composable
private fun InlineVideoStage(
    videoUrl: String,
    onOpenExternally: () -> Unit
) {
    var isPreparing by remember(videoUrl) { mutableStateOf(true) }
    var hasError by remember(videoUrl) { mutableStateOf(false) }
    var videoViewRef by remember(videoUrl) { mutableStateOf<VideoView?>(null) }

    DisposableEffect(videoUrl) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (hasError) {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Unable to stream video inline.", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = onOpenExternally) {
                        Icon(Icons.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Externally")
                    }
                }
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        videoViewRef = this
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoURI(Uri.parse(videoUrl))
                        setOnPreparedListener { mp ->
                            isPreparing = false
                            mp.isLooping = false
                            start()
                        }
                        setOnErrorListener { _, _, _ ->
                            isPreparing = false
                            hasError = true
                            true
                        }
                    }
                },
                update = { view ->
                    videoViewRef = view
                },
                modifier = Modifier.fillMaxSize()
            )
            if (isPreparing) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun InlineAudioStage(
    item: AttachmentItem,
    displayTitle: String,
    onOpenExternally: () -> Unit
) {
    var isPrepared by remember(item.url) { mutableStateOf(false) }
    var isPlaying by remember(item.url) { mutableStateOf(false) }
    var hasError by remember(item.url) { mutableStateOf(false) }
    var durationMs by remember(item.url) { mutableIntStateOf(0) }
    var positionMs by remember(item.url) { mutableIntStateOf(0) }
    var playerRef by remember(item.url) { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(item.url) {
        val player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            setOnPreparedListener { mp ->
                isPrepared = true
                durationMs = mp.duration.coerceAtLeast(0)
                mp.start()
                isPlaying = true
            }
            setOnCompletionListener {
                isPlaying = false
                positionMs = 0
            }
            setOnErrorListener { _, _, _ ->
                hasError = true
                isPrepared = false
                isPlaying = false
                true
            }
        }
        playerRef = player
        runCatching {
            player.setDataSource(item.url)
            player.prepareAsync()
        }.onFailure {
            hasError = true
        }

        onDispose {
            runCatching {
                if (player.isPlaying) player.stop()
                player.release()
            }
            playerRef = null
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        while (isPlaying && isPrepared) {
            positionMs = runCatching { playerRef?.currentPosition ?: 0 }.getOrDefault(0)
            delay(250)
        }
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Audiotrack,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildString {
                append(item.mimeType ?: "AUDIO")
                item.size?.takeIf { it > 0 }?.let {
                    append(" · ")
                    append(formatFileSize(it.toLong()))
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (hasError) {
                Text(
                    text = "Unable to stream audio inline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else if (!isPrepared) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp))
            } else {
                val maxDur = durationMs.coerceAtLeast(1)
                Slider(
                    value = positionMs.coerceIn(0, maxDur).toFloat(),
                    onValueChange = { target ->
                        positionMs = target.toInt()
                        runCatching { playerRef?.seekTo(positionMs) }
                    },
                    valueRange = 0f..maxDur.toFloat(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatAudioMillis(positionMs), style = MaterialTheme.typography.labelSmall)
                    Text(formatAudioMillis(durationMs), style = MaterialTheme.typography.labelSmall)
                }
                Button(
                    onClick = {
                        val mp = playerRef ?: return@Button
                        if (isPlaying) {
                            runCatching { mp.pause() }
                            isPlaying = false
                        } else {
                            runCatching { mp.start() }
                            isPlaying = true
                        }
                    },
                    modifier = Modifier.testTag("audio_play_pause_btn")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play"
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isPlaying) "Pause" else "Play")
                }
            }

            OutlinedButton(onClick = onOpenExternally) {
                Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open / Download File")
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InlineDocumentStage(
    item: AttachmentItem,
    displayTitle: String,
    onOpenExternally: () -> Unit
) {
    val isHttps = item.url.startsWith("https://", ignoreCase = true)
    val isPlainText = displayTitle.endsWith(".txt", true) ||
        displayTitle.endsWith(".md", true) ||
        displayTitle.endsWith(".csv", true) ||
        item.mimeType?.startsWith("text/", true) == true
    val previewUrl = remember(item.url, isHttps, isPlainText) {
        if (!isHttps) {
            null
        } else if (isPlainText) {
            item.url
        } else {
            val encoded = URLEncoder.encode(item.url, "UTF-8")
            "https://docs.google.com/gview?embedded=true&url=$encoded"
        }
    }
    var isLoading by remember(previewUrl) { mutableStateOf(previewUrl != null) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Document metadata + explicit Open / Download action bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        append(item.mimeType ?: item.type.uppercase())
                        item.size?.takeIf { it > 0 }?.let {
                            append(" · ")
                            append(formatFileSize(it.toLong()))
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onOpenExternally,
                    modifier = Modifier.testTag("doc_open_download_btn")
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open / Download")
                }
            }

            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (previewUrl != null) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    if (newProgress >= 90) isLoading = false
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val scheme = request?.url?.scheme?.lowercase()
                                    return scheme != "https"
                                }
                            }
                            loadUrl(previewUrl)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Inline document preview requires an HTTPS URL.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onOpenExternally) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open / Download File")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileAvatarLightboxDialog(
    avatar: AvatarZoomTarget,
    onDismiss: () -> Unit,
    onChangePhoto: (() -> Unit)? = null
) {
    val initials = remember(avatar.name) {
        avatar.name.trim()
            .split(Regex("\\s+"))
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "?" }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LightboxScrim)
                .testTag("profile_avatar_lightbox")
        ) {
            // Top profile header
            Surface(
                color = LightboxBarBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("avatar_lightbox_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close avatar preview",
                            tint = LightboxInk
                        )
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                        Text(
                            text = avatar.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = LightboxInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("@${avatar.username}")
                                if (!avatar.headline.isNullOrBlank()) {
                                    append(" · ")
                                    append(avatar.headline)
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = LightboxMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Center Zoomable Avatar or Monogram Emblem
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 72.dp, bottom = if (avatar.isOwnAccount && onChangePhoto != null) 84.dp else 24.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!avatar.imageUrl.isNullOrBlank()) {
                    ZoomableImageStage(
                        imageUrl = avatar.imageUrl,
                        contentDesc = "${avatar.name} profile photo"
                    )
                } else {
                    var scale by remember { mutableFloatStateOf(1f) }
                    Box(
                        modifier = Modifier
                            .size(220.dp)
                            .graphicsLayer(scaleX = scale, scaleY = scale)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onDoubleTap = { scale = if (scale > 1.05f) 1f else 1.6f }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 68.sp),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Bottom Change Photo CTA for own account
            if (avatar.isOwnAccount && onChangePhoto != null) {
                Surface(
                    color = LightboxBarBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Button(
                            onClick = {
                                onDismiss()
                                onChangePhoto()
                            },
                            modifier = Modifier.testTag("avatar_lightbox_change_photo_btn")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Change Photo")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharePostBottomSheet(
    post: FeedPost,
    shareData: SharePostResponseDto?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onCopyLink: (String) -> Unit,
    onShareViaApps: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val resolvedUrl = shareData?.shareUrl
        ?: post.shareUrl
        ?: "https://blogram-api.onrender.com/p/${post.id}"
    val resolvedText = shareData?.shareText ?: buildString {
        if (post.title.isNotBlank()) append("${post.title}\n")
        append("by @${post.authorUsername} on BlogIn\n$resolvedUrl")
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Share, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Share Post", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        text = post.title.ifBlank { "Post #${post.id}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Generating shareable link…", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Link,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = resolvedUrl,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onCopyLink(resolvedUrl)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_sheet_copy_btn")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Link")
                    }
                    Button(
                        onClick = {
                            onShareViaApps(resolvedText)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_sheet_apps_btn")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share via Apps")
                    }
                }
            }
        }
    }
}

private fun formatAudioMillis(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val mins = totalSec / 60
    val secs = totalSec % 60
    return String.format("%d:%02d", mins, secs)
}

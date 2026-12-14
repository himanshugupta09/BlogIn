package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import com.example.R
import com.example.data.model.FeedPost
import com.example.data.model.OpenToOptions
import com.example.data.model.ProfileUpdateRequestDto
import com.example.data.model.SessionConfig
import com.example.data.model.ThemePreference
import com.example.data.model.UserProject
import com.example.data.model.resolveMediaUrl
import com.example.ui.components.AvatarZoomTarget
import com.example.ui.components.EditorialAvatar
import com.example.ui.components.OpenToPill
import com.example.ui.components.ProfileAvatarLightboxDialog
import com.example.ui.components.openExternalUrl
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MainUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileAndDeployScreen(
    session: SessionConfig,
    uiState: MainUiState,
    onSelectThemePreference: (ThemePreference) -> Unit,
    onUploadAvatar: (Uri) -> Unit,
    onUpdateProfile: (ProfileUpdateRequestDto, () -> Unit) -> Unit,
    onAddProject: (title: String, summary: String, techTagsCsv: String, linkUrl: String?, onDone: () -> Unit) -> Unit,
    onDeleteProject: (Int) -> Unit,
    onOpenPost: (FeedPost) -> Unit,
    onSaveAndCheckHealth: (String) -> Unit,
    onSignOut: () -> Unit,
    onCopyFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val canAccessServerSettings = session.canAccessServerSettings
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Showcase & Posts, 1 = Saved, 2 = Server (admin only)
    var showEditProfile by remember { mutableStateOf(false) }
    var showAddProject by remember { mutableStateOf(false) }
    var showAvatarZoom by remember { mutableStateOf(false) }

    LaunchedEffect(canAccessServerSettings) {
        if (!canAccessServerSettings && activeTab > 1) {
            activeTab = 0
        }
    }
    val safeActiveTab = if (!canAccessServerSettings && activeTab > 1) 0 else activeTab

    // Zero-permission Photo Picker for Avatar upload
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadAvatar(uri)
    }

    val launchAvatarPicker = {
        avatarPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Craft Profile Hero Card
            item(key = "craft_profile_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                EditorialAvatar(
                                    name = session.currentName.ifBlank { session.currentUsername },
                                    imageUrl = resolveMediaUrl(session.baseUrl, session.currentProfilePic),
                                    size = 64.dp,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { showAvatarZoom = true }
                                        .testTag("own_avatar_zoom_btn")
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .clickable { launchAvatarPicker() }
                                        .testTag("upload_avatar_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.CameraAlt,
                                            contentDescription = "Change avatar",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = session.currentName.ifBlank { session.currentUsername },
                                        style = MaterialTheme.typography.headlineSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (session.currentIsVerified) {
                                        Spacer(Modifier.width(5.dp))
                                        Icon(
                                            Icons.Filled.Verified,
                                            contentDescription = "Verified",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "@${session.currentUsername}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (session.currentHeadline.isNotBlank()) {
                                    Text(
                                        text = session.currentHeadline,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                            FilledTonalButton(
                                onClick = { showEditProfile = true },
                                modifier = Modifier.testTag("edit_profile_btn")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }
                        }

                        // Profile Completeness Bar
                        val completeness = session.profileCompleteness.coerceIn(0, 100)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Craft Profile Strength", style = MaterialTheme.typography.labelMedium)
                                Text("$completeness%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            }
                            LinearProgressIndicator(
                                progress = { completeness / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // Stats Row
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Text("${session.followersCount} Followers", style = MaterialTheme.typography.labelLarge)
                            Text("${session.followingCount} Following", style = MaterialTheme.typography.labelLarge)
                            Text("${session.postsCount} Posts", style = MaterialTheme.typography.labelLarge)
                        }

                        // Location & Open To
                        if (session.currentLocation.isNotBlank() || session.currentOpenTo.isNotBlank()) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (session.currentLocation.isNotBlank()) {
                                    Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(session.currentLocation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (session.currentOpenTo.isNotBlank()) {
                                    OpenToPill(session.currentOpenTo)
                                }
                            }
                        }

                        if (session.currentBio.isNotBlank()) {
                            Text(session.currentBio, style = MaterialTheme.typography.bodyMedium)
                        }

                        // Links
                        val links = listOfNotNull(
                            session.currentWebsiteUrl.takeIf { it.isNotBlank() }?.let { "Website" to it },
                            session.currentGithubUrl.takeIf { it.isNotBlank() }?.let { "GitHub" to it },
                            session.currentLinkedinUrl.takeIf { it.isNotBlank() }?.let { "LinkedIn" to it }
                        )
                        if (links.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                links.forEach { (label, url) ->
                                    AssistChip(
                                        onClick = { openExternalUrl(context, url) },
                                        leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }

                        // Skills & Niche Hashtags
                        if (session.currentSkills.isNotEmpty() || session.currentPreferredHashtags.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                session.currentSkills.forEach { skill ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Text(skill, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                }
                                session.currentPreferredHashtags.forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                                    ) {
                                        Text("#$tag", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("profile_sign_out_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out & Clear Cache")
                        }
                    }
                }
            }

            // Day / Night / Auto Appearance Control (visible to all users)
            item(key = "appearance_theme_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("appearance_theme_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = stringResource(R.string.appearance_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.appearance_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val modes = listOf(
                            Triple(ThemePreference.LIGHT, stringResource(R.string.theme_mode_day), Icons.Filled.LightMode),
                            Triple(ThemePreference.DARK, stringResource(R.string.theme_mode_night), Icons.Filled.DarkMode),
                            Triple(ThemePreference.SYSTEM, stringResource(R.string.theme_mode_auto), Icons.Filled.BrightnessAuto)
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            modes.forEachIndexed { index, (pref, label, icon) ->
                                SegmentedButton(
                                    selected = session.themePreference == pref,
                                    onClick = { onSelectThemePreference(pref) },
                                    shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                                    icon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("theme_mode_${pref.wireValue}_btn")
                                ) {
                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            // Profile Sub-Tabs (Server tab strictly visible ONLY for server admin)
            item(key = "profile_subtabs") {
                val tabCount = if (canAccessServerSettings) 3 else 2
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = safeActiveTab == 0,
                        onClick = { activeTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, tabCount)
                    ) { Text("Showcase") }
                    SegmentedButton(
                        selected = safeActiveTab == 1,
                        onClick = { activeTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, tabCount)
                    ) { Text("Saved") }
                    if (canAccessServerSettings) {
                        SegmentedButton(
                            selected = safeActiveTab == 2,
                            onClick = { activeTab = 2 },
                            shape = SegmentedButtonDefaults.itemShape(2, tabCount),
                            modifier = Modifier.testTag("profile_server_deploy_tab")
                        ) { Text("Server") }
                    }
                }
            }

            when (safeActiveTab) {
                0 -> {
                    // Showcase Projects Header
                    item(key = "projects_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Showcase Projects (${uiState.myProjects.size})", style = MaterialTheme.typography.titleLarge)
                            FilledTonalButton(
                                onClick = { showAddProject = true },
                                modifier = Modifier.testTag("add_project_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                    }

                    if (uiState.myProjects.isEmpty()) {
                        item(key = "projects_empty") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Showcase shipped apps, libraries, or research links on your Craft Profile.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(uiState.myProjects, key = { "myproj_${it.id}" }) { project ->
                            ShowcaseProjectCard(
                                project = project,
                                onOpenLink = { url -> openExternalUrl(context, url) },
                                onDelete = { onDeleteProject(project.id) }
                            )
                        }
                    }

                    // My Posts
                    item(key = "my_posts_header") {
                        Spacer(Modifier.height(6.dp))
                        Text("My Published Posts (${uiState.myPosts.size})", style = MaterialTheme.typography.titleLarge)
                    }

                    if (uiState.myPosts.isEmpty()) {
                        item(key = "my_posts_empty") {
                            Text(
                                text = "Posts you publish appear here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(uiState.myPosts, key = { "mypost_${it.id}" }) { post ->
                            CompactPostSummaryCard(post = post, onClick = { onOpenPost(post) })
                        }
                    }
                }

                1 -> {
                    if (uiState.bookmarkedPosts.isEmpty()) {
                        item(key = "saved_empty") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No bookmarked posts yet. Tap the bookmark icon on any post in the Feed to save it here.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(18.dp)
                                )
                            }
                        }
                    } else {
                        items(uiState.bookmarkedPosts, key = { "saved_${it.id}" }) { post ->
                            CompactPostSummaryCard(post = post, onClick = { onOpenPost(post) })
                        }
                    }
                }

                2 -> {
                    if (canAccessServerSettings) {
                        item(key = "server_deploy_section") {
                            ServerAndFreeDeploySection(
                                session = session,
                                uiState = uiState,
                                onSaveAndCheckHealth = onSaveAndCheckHealth,
                                onSignOut = onSignOut,
                                onCopyFeedback = onCopyFeedback
                            )
                        }
                    }
                }
            }

            item(key = "profile_bottom_pad") { Spacer(Modifier.height(32.dp)) }
        }
    }

    if (showAvatarZoom) {
        ProfileAvatarLightboxDialog(
            avatar = AvatarZoomTarget(
                name = session.currentName.ifBlank { session.currentUsername },
                username = session.currentUsername,
                headline = session.currentHeadline.takeIf { it.isNotBlank() },
                imageUrl = resolveMediaUrl(session.baseUrl, session.currentProfilePic),
                isOwnAccount = true
            ),
            onDismiss = { showAvatarZoom = false },
            onChangePhoto = { launchAvatarPicker() }
        )
    }

    if (showEditProfile) {
        EditCraftProfileDialog(
            session = session,
            isSaving = uiState.isUpdatingProfile,
            onDismiss = { showEditProfile = false },
            onSave = { req -> onUpdateProfile(req) { showEditProfile = false } }
        )
    }

    if (showAddProject) {
        AddProjectDialog(
            onDismiss = { showAddProject = false },
            onAdd = { title, summary, tags, link ->
                onAddProject(title, summary, tags, link) { showAddProject = false }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShowcaseProjectCard(
    project: UserProject,
    onOpenLink: (String) -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(project.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Row {
                    if (!project.linkUrl.isNullOrBlank()) {
                        IconButton(onClick = { onOpenLink(project.linkUrl) }) {
                            Icon(Icons.Filled.OpenInNew, contentDescription = "Open project link", modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete project", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Text(project.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (project.techTags.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    project.techTags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Text(tag, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPostSummaryCard(
    post: FeedPost,
    onClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(post.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(post.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                text = "@${post.authorUsername} · ${post.likesCount} likes · ${post.commentsCount} comments",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun ServerAndFreeDeploySection(
    session: SessionConfig,
    uiState: MainUiState,
    onSaveAndCheckHealth: (String) -> Unit,
    onSignOut: () -> Unit,
    onCopyFeedback: (String) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var urlInput by remember(session.baseUrl) { mutableStateOf(session.baseUrl) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Server Health & URL Card
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("FastAPI Backend Connection", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Server Base URL") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = { urlInput = SessionConfig.DEFAULT_BASE_URL }, label = { Text("Render Prod") })
                    AssistChip(onClick = { urlInput = SessionConfig.EMULATOR_BASE_URL }, label = { Text("Emulator :8000") })
                }
                Button(
                    onClick = { onSaveAndCheckHealth(urlInput) },
                    enabled = urlInput.isNotBlank() && !uiState.isPingingServer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (uiState.isPingingServer) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Save & Check /health")
                }

                uiState.lastHealthCheck?.let { health ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (health.reachable) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (health.reachable) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = if (health.reachable) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (health.reachable) "Online (${health.latencyMs} ms) · ${health.statusText}" else (health.errorDetail ?: "Unreachable"),
                                    style = MaterialTheme.typography.labelMedium
                                )
                                if (health.reachable) {
                                    Text(
                                        text = "Firebase: ${if (health.firebaseEnabled) "Enabled" else "Off"} · Cloudinary: ${if (health.cloudinaryEnabled) "Enabled" else "Off"}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sign_out_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign Out & Clear Cache")
                }
            }
        }

        // Free Deployment Guide Card
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Image(
                    painter = painterResource(id = R.drawable.img_deploy_cloud_banner_1797100492860),
                    contentDescription = stringResource(R.string.cd_deploy_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                )
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Deploy Free ($0/mo): HF Spaces / Render + Neon + Cloudinary", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "• Host FastAPI free on Hugging Face Spaces (Docker, 16 GB RAM free, https://<user>-<space>.hf.space) or Render Free Web Service (Root Directory: API).\n• Database: Neon Serverless Postgres free tier (DATABASE_URL).\n• Media Storage: Cloudinary free tier (CLOUDINARY_URL) for persistent post & chat attachments.\n• Realtime Chat & Push: Drop google-services.json into app/ and set Firebase Admin credentials on your server.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val startCmd = "uvicorn app.main:app --host 0.0.0.0 --port \${PORT:-7860}"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = startCmd,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(startCmd))
                                    onCopyFeedback("Copied Uvicorn start command")
                                }
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy start command", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditCraftProfileDialog(
    session: SessionConfig,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (ProfileUpdateRequestDto) -> Unit
) {
    var name by remember { mutableStateOf(session.currentName) }
    var username by remember { mutableStateOf(session.currentUsername) }
    var headline by remember { mutableStateOf(session.currentHeadline) }
    var bio by remember { mutableStateOf(session.currentBio) }
    var location by remember { mutableStateOf(session.currentLocation) }
    var openTo by remember { mutableStateOf(OpenToOptions.toDisplay(session.currentOpenTo).orEmpty()) }
    var website by remember { mutableStateOf(session.currentWebsiteUrl) }
    var github by remember { mutableStateOf(session.currentGithubUrl) }
    var linkedin by remember { mutableStateOf(session.currentLinkedinUrl) }
    var skillsCsv by remember { mutableStateOf(session.currentSkills.joinToString(", ")) }
    var isPrivate by remember { mutableStateOf(session.currentIsPrivate) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Craft Profile", style = MaterialTheme.typography.headlineSmall) },
        text = {
            LazyColumn(
                modifier = Modifier.height(380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = headline, onValueChange = { headline = it }, label = { Text("Headline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    Text("Open To", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OpenToOptions.all.forEach { option ->
                            FilterChip(
                                selected = openTo == option,
                                onClick = { openTo = if (openTo == option) "" else option },
                                label = { Text(option) }
                            )
                        }
                    }
                }
                item {
                    OutlinedTextField(value = skillsCsv, onValueChange = { skillsCsv = it }, label = { Text("Skills (comma-separated)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = website, onValueChange = { website = it }, label = { Text("Website URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = github, onValueChange = { github = it }, label = { Text("GitHub URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(value = linkedin, onValueChange = { linkedin = it }, label = { Text("LinkedIn URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Private Account", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val skills = skillsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                    onSave(
                        ProfileUpdateRequestDto(
                            name = name.trim(),
                            username = username.trim(),
                            headline = headline.trim(),
                            bio = bio.trim(),
                            location = location.trim(),
                            openTo = openTo.trim().ifBlank { "none" },
                            websiteUrl = website.trim().takeIf { it.isNotBlank() },
                            githubUrl = github.trim().takeIf { it.isNotBlank() },
                            linkedinUrl = linkedin.trim().takeIf { it.isNotBlank() },
                            skills = skills,
                            isPrivate = isPrivate
                        )
                    )
                },
                enabled = !isSaving && username.isNotBlank()
            ) {
                Text(if (isSaving) "Saving…" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddProjectDialog(
    onDismiss: () -> Unit,
    onAdd: (title: String, summary: String, techTagsCsv: String, linkUrl: String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf("") }
    var techTags by remember { mutableStateOf("") }
    var linkUrl by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Showcase Project", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Project Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Summary") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = techTags, onValueChange = { techTags = it }, label = { Text("Tech Tags (comma-separated)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = linkUrl, onValueChange = { linkUrl = it }, label = { Text("Link URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(title, summary, techTags, linkUrl.ifBlank { null }) },
                enabled = title.isNotBlank() && summary.isNotBlank()
            ) { Text("Add Project") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.CircleShape
import com.example.data.model.CreatorProfile
import com.example.data.model.FeedPost
import com.example.data.model.FollowStatus
import com.example.data.model.OpenToOptions
import com.example.data.model.SessionConfig
import com.example.ui.components.AvatarZoomTarget
import com.example.ui.components.EditorialAvatar
import com.example.ui.components.FollowActionButton
import com.example.ui.components.OpenToPill
import com.example.ui.components.ProfileAvatarLightboxDialog
import com.example.ui.components.openExternalUrl
import com.example.ui.viewmodel.MainUiState
import com.example.ui.viewmodel.PeopleFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleScreen(
    session: SessionConfig,
    creators: List<CreatorProfile>,
    uiState: MainUiState,
    onSelectFilter: (PeopleFilter) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectOpenToFilter: (String?) -> Unit,
    onSkillFilterChange: (String) -> Unit,
    onTrendingTagClick: (String) -> Unit,
    onSyncGraph: () -> Unit,
    onFollowOrUnfollow: (CreatorProfile) -> Unit,
    onConnectWithNote: (CreatorProfile, String?) -> Unit,
    onCreatorClick: (CreatorProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    var connectDialogTarget by remember { mutableStateOf<CreatorProfile?>(null) }

    val followingCount = remember(creators) { creators.count { it.followStatus == FollowStatus.FOLLOWING } }
    val followersCount = remember(creators) { creators.count { it.isFollowerOfMe } }

    val displayedCreators = remember(
        creators,
        uiState.peopleFilter,
        uiState.userSearchQuery,
        uiState.searchResults,
        uiState.suggestedBuilders,
        session.currentUserId
    ) {
        if (uiState.userSearchQuery.isNotBlank()) {
            uiState.searchResults.filter { it.id != session.currentUserId }
        } else {
            val cachedOthers = creators.filter { it.id != session.currentUserId && !it.isBlocked }
            when (uiState.peopleFilter) {
                PeopleFilter.DISCOVER -> {
                    val suggested = uiState.suggestedBuilders.filter { it.id != session.currentUserId && !it.isBlocked }
                    if (suggested.isNotEmpty()) suggested else cachedOthers
                }
                PeopleFilter.FOLLOWING -> cachedOthers.filter {
                    it.followStatus == FollowStatus.FOLLOWING || it.followStatus == FollowStatus.REQUESTED
                }
                PeopleFilter.FOLLOWERS -> cachedOthers.filter { it.isFollowerOfMe }
            }
        }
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "people_header") {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = "Network", style = MaterialTheme.typography.displaySmall)
                            Text(
                                text = "$followingCount following · $followersCount followers · Discover builders",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onSyncGraph,
                            modifier = Modifier.testTag("sync_network_btn")
                        ) {
                            Icon(imageVector = Icons.Filled.Sync, contentDescription = "Sync network")
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Search Bar
                    OutlinedTextField(
                        value = uiState.userSearchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search builders by @username or name…") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.isSearchingUsers) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else if (uiState.userSearchQuery.isNotBlank()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("people_search_input")
                    )
                }
            }

            // Trending Hashtags Strip
            if (uiState.trendingTags.isNotEmpty() && uiState.userSearchQuery.isBlank()) {
                item(key = "trending_hashtags") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Trending Topics",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(uiState.trendingTags) { trending ->
                                AssistChip(
                                    onClick = { onTrendingTagClick(trending.tag) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Tag,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            if (trending.count > 0) "${trending.tag} (${trending.count})" else trending.tag
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Segmented Tabs + OpenTo & Skill Filters
            if (uiState.userSearchQuery.isBlank()) {
                item(key = "people_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SingleChoiceSegmentedButtonRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("people_filter_segmented")
                        ) {
                            SegmentedButton(
                                selected = uiState.peopleFilter == PeopleFilter.DISCOVER,
                                onClick = { onSelectFilter(PeopleFilter.DISCOVER) },
                                shape = SegmentedButtonDefaults.itemShape(0, 3)
                            ) { Text("Discover") }
                            SegmentedButton(
                                selected = uiState.peopleFilter == PeopleFilter.FOLLOWING,
                                onClick = { onSelectFilter(PeopleFilter.FOLLOWING) },
                                shape = SegmentedButtonDefaults.itemShape(1, 3)
                            ) { Text("Following") }
                            SegmentedButton(
                                selected = uiState.peopleFilter == PeopleFilter.FOLLOWERS,
                                onClick = { onSelectFilter(PeopleFilter.FOLLOWERS) },
                                shape = SegmentedButtonDefaults.itemShape(2, 3)
                            ) { Text("Followers") }
                        }

                        if (uiState.peopleFilter == PeopleFilter.DISCOVER) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(OpenToOptions.all) { option ->
                                    FilterChip(
                                        selected = uiState.exploreOpenToFilter == option,
                                        onClick = { onSelectOpenToFilter(option) },
                                        label = { Text(option) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = uiState.exploreSkillFilter,
                                onValueChange = onSkillFilterChange,
                                placeholder = { Text("Filter builders by skill (e.g. Kotlin, FastAPI)…") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                trailingIcon = {
                                    if (uiState.exploreSkillFilter.isNotBlank()) {
                                        IconButton(onClick = { onSkillFilterChange("") }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear skill")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            if (displayedCreators.isEmpty()) {
                item(key = "people_empty") {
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
                                text = if (uiState.userSearchQuery.isNotBlank()) {
                                    "No builders matching \"${uiState.userSearchQuery}\""
                                } else {
                                    "No builders in this view yet"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Try adjusting filters or search by @username above.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(displayedCreators, key = { it.id }) { creator ->
                    BuilderNetworkCard(
                        creator = creator,
                        isLoading = creator.id in uiState.followInFlightIds,
                        onClick = { onCreatorClick(creator) },
                        onFollowToggle = { onFollowOrUnfollow(creator) },
                        onConnectClick = { connectDialogTarget = creator }
                    )
                }
            }

            item(key = "people_bottom_pad") { Spacer(Modifier.height(24.dp)) }
        }
    }

    connectDialogTarget?.let { target ->
        ConnectIntroNoteDialog(
            creator = target,
            onDismiss = { connectDialogTarget = null },
            onSend = { note ->
                onConnectWithNote(target, note)
                connectDialogTarget = null
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuilderNetworkCard(
    creator: CreatorProfile,
    isLoading: Boolean,
    onClick: () -> Unit,
    onFollowToggle: () -> Unit,
    onConnectClick: () -> Unit
) {
    var showAvatarZoom by remember { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("creator_card_${creator.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorialAvatar(
                    name = creator.name,
                    imageUrl = creator.profilePic,
                    size = 48.dp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { showAvatarZoom = true }
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = creator.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (creator.isVerified) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Filled.Verified,
                                contentDescription = "Verified",
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (creator.isPrivate) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Filled.Lock,
                                contentDescription = "Private",
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!creator.headline.isNullOrBlank()) {
                        Text(
                            text = creator.headline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = buildString {
                            append("@${creator.username}")
                            if (!creator.location.isNullOrBlank()) append(" · ${creator.location}")
                            if (creator.isFollowerOfMe) append(" · Follows you")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!creator.openTo.isNullOrBlank() || creator.skills.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!creator.openTo.isNullOrBlank()) {
                        OpenToPill(creator.openTo)
                    }
                    creator.skills.take(4).forEach { skill ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Text(
                                text = skill,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FollowActionButton(
                    status = creator.followStatus,
                    isLoading = isLoading,
                    onClick = onFollowToggle,
                    modifier = Modifier.weight(1f),
                    testTagName = "people_follow_btn_${creator.id}"
                )
                if (creator.followStatus == FollowStatus.NOT_FOLLOWING) {
                    OutlinedButton(
                        onClick = onConnectClick,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("people_connect_btn_${creator.id}")
                    ) {
                        Icon(Icons.Filled.Handshake, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Connect + Note", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }

    if (showAvatarZoom) {
        ProfileAvatarLightboxDialog(
            avatar = AvatarZoomTarget(
                name = creator.name,
                username = creator.username,
                headline = creator.headline,
                imageUrl = creator.profilePic,
                isOwnAccount = false
            ),
            onDismiss = { showAvatarZoom = false }
        )
    }
}

@Composable
private fun ConnectIntroNoteDialog(
    creator: CreatorProfile,
    onDismiss: () -> Unit,
    onSend: (String?) -> Unit
) {
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect with ${creator.name}", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Add a short personal intro note for @${creator.username} (sent with kind=\"connect\").",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Intro note (optional)") },
                    placeholder = { Text("Loved your FastAPI showcase — would love to connect!") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSend(note.ifBlank { null }) }) {
                Text("Send Connect")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreatorProfileBottomSheet(
    creator: CreatorProfile,
    creatorPosts: List<FeedPost>,
    isOwnAccount: Boolean,
    isFollowLoading: Boolean,
    onDismiss: () -> Unit,
    onToggleFollow: () -> Unit,
    onToggleBlock: () -> Unit,
    onMessageCreator: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAvatarZoom by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentPadding = PaddingValues(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "creator_sheet_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EditorialAvatar(
                            name = creator.name,
                            imageUrl = creator.profilePic,
                            size = 60.dp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showAvatarZoom = true }
                                .testTag("creator_sheet_avatar")
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(creator.name, style = MaterialTheme.typography.headlineSmall)
                                if (creator.isVerified) {
                                    Spacer(Modifier.width(5.dp))
                                    Icon(
                                        Icons.Filled.Verified,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text("@${creator.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!creator.headline.isNullOrBlank()) {
                                Text(creator.headline, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("${creator.followersCount} Followers", style = MaterialTheme.typography.labelLarge)
                        Text("${creator.followingCount} Following", style = MaterialTheme.typography.labelLarge)
                        Text("${creator.postsCount} Posts", style = MaterialTheme.typography.labelLarge)
                    }

                    if (!creator.location.isNullOrBlank() || !creator.openTo.isNullOrBlank()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!creator.location.isNullOrBlank()) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(creator.location, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!creator.openTo.isNullOrBlank()) {
                                OpenToPill(creator.openTo)
                            }
                        }
                    }

                    if (!creator.bio.isNullOrBlank()) {
                        Text(creator.bio, style = MaterialTheme.typography.bodyMedium)
                    }

                    if (creator.skills.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            creator.skills.forEach { skill ->
                                AssistChip(onClick = {}, label = { Text(skill) })
                            }
                        }
                    }

                    if (!isOwnAccount) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FollowActionButton(
                                status = creator.followStatus,
                                isLoading = isFollowLoading,
                                onClick = onToggleFollow,
                                modifier = Modifier.weight(1f),
                                testTagName = "profile_sheet_follow_btn"
                            )
                            OutlinedButton(
                                onClick = onMessageCreator,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Message")
                            }
                            IconButton(onClick = onToggleBlock) {
                                Icon(
                                    Icons.Filled.Block,
                                    contentDescription = if (creator.isBlocked) "Unblock" else "Block",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    // Links
                    val links = listOfNotNull(
                        creator.websiteUrl?.takeIf { it.isNotBlank() }?.let { "Website" to it },
                        creator.githubUrl?.takeIf { it.isNotBlank() }?.let { "GitHub" to it },
                        creator.linkedinUrl?.takeIf { it.isNotBlank() }?.let { "LinkedIn" to it }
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
                }
            }

            if (creator.projects.isNotEmpty()) {
                item(key = "creator_projects_title") {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))
                    Text("Showcase Projects", style = MaterialTheme.typography.titleMedium)
                }
                items(creator.projects, key = { "proj_${it.id}" }) { proj ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(proj.title, style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(proj.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            item(key = "creator_posts_title") {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(8.dp))
                Text("Recent Posts (${creatorPosts.size})", style = MaterialTheme.typography.titleMedium)
            }

            if (creatorPosts.isEmpty()) {
                item(key = "creator_posts_empty") {
                    Text(
                        text = "No public posts available yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(creatorPosts, key = { "cpost_${it.id}" }) { post ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(post.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(3.dp))
                            Text(post.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }

    if (showAvatarZoom) {
        ProfileAvatarLightboxDialog(
            avatar = AvatarZoomTarget(
                name = creator.name,
                username = creator.username,
                headline = creator.headline,
                imageUrl = creator.profilePic,
                isOwnAccount = isOwnAccount
            ),
            onDismiss = { showAvatarZoom = false }
        )
    }
}

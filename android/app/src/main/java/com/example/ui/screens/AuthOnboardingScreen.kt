package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.OpenToOptions
import com.example.data.model.SessionConfig
import com.example.data.model.SignupRequestDto
import com.example.data.model.SuggestedNicheTags
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.MainUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AuthOnboardingScreen(
    session: SessionConfig,
    uiState: MainUiState,
    isDarkTheme: Boolean,
    onToggleDayNight: () -> Unit,
    onSaveAndCheckHealth: (String) -> Unit,
    onLogin: (baseUrl: String, usernameOrEmail: String, password: String) -> Unit,
    onSignup: (baseUrl: String, request: SignupRequestDto) -> Unit,
    modifier: Modifier = Modifier
) {
    var baseUrl by remember { mutableStateOf(session.baseUrl.ifBlank { SessionConfig.DEFAULT_BASE_URL }) }
    LaunchedEffect(session.baseUrl) {
        if (session.baseUrl.isNotBlank()) baseUrl = session.baseUrl
    }

    var showServerDialog by remember { mutableStateOf(false) }
    var isSignupMode by remember { mutableStateOf(false) }
    var signupStep by remember { mutableIntStateOf(1) }

    // Step 1 fields
    var usernameOrEmail by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    // Step 2 craft onboarding fields
    var headline by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var selectedOpenTo by remember { mutableStateOf<String?>(OpenToOptions.all.first()) }
    var skillsCsv by remember { mutableStateOf("") }
    var selectedHashtags by remember { mutableStateOf(setOf("android", "fastapi")) }
    var isPrivate by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Branded Header (server URL config hidden behind subtle long-press on BlogIn title)
            item(key = "auth_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .combinedClickable(
                                onClick = {},
                                onLongClick = { showServerDialog = true }
                            )
                            .testTag("auth_brand_title")
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_blogin_brand_mark),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Column {
                            Text(
                                text = "BlogIn",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = stringResource(R.string.feed_masthead_subtitle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleDayNight,
                        modifier = Modifier.testTag("auth_theme_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = stringResource(R.string.cd_toggle_theme)
                        )
                    }
                }
            }

            // Editorial Banner
            item(key = "editorial_hero") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Image(
                            painter = painterResource(id = R.drawable.img_editorial_connect_hero_1797100493586),
                            contentDescription = stringResource(R.string.cd_connect_hero),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(21f / 9f)
                        )
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Niche Craft & Community Network",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Share deep build logs, showcase projects, connect with fellow engineers, and chat in real time on your FastAPI + Postgres + Firebase stack.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Auth Card
            item(key = "auth_card") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SegmentedButton(
                                selected = !isSignupMode,
                                onClick = {
                                    isSignupMode = false
                                    signupStep = 1
                                },
                                shape = SegmentedButtonDefaults.itemShape(0, 2),
                                modifier = Modifier.testTag("mode_signin_btn")
                            ) {
                                Text("Sign In")
                            }
                            SegmentedButton(
                                selected = isSignupMode,
                                onClick = { isSignupMode = true },
                                shape = SegmentedButtonDefaults.itemShape(1, 2),
                                modifier = Modifier.testTag("mode_signup_btn")
                            ) {
                                Text("Create Account")
                            }
                        }

                        if (!isSignupMode) {
                            // Sign In
                            OutlinedTextField(
                                value = usernameOrEmail,
                                onValueChange = { usernameOrEmail = it },
                                label = { Text("Username or Email") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_username_input")
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Password") },
                                singleLine = true,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = "Toggle password"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_password_input")
                            )

                            AuthErrorBox(uiState.authError)

                            Button(
                                onClick = { onLogin(baseUrl, usernameOrEmail, password) },
                                enabled = !uiState.isAuthenticating && usernameOrEmail.isNotBlank() && password.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_submit_btn")
                            ) {
                                if (uiState.isAuthenticating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Text("Sign In")
                            }
                        } else if (signupStep == 1) {
                            // 2-Step Sign Up: Step 1 (Credentials)
                            Text(
                                text = "Step 1 of 2 · Account Credentials",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            OutlinedTextField(
                                value = usernameOrEmail,
                                onValueChange = { usernameOrEmail = it },
                                label = { Text("Username (e.g. craft_builder)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = { displayName = it },
                                label = { Text("Full / Display Name") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = email,
                                onValueChange = { email = it },
                                label = { Text("Email Address") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("Password (min 6 chars)") },
                                singleLine = true,
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = "Toggle password"
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            AuthErrorBox(uiState.authError)

                            Button(
                                onClick = { signupStep = 2 },
                                enabled = usernameOrEmail.isNotBlank() && displayName.isNotBlank() && email.contains("@") && password.length >= 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("signup_next_step_btn")
                            ) {
                                Text("Next: Craft Profile")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        } else {
                            // 2-Step Sign Up: Step 2 (Niche Craft Profile)
                            Text(
                                text = "Step 2 of 2 · Craft Profile & Niche Interests",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            OutlinedTextField(
                                value = headline,
                                onValueChange = { headline = it },
                                label = { Text("Headline (e.g. Android & FastAPI Engineer)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = location,
                                onValueChange = { location = it },
                                label = { Text("Location (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = skillsCsv,
                                onValueChange = { skillsCsv = it },
                                label = { Text("Skills (comma-separated, e.g. Kotlin, Compose, Python)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text("Open To", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OpenToOptions.all.forEach { option ->
                                    FilterChip(
                                        selected = selectedOpenTo == option,
                                        onClick = { selectedOpenTo = if (selectedOpenTo == option) null else option },
                                        label = { Text(option) }
                                    )
                                }
                            }

                            Text("Niche Hashtags (for your For You feed)", style = MaterialTheme.typography.labelLarge)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                SuggestedNicheTags.all.forEach { tag ->
                                    val chosen = tag in selectedHashtags
                                    FilterChip(
                                        selected = chosen,
                                        onClick = {
                                            selectedHashtags = if (chosen) selectedHashtags - tag else selectedHashtags + tag
                                        },
                                        label = { Text("#$tag") }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Private account (approve followers)", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = isPrivate, onCheckedChange = { isPrivate = it })
                            }

                            AuthErrorBox(uiState.authError)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { signupStep = 1 },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Back")
                                }
                                Button(
                                    onClick = {
                                        val skills = skillsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
                                        onSignup(
                                            baseUrl,
                                            SignupRequestDto(
                                                username = usernameOrEmail.trim(),
                                                name = displayName.trim(),
                                                email = email.trim(),
                                                password = password,
                                                isPrivate = isPrivate,
                                                preferredHashtags = selectedHashtags.toList(),
                                                headline = headline.trim().takeIf { it.isNotBlank() },
                                                location = location.trim().takeIf { it.isNotBlank() },
                                                openTo = selectedOpenTo,
                                                skills = skills
                                            )
                                        )
                                    },
                                    enabled = !uiState.isAuthenticating,
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .testTag("signup_complete_btn")
                                ) {
                                    if (uiState.isAuthenticating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text("Join BlogIn")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showServerDialog) {
        ServerConfigDialog(
            currentUrl = baseUrl,
            uiState = uiState,
            onDismiss = { showServerDialog = false },
            onSaveAndCheck = { newUrl ->
                baseUrl = newUrl
                onSaveAndCheckHealth(newUrl)
            }
        )
    }
}

@Composable
private fun AuthErrorBox(error: String?) {
    if (error.isNullOrBlank()) return
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(10.dp)
        )
    }
}

@Composable
fun ServerConfigDialog(
    currentUrl: String,
    uiState: MainUiState,
    onDismiss: () -> Unit,
    onSaveAndCheck: (String) -> Unit
) {
    var urlInput by remember { mutableStateOf(currentUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("FastAPI Server URL", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Point to your local emulator FastAPI or deployed Hugging Face Space / Render HTTPS backend.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text("Base URL") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_server_url_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(
                        onClick = { urlInput = SessionConfig.DEFAULT_BASE_URL },
                        label = { Text("Render Prod") }
                    )
                    AssistChip(
                        onClick = { urlInput = SessionConfig.EMULATOR_BASE_URL },
                        label = { Text("Emulator :8000") }
                    )
                }

                uiState.lastHealthCheck?.let { health ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (health.reachable) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (health.reachable) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                                contentDescription = null,
                                tint = if (health.reachable) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (health.reachable) {
                                        "Status: ${health.statusText} (${health.latencyMs} ms)"
                                    } else {
                                        health.errorDetail ?: "Unreachable"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (health.reachable) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                )
                                if (health.reachable) {
                                    Text(
                                        text = "Firebase: ${if (health.firebaseEnabled) "ON" else "OFF"} · Cloudinary: ${if (health.cloudinaryEnabled) "ON" else "OFF"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSaveAndCheck(urlInput) },
                enabled = urlInput.isNotBlank() && !uiState.isPingingServer,
                modifier = Modifier.testTag("dialog_check_health_btn")
            ) {
                if (uiState.isPingingServer) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                } else {
                    Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text("Check /health")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

package com.example.ui.screens

import android.content.Intent
import android.net.Uri

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.MediaUtils
import com.example.core.VoiceGreetingManager
import com.example.data.model.Post
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.signOutUser
import com.example.ui.MainViewModel
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.components.UserAvatar
import com.example.ui.theme.SoftLoveBackground
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveLightPink
import com.example.ui.theme.SoftLoveSecondaryText
import kotlinx.coroutines.launch

@Composable
fun EditProfileScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var fullName by remember { mutableStateOf(me.fullName) }
    var username by remember { mutableStateOf(me.username) }
    var gender by remember { mutableStateOf(me.gender) }
    var bio by remember { mutableStateOf(me.bio) }
    var maritalStatus by remember { mutableStateOf(me.maritalStatus) }
    var location by remember { mutableStateOf(me.location) }
    var dob by remember { mutableStateOf(me.dateOfBirth) }
    var photoUrl by remember { mutableStateOf(me.photoUrl) }
    var saving by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                MediaUtils.compressUriToDataUri(context, uri, maxDimension = 320, quality = 70)
                    .onSuccess { photoUrl = it }
                    .onFailure { viewModel.showToast("Could not load photo.") }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Surface(color = Color.White, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SoftLoveDarkText)
                }
                Text("Edit Profile", style = MaterialTheme.typography.headlineMedium, color = SoftLoveDarkText)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            UserAvatar(
                name = fullName,
                photoUrl = photoUrl,
                size = 96.dp,
                modifier = Modifier.clickable {
                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            )
            TextButton(
                onClick = {
                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
            ) {
                Text("Change Profile Photo", color = SoftLoveDeepPink, fontWeight = FontWeight.SemiBold)
            }

            val colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedBorderColor = SoftLoveDeepPink,
                unfocusedBorderColor = SoftLoveBorder
            )

            OutlinedTextField(value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, singleLine = true, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = username, onValueChange = { username = it.lowercase().replace(" ", "") }, label = { Text("Username") }, singleLine = true, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Boy", "Girl").forEach { option ->
                    FilterChip(
                        selected = gender == option,
                        onClick = { gender = option },
                        label = { Text(option) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SoftLoveLightPink, selectedLabelColor = SoftLoveDeepPink)
                    )
                }
            }

            OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, maxLines = 3, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = maritalStatus, onValueChange = { maritalStatus = it }, label = { Text("Marital Status") }, singleLine = true, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location (optional)") }, singleLine = true, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = dob, onValueChange = { dob = it }, label = { Text("Date of Birth (optional)") }, singleLine = true, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())

            Spacer(modifier = Modifier.height(6.dp))
            PrimaryGradientButton(
                text = if (saving) "Saving..." else "Save Changes",
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    saving = true
                    scope.launch {
                        val res = viewModel.socialRepo.completeInitialProfile(
                            fullName = fullName,
                            username = username,
                            gender = gender,
                            bio = bio,
                            location = location,
                            maritalStatus = maritalStatus,
                            dateOfBirth = dob,
                            photoUrl = photoUrl
                        )
                        saving = false
                        res.onSuccess {
                            viewModel.showToast("Profile updated!")
                            onBack()
                        }.onFailure {
                            viewModel.showToast(it.localizedMessage ?: "Failed to update profile.")
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    onBack: () -> Unit,
    onLoggedOut: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val feedState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val savedPostIds by viewModel.savedPostIdsState.collectAsStateWithLifecycle()
    val likedPostIds by viewModel.likedPostIdsState.collectAsStateWithLifecycle()
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val friendIds = viewModel.friendUidsFrom(friendships)
    val availablePosts = (feedState as? UiState.Success)?.data.orEmpty().filter {
        it.authorId == me.userId || it.audience == "public" || (it.audience == "friends" && it.authorId in friendIds)
    }
    val savedPosts = availablePosts.filter { it.id in savedPostIds }
    val likedPosts = availablePosts.filter { it.id in likedPostIds }

    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showSavedPosts by remember { mutableStateOf(false) }
    var showLikedPosts by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Surface(color = Color.White, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SoftLoveDarkText)
                }
                Text("Settings", style = MaterialTheme.typography.headlineMedium, color = SoftLoveDarkText)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsCard("App Updates") {
                Text(
                    "Open the latest signed Android build. Download its APK artifact and install it over this app; your account and cloud data stay on Firebase.",
                    color = SoftLoveSecondaryText,
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(
                    onClick = {
                        val updateIntent = Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://github.com/sharmabalkishan/for-you-app/actions/workflows/android-apk.yml")
                        )
                        context.startActivity(updateIntent)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Open latest update build", color = SoftLoveDeepPink)
                }
                Text(
                    "Updates are signed with the same certificate as the recent APK you provided. Install over the existing app; do not uninstall it. If Android reports a signature conflict, cancel the install and keep your current app.",
                    color = SoftLoveSecondaryText,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            SettingsCard("Your Posts") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSavedPosts = true }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Saved Posts", color = SoftLoveDarkText, fontWeight = FontWeight.Medium)
                        Text("Posts and Shayari you bookmarked", color = SoftLoveSecondaryText, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(savedPostIds.size.toString(), color = SoftLoveDeepPink, fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(color = SoftLoveBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLikedPosts = true }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Liked Posts", color = SoftLoveDarkText, fontWeight = FontWeight.Medium)
                        Text("Posts you have liked", color = SoftLoveSecondaryText, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(likedPostIds.size.toString(), color = SoftLoveDeepPink, fontWeight = FontWeight.SemiBold)
                }
            }

            SettingsCard("Voice Preferences") {
                SettingToggleRow(
                    title = "App Opening Greeting",
                    subtitle = "Personalized greeting preference on launch",
                    checked = me.voiceOpenEnabled,
                    onCheckedChange = { scope.launch { viewModel.socialRepo.updatePreferences(voiceOpenEnabled = it) } }
                )
                HorizontalDivider(color = SoftLoveBorder)
                SettingToggleRow(
                    title = "Post Tap Audio",
                    subtitle = "Uses your gender (${me.gender} → ${if (me.gender == "Boy") "female" else "male"} Indian voice)",
                    checked = me.voicePostTapEnabled,
                    onCheckedChange = { scope.launch { viewModel.socialRepo.updatePreferences(voicePostTapEnabled = it) } }
                )
                HorizontalDivider(color = SoftLoveBorder)
                SettingToggleRow(
                    title = "Morning / Night Greetings (IST)",
                    subtitle = "Daily 9:00 AM & 9:00 PM voice wishes • ${VoiceGreetingManager.formatSlotBadge()}",
                    checked = me.voiceScheduleEnabled,
                    onCheckedChange = { scope.launch { viewModel.socialRepo.updatePreferences(voiceScheduleEnabled = it) } }
                )
                HorizontalDivider(color = SoftLoveBorder)
                SettingToggleRow(
                    title = "Mute All Voice Greetings",
                    subtitle = "Silences automatic greetings without turning schedules off",
                    checked = me.voiceMuted,
                    onCheckedChange = { scope.launch { viewModel.socialRepo.updatePreferences(voiceMuted = it) } }
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        val slot = VoiceGreetingManager.currentIstSlot()?.second ?: "morning"
                        val phrase = VoiceGreetingManager.scheduledGreetingText(me.gender, slot)
                        viewModel.voiceManager.speakText(phrase, me.gender)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Preview Daily Wish", color = SoftLoveDeepPink)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val msg = VoiceGreetingManager.scheduledGreetingText(me.gender, "morning")
                            viewModel.voiceManager.speakText(msg, me.gender)
                            viewModel.showToast(msg)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Morning", color = SoftLoveDeepPink)
                    }
                    OutlinedButton(
                        onClick = {
                            val msg = VoiceGreetingManager.scheduledGreetingText(me.gender, "night")
                            viewModel.voiceManager.speakText(msg, me.gender)
                            viewModel.showToast(msg)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Night", color = SoftLoveDeepPink)
                    }
                }
            }

            SettingsCard("Privacy & Notifications") {
                SettingToggleRow(
                    title = "Private Profile",
                    subtitle = "Restrict profile discovery details",
                    checked = me.privateProfile,
                    onCheckedChange = { scope.launch { viewModel.socialRepo.updatePreferences(privateProfile = it) } }
                )
                HorizontalDivider(color = SoftLoveBorder)
                SettingToggleRow(
                    title = "Show Online Status",
                    subtitle = "Let friends see when you are online in chat",
                    checked = me.showOnline,
                    onCheckedChange = { scope.launch { viewModel.socialRepo.updatePreferences(showOnline = it) } }
                )
                HorizontalDivider(color = SoftLoveBorder)
                SettingToggleRow(
                    title = "Show Last Seen",
                    subtitle = "Share your last active time when offline",
                    checked = me.showLastSeen,
                    onCheckedChange = { scope.launch { viewModel.socialRepo.updatePreferences(showLastSeen = it) } }
                )
                HorizontalDivider(color = SoftLoveBorder)
                SettingToggleRow(
                    title = "Show Read Receipts",
                    subtitle = "Send blue double ticks when you read messages",
                    checked = me.showReadReceipts,
                    onCheckedChange = { scope.launch { viewModel.socialRepo.updatePreferences(showReadReceipts = it) } }
                )
                HorizontalDivider(color = SoftLoveBorder)
                SettingToggleRow(
                    title = "Notifications",
                    subtitle = "Likes, comments, messages & friend requests",
                    checked = me.notificationsEnabled,
                    onCheckedChange = { scope.launch { viewModel.socialRepo.updatePreferences(notificationsEnabled = it) } }
                )
            }

            SettingsCard("Backend & Notifications Status") {
                Text(
                    text = "Real-time 1:1 chat, typing indicators, read receipts, partner games, and Shayari posts run directly on Cloud Firestore with Firebase Authentication. FCM token registration is active; enable Firebase Storage (for large videos) and Cloud Functions (for background push delivery) in Firebase Console if needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftLoveSecondaryText
                )
            }

            if (blockedUsers.isNotEmpty()) {
                SettingsCard("Blocked Users (${blockedUsers.size})") {
                    blockedUsers.forEach { b ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(b.blockedName.ifBlank { b.blockedUid }, modifier = Modifier.weight(1f), color = SoftLoveDarkText)
                            TextButton(onClick = { scope.launch { viewModel.socialRepo.unblockUser(b.blockedUid) } }) {
                                Text("Unblock", color = SoftLoveDeepPink)
                            }
                        }
                    }
                }
            }

            SettingsCard("More") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showHelp = true }
                        .padding(vertical = 10.dp)
                ) { Text("Help and Support", color = SoftLoveDarkText, fontWeight = FontWeight.Medium) }
                HorizontalDivider(color = SoftLoveBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAbout = true }
                        .padding(vertical = 10.dp)
                ) { Text("About For You", color = SoftLoveDarkText, fontWeight = FontWeight.Medium) }
            }

            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = { showLogoutConfirm = true },
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SoftLoveDeepPink),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("logout_button")
            ) {
                Text("Logout", color = SoftLoveDeepPink, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            containerColor = Color.White,
            title = { Text("Logout?") },
            text = { Text("Your profile, posts, friends, and AI conversations will remain safely saved.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLogoutConfirm = false
                        signOutUser(credentialManager, scope) { onLoggedOut() }
                    }
                ) { Text("Logout", color = SoftLoveDeepPink) }
            },
            dismissButton = { TextButton(onClick = { showLogoutConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            containerColor = Color.White,
            title = { Text("Help & Support") },
            text = { Text("Need help? Use Report in any post, friend, or chat menu to flag issues. For Indian-accent voice greetings, ensure English (India) speech data is installed in Android Text-to-Speech settings.") },
            confirmButton = { TextButton(onClick = { showHelp = false }) { Text("Got it", color = SoftLoveDeepPink) } }
        )
    }

    if (showSavedPosts) {
        PostCollectionDialog(
            title = "Saved Posts",
            posts = savedPosts,
            emptyMessage = "You have not saved any posts yet.",
            onDismiss = { showSavedPosts = false }
        )
    }

    if (showLikedPosts) {
        PostCollectionDialog(
            title = "Liked Posts",
            posts = likedPosts,
            emptyMessage = "You have not liked any posts yet.",
            onDismiss = { showLikedPosts = false }
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            containerColor = Color.White,
            title = { Text("About FOR YOU") },
            text = { Text("FOR YOU is a Soft Love social networking, friendship, messaging, AI companion (Sanvi & Jordan), and live multiplayer games app.") },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Close", color = SoftLoveDeepPink) } }
        )
    }
}


@Composable
private fun PostCollectionDialog(
    title: String,
    posts: List<Post>,
    emptyMessage: String,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = { Text(title, color = SoftLoveDarkText) },
        text = {
            if (posts.isEmpty()) {
                Text(emptyMessage, color = SoftLoveSecondaryText)
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    items(posts, key = { it.id }) { post ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp)
                        ) {
                            Text(
                                post.caption.ifBlank { "Photo / video post" },
                                color = SoftLoveDarkText,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 4
                            )
                            Text(
                                "${post.likesCount} likes • ${post.commentsCount} comments",
                                color = SoftLoveSecondaryText,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        HorizontalDivider(color = SoftLoveBorder)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = SoftLoveDeepPink)
            }
        }
    )
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        border = BorderStroke(1.dp, SoftLoveBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = SoftLoveDeepPink)
            content()
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SoftLoveDeepPink
            )
        )
    }
}

package com.example.ui.screens

import com.example.ui.theme.AppAppearance

import com.example.ui.screens.stories.StoryArchiveContent
import com.example.ui.screens.stories.StoryAudienceSettingsContent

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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.core.SavedPostPolicy
import com.example.core.SavedPostPhase
import com.example.core.VoiceGreetingManager
import com.example.data.model.Post
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.signOutUser
import com.example.ui.MainViewModel
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.components.UserAvatar
import com.example.ui.theme.AppearanceBackground as SoftLoveBackground
import com.example.ui.theme.AppearanceBorder as SoftLoveBorder
import com.example.ui.theme.AppearanceDarkText as SoftLoveDarkText
import com.example.ui.theme.AppearanceDeepPink as SoftLoveDeepPink
import com.example.ui.theme.AppearanceLightPink as SoftLoveLightPink
import com.example.ui.theme.AppearanceSecondaryText as SoftLoveSecondaryText
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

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
    var links by remember { mutableStateOf(me.links.joinToString("\n")) }
    var whatsapp by remember { mutableStateOf(me.whatsappPhone) }
    var category by remember { mutableStateOf(me.category) }
    val profileRepo=remember(viewModel){com.example.data.repository.ProfileRepository(viewModel.socialRepo.firestoreDb)}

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
        Surface(color = AppAppearance.surfaceFor(Color.White), shadowElevation = 2.dp) {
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

            OutlinedTextField(value=links,onValueChange={links=it},label={Text("Website links (one per line, max 3)")},modifier=Modifier.fillMaxWidth(),maxLines=3,colors=colors)
            OutlinedTextField(value=whatsapp,onValueChange={whatsapp=it.take(80)},label={Text("WhatsApp number or wa.me link")},modifier=Modifier.fillMaxWidth(),singleLine=true,colors=colors)
            Text("Include country code. This number stays private to your account.",style=MaterialTheme.typography.bodySmall,color=SoftLoveSecondaryText)
            OutlinedTextField(value=category,onValueChange={category=it.take(60)},label={Text("Category / account info")},modifier=Modifier.fillMaxWidth(),singleLine=true,colors=colors)
            Spacer(modifier = Modifier.height(6.dp))
            PrimaryGradientButton(
                text = if (saving) "Saving..." else "Save Changes",
                enabled = !saving,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    saving = true
                    scope.launch {
                        val res=profileRepo.edit(me.userId,com.example.data.repository.ProfileEdit(fullName,username,gender,bio,maritalStatus,location,dob,photoUrl,links.lines().map{it.trim()}.filter{it.isNotBlank()},whatsapp,category))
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
    onLoggedOut: () -> Unit,
    onOpenPost:(String)->Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val feedState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val savedRead by viewModel.savedPostReadState.collectAsStateWithLifecycle()
    val savedActions by viewModel.savedPostActions.collectAsStateWithLifecycle()
    val savedRetrying by viewModel.savedRetrying.collectAsStateWithLifecycle()
    val savedPostIds=SavedPostPolicy.displayIds(savedRead,savedActions)
    val savedNeedsRetry=savedActions.values.any{it.phase==SavedPostPhase.RETRY}
    var savedTimedOut by remember(viewModel,me.userId,savedRead.generation){mutableStateOf(false)}
    LaunchedEffect(savedRead.ids,savedRead.generation){
        savedTimedOut=false
        if(savedRead.ids==null){delay(SavedPostPolicy.READ_TIMEOUT_MS);savedTimedOut=true}
    }
    val likedPostIds by viewModel.likedPostIdsState.collectAsStateWithLifecycle()
    val friendIds by viewModel.feedFriendIdsState.collectAsStateWithLifecycle()
    val availablePosts = (feedState as? UiState.Success)?.data.orEmpty().filter {
        com.example.core.PostAccessPolicy.accessible(it, me.userId, friendIds, blockedUsers.map { b -> b.blockedUid }.toSet())
    }
    val savedPosts = availablePosts.filter { it.id in savedPostIds.orEmpty() }
    val likedPosts = availablePosts.filter { it.id in likedPostIds }

    var page by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("")}
    BackHandler{if(page.isNotBlank())page="" else onBack()}
    if(page.isNotBlank()){
        val title=when(page){"saved"->"Saved posts";"liked"->"Liked posts";"archive"->"Story archive";"close_friends"->"Close friends";"muted_stories"->"Muted stories";"clip_storage"->"Video upload storage";"privacy"->"Privacy";"notifications"->"Notifications";"help"->"Help and support";"about"->"About For You";else->"Log out"}
        ProfilePage(title,{page=""}){
            when(page){
                "saved","liked"->{
                    val list=if(page=="saved")savedPosts else likedPosts
                    if(page=="saved"){
                        if(savedRetrying||savedPostIds==null){
                            Text(if(!savedRetrying&&savedTimedOut)"Could not sync saved posts." else "Syncing saved posts…",Modifier.padding(20.dp))
                            if(!savedRetrying&&savedTimedOut)TextButton(onClick=viewModel::retrySavedPosts){Text("Retry")}
                        }else{
                            if(savedNeedsRetry)TextButton(onClick=viewModel::retrySavedPosts){Text("Bookmark update unconfirmed · Retry sync")}
                            when{
                                savedPostIds.isEmpty()->Text("No saved posts yet",Modifier.padding(20.dp))
                                feedState is UiState.Loading->Text("Loading saved media…",Modifier.padding(20.dp))
                                feedState is UiState.Error->{
                                    Text("Could not load saved media.",Modifier.padding(20.dp))
                                    TextButton(onClick=viewModel::retrySocial){Text("Retry")}
                                }
                                list.isEmpty()->Text("Saved posts are deleted or no longer accessible.",Modifier.padding(20.dp))
                                list.size<savedPostIds.size->Text("Some saved posts are unavailable.",Modifier.padding(12.dp))
                                else->Unit
                            }
                        }
                    }else if(list.isEmpty())Text("No posts yet",Modifier.padding(20.dp))
                    if(list.isNotEmpty()&&(page!="saved"||(!savedRetrying&&savedPostIds!=null))){
                        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(columns=androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),contentPadding=androidx.compose.foundation.layout.PaddingValues(6.dp),horizontalArrangement=Arrangement.spacedBy(3.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                            items(list.size){i->ProfileMediaTile(list[i]){onOpenPost(list[i].id)}}
                        }
                    }
                }
                "archive"->StoryArchiveContent(viewModel.storyV2Repo,me.userId)
                "close_friends","muted_stories"->StoryAudienceSettingsContent(viewModel,me.userId,page=="muted_stories")
                "clip_storage"->ManagedVideoStorageContent(viewModel,me.userId)
                "privacy","notifications"->PrivacyNotificationContent(viewModel,me,page=="notifications")
                "help"->Text("Use Report in a post or chat to flag an issue. Voice greeting playback needs English (India) speech data installed in Android settings.",Modifier.padding(20.dp))
                "about"->Text("For You · Social networking and private messaging. Version ${com.example.BuildConfig.VERSION_NAME}.",Modifier.padding(20.dp))
                else->Column(Modifier.padding(20.dp)){Text("Your profile, posts, and chats remain saved.");TextButton(onClick={signOutUser(credentialManager,scope){onLoggedOut()}}){Text("Log out")};TextButton(onClick={page=""}){Text("Cancel")}}
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Surface(color = AppAppearance.surfaceFor(Color.White), shadowElevation = 2.dp) {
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
                Text("Settings & activity", style = MaterialTheme.typography.headlineMedium, color = SoftLoveDarkText)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsCard("App Updates") { AppUpdatePanel() }
            SettingsCard("App theme") { AppThemePanel() }

            SettingsCard("Your Stories") {
                TextButton(onClick={page="archive"},modifier=Modifier.fillMaxWidth()){Text("Story archive")}
                TextButton(onClick={page="close_friends"},modifier=Modifier.fillMaxWidth()){Text("Close friends")}
                TextButton(onClick={page="muted_stories"},modifier=Modifier.fillMaxWidth()){Text("Muted stories")}
            }

            SettingsCard("Your Posts") {
                TextButton(onClick={page="clip_storage"},modifier=Modifier.fillMaxWidth()){Text("Video upload storage")}
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { page="saved" }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Saved Posts", color = SoftLoveDarkText, fontWeight = FontWeight.Medium)
                        Text("Posts and Shayari you bookmarked", color = SoftLoveSecondaryText, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(if(savedRetrying)"—" else savedPostIds?.size?.toString()?:"—", color = SoftLoveDeepPink, fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(color = SoftLoveBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { page="liked" }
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

            SettingsCard("Privacy & notifications") {
                TextButton(onClick = { page = "privacy" }, modifier = Modifier.fillMaxWidth()) { Text("Account privacy & activity status") }
                TextButton(onClick = { page = "notifications" }, modifier = Modifier.fillMaxWidth()) { Text("Notifications & device permissions") }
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
                        .clickable { page="help" }
                        .padding(vertical = 10.dp)
                ) { Text("Help and Support", color = SoftLoveDarkText, fontWeight = FontWeight.Medium) }
                HorizontalDivider(color = SoftLoveBorder)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { page="about" }
                        .padding(vertical = 10.dp)
                ) { Text("About For You", color = SoftLoveDarkText, fontWeight = FontWeight.Medium) }
            }

            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
                onClick = { page="logout" },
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

}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = AppAppearance.surfaceFor(Color.White),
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
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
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
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SoftLoveDeepPink
            )
        )
    }
}

@Composable
private fun PrivacyNotificationContent(viewModel: MainViewModel, me: UserProfile, notificationsPage: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    var pending by remember(me.userId) { mutableStateOf(mapOf<String, Boolean>()) }
    fun deviceEnabled(): Boolean = androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    var allowed by remember { mutableStateOf(deviceEnabled()) }
    var channelEnabled by remember { mutableStateOf(com.example.core.ForYouMessagingService.isMessageChannelEnabled(context)) }
    var fullScreenCalls by remember { mutableStateOf(com.example.core.ForYouMessagingService.canShowFullScreen(context)) }
    var registration by remember(me.userId) { mutableStateOf(com.example.core.ChatPushWork.registrationStatus(context, me.userId)) }
    LaunchedEffect(me.userId, notificationsPage) {
        if (notificationsPage) while (true) {
            registration = com.example.core.ChatPushWork.registrationStatus(context, me.userId)
            kotlinx.coroutines.delay(2_000)
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = deviceEnabled() }
    androidx.compose.runtime.DisposableEffect(lifecycle, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                allowed = deviceEnabled()
                channelEnabled = com.example.core.ForYouMessagingService.isMessageChannelEnabled(context)
                fullScreenCalls = com.example.core.ForYouMessagingService.canShowFullScreen(context)
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    fun update(key: String, value: Boolean, write: suspend () -> Result<Unit>) {
        if (key in pending) return
        pending = pending + (key to value)
        scope.launch {
            try {
                val result = write()
                result.onSuccess {
                    if (key == "notifications")
                        com.example.core.ForYouMessagingService.cacheChatPreference(context, me.userId, value)
                }.onFailure { viewModel.showToast("Couldn't save preference. Please retry.") }
            } finally { pending = pending - key }
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (notificationsPage) {
            SettingToggleRow("Chat push notifications", "Allow message notifications outside the app. Activity remains visible inside For You.",
                pending["notifications"] ?: me.notificationsEnabled,
                { value -> update("notifications",value) { viewModel.socialRepo.updatePreferences(notificationsEnabled=value) } },
                "notifications" !in pending)
            HorizontalDivider()
            SettingToggleRow("New posts from following", "Show recent new posts from accounts you follow in Activity.",
                pending["newPosts"] ?: me.newPostActivityEnabled,
                { value -> update("newPosts",value) { viewModel.socialRepo.updatePreferences(newPostActivityEnabled=value) } },
                "newPosts" !in pending)
            HorizontalDivider()
            Text(if (allowed) "Android notifications: allowed" else "Android notifications: disabled", style = MaterialTheme.typography.titleMedium)
            Text(if (channelEnabled) "Message channel: enabled" else "Message channel: disabled in Android settings")
            Text(registration, style = MaterialTheme.typography.bodyMedium)
            Text(if(fullScreenCalls)"Incoming call full-screen access: allowed" else "Incoming call full-screen access: off (heads-up alert only)")
            if(android.os.Build.VERSION.SDK_INT>=34&&!fullScreenCalls){
                OutlinedButton(onClick={
                    runCatching {
                        context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            android.net.Uri.parse("package:"+context.packageName)))
                    }.onFailure{viewModel.showToast("Open Android Settings → Special app access → Full-screen notifications.")}
                }){Text("Allow full-screen incoming calls")}
            }
            if(android.os.Build.VERSION.SDK_INT>=26){
                OutlinedButton(onClick={
                    com.example.core.ForYouMessagingService.ensureChannels(context)
                    runCatching{
                        context.startActivity(Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,context.packageName)
                            .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID,com.example.core.ForYouMessagingService.CHANNEL_CALLS))
                    }.onFailure{viewModel.showToast("Open Android incoming call notification settings.")}
                }){Text("Incoming call alerts")}
            }
            Text("Sender name and message appear in alerts. Android's lock-screen privacy setting controls sensitive previews.", style=MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                com.example.core.ChatPushWork.enqueueToken(context, me.userId, force = true)
                registration = com.example.core.ChatPushWork.registrationStatus(context, me.userId)
            }) { Text("Retry registration") }
            if (!allowed && android.os.Build.VERSION.SDK_INT >= 33) {
                OutlinedButton(onClick = { permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notifications") }
            }
            OutlinedButton(onClick = {
                runCatching {
                    context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName))
                }.onFailure { viewModel.showToast("Open Android Settings → Apps → For You → Notifications.") }
            }) { Text("Open device notification settings") }
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                OutlinedButton(onClick = {
                    com.example.core.ForYouMessagingService.ensureChannels(context)
                    runCatching {
                        context.startActivity(Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                            .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, com.example.core.ForYouMessagingService.CHANNEL_MESSAGES))
                    }.onFailure { viewModel.showToast("Open For You notification settings.") }
                }) { Text("Message sound & vibration") }
            }
        } else {
            SettingToggleRow("Private profile", "New follows require approval.",
                pending["private"] ?: me.privateProfile, { v -> update("private",v) { viewModel.socialRepo.updatePreferences(privateProfile=v) } }, "private" !in pending)
            HorizontalDivider()
            SettingToggleRow("Show online status", "Show when you are active in chat.",
                pending["online"] ?: me.showOnline, { v -> update("online",v) { viewModel.socialRepo.updatePreferences(showOnline=v) } }, "online" !in pending)
            HorizontalDivider()
            SettingToggleRow("Show last seen", "Share your last active time.",
                pending["lastSeen"] ?: me.showLastSeen, { v -> update("lastSeen",v) { viewModel.socialRepo.updatePreferences(showLastSeen=v) } }, "lastSeen" !in pending)
            HorizontalDivider()
            SettingToggleRow("Show read receipts", "Let people see when messages are read.",
                pending["receipts"] ?: me.showReadReceipts, { v -> update("receipts",v) { viewModel.socialRepo.updatePreferences(showReadReceipts=v) } }, "receipts" !in pending)
        }
    }
}

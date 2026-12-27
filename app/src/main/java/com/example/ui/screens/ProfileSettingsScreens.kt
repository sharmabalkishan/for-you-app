package com.example.ui.screens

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
import androidx.compose.foundation.layout.imePadding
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
import com.example.core.ProfilePhotoPreparer
import com.example.data.repository.ProfileEdit
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val initial = remember(me.userId) {
        ProfileEdit(me.fullName, me.username, me.gender, me.bio, me.maritalStatus,
            me.location, me.dateOfBirth, me.photoUrl, me.links, me.whatsappPhone, me.category)
    }
    var fullName by remember(me.userId) { mutableStateOf(initial.name) }
    var username by remember(me.userId) { mutableStateOf(initial.handle) }
    var gender by remember(me.userId) { mutableStateOf(initial.gender) }
    var bio by remember(me.userId) { mutableStateOf(initial.bio) }
    var maritalStatus by remember(me.userId) { mutableStateOf(initial.marital) }
    var location by remember(me.userId) { mutableStateOf(initial.location) }
    var dob by remember(me.userId) { mutableStateOf(initial.dob) }
    var photoUrl by remember(me.userId) { mutableStateOf(initial.photo) }
    var links by remember(me.userId) { mutableStateOf(initial.links.joinToString("\n")) }
    var whatsapp by remember(me.userId) { mutableStateOf(initial.whatsapp) }
    var category by remember(me.userId) { mutableStateOf(initial.category) }
    var saving by remember { mutableStateOf(false) }
    var preparingPhoto by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val edited = ProfileEdit(fullName,username,gender,bio,maritalStatus,location,dob,photoUrl,
        if (links == initial.links.joinToString("\n")) initial.links else links.lines().map { it.trim() }.filter { it.isNotBlank() },
        whatsapp,category)
    val busy = saving || preparingPhoto
    val leave: () -> Unit = { if (!busy) { if (edited != initial) confirmDiscard = true else onBack() } }
    BackHandler { leave() }
    val profileRepo = remember(viewModel) { com.example.data.repository.ProfileRepository(viewModel.socialRepo.firestoreDb) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            preparingPhoto = true
            error = null
            scope.launch {
                try {
                    photoUrl = ProfilePhotoPreparer.prepare(context, uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SecurityException) {
                    error = "This photo is no longer accessible. Choose it again from your gallery."
                } catch (e: Exception) {
                    error = "Could not prepare this image. Choose another JPG or PNG."
                } finally {
                    preparingPhoto = false
                }
            }
        }
    }
    val choosePhoto: () -> Unit = {
        if (!busy) {
            error = null
            runCatching { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                .onFailure { error = "Your device could not open the photo picker. Try again." }
        }
    }
    if (confirmDiscard) {
        AlertDialog(onDismissRequest = { confirmDiscard = false }, title = { Text("Discard changes?") },
            text = { Text("Your saved profile will stay unchanged.") },
            confirmButton = { TextButton(onClick = onBack) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } })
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
                IconButton(onClick = leave, enabled = !busy) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SoftLoveDarkText)
                }
                Text("Edit Profile", style = MaterialTheme.typography.headlineMedium, color = SoftLoveDarkText)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(color = Color.White, shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, SoftLoveBorder), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    UserAvatar(name = fullName, photoUrl = photoUrl, size = 92.dp,
                        modifier = Modifier.testTag("profile_photo_picker").clickable(enabled = !busy, onClick = choosePhoto))
                    Text(fullName.ifBlank { "Your profile" }, fontWeight = FontWeight.Bold, color = SoftLoveDarkText)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = choosePhoto, enabled = !busy) {
                            Text(if (preparingPhoto) "Preparing photo..." else "Choose photo")
                        }
                        if (photoUrl.isNotBlank()) TextButton(onClick = { photoUrl = "" }, enabled = !busy) { Text("Remove") }
                        if (photoUrl != initial.photo) TextButton(onClick = { photoUrl = initial.photo }, enabled = !busy) { Text("Undo") }
                    }
                    Text("Your photo is only saved when you tap Save Changes.", color = SoftLoveSecondaryText,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            error?.let { msg ->
                Surface(color = Color(0xFFFFE9E8), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().testTag("profile_edit_error")) {
                    Text(msg, Modifier.padding(12.dp), color = Color(0xFF8B293B))
                }
            }
            Text("PUBLIC PROFILE", Modifier.fillMaxWidth(), color = SoftLoveDeepPink, fontWeight = FontWeight.Bold)

            val colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color.White,
                unfocusedContainerColor = Color.White,
                focusedBorderColor = SoftLoveDeepPink,
                unfocusedBorderColor = SoftLoveBorder
            )

            OutlinedTextField(enabled = !busy, value = fullName, onValueChange = { fullName = it }, label = { Text("Full Name") }, singleLine = true, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(enabled = !busy, value = username, onValueChange = { username = it.lowercase().replace(" ", "") }, label = { Text("Username") }, singleLine = true, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Boy", "Girl").forEach { option ->
                    FilterChip(
                        enabled = !busy,
                        selected = gender == option,
                        onClick = { gender = option },
                        label = { Text(option) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SoftLoveLightPink, selectedLabelColor = SoftLoveDeepPink)
                    )
                }
            }

            OutlinedTextField(enabled = !busy, value = bio, onValueChange = { bio = it }, label = { Text("Bio") }, maxLines = 3, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(enabled = !busy, value = maritalStatus, onValueChange = { maritalStatus = it }, label = { Text("Marital Status") }, singleLine = true, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(enabled = !busy, value = location, onValueChange = { location = it }, label = { Text("Location (optional)") }, singleLine = true, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            Text("PRIVATE ACCOUNT DETAILS", Modifier.fillMaxWidth(), color = SoftLoveDeepPink, fontWeight = FontWeight.Bold)
            OutlinedTextField(enabled = !busy, value = dob, onValueChange = { dob = it }, label = { Text("Date of Birth (optional)") }, singleLine = true, colors = colors, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())

            OutlinedTextField(enabled = !busy, value=whatsapp,onValueChange={whatsapp=it.take(80)},label={Text("WhatsApp number or wa.me link")},modifier=Modifier.fillMaxWidth(),singleLine=true,colors=colors)
            Text("Include country code. This number stays private to your account.",style=MaterialTheme.typography.bodySmall,color=SoftLoveSecondaryText)
            Text("PUBLIC LINKS & CATEGORY", Modifier.fillMaxWidth(), color = SoftLoveDeepPink, fontWeight = FontWeight.Bold)
            OutlinedTextField(enabled = !busy, value=links,onValueChange={links=it},label={Text("Website links (one per line, max 3)")},modifier=Modifier.fillMaxWidth(),maxLines=3,colors=colors)
            OutlinedTextField(enabled = !busy, value=category,onValueChange={category=it.take(60)},label={Text("Category / account info")},modifier=Modifier.fillMaxWidth(),singleLine=true,colors=colors)
            error?.let { Text(it, color = Color(0xFF8B293B), style = MaterialTheme.typography.bodySmall) }
            Spacer(modifier = Modifier.height(6.dp))
            PrimaryGradientButton(
                text = if (saving) "Saving..." else "Save Changes",
                enabled = !busy && edited != initial,
                modifier = Modifier.fillMaxWidth().testTag("profile_save_changes"),
                onClick = {
                    saving = true
                    error = null
                    scope.launch {
                        try {
                            profileRepo.edit(me.userId, initial, edited).getOrThrow()
                            viewModel.showToast("Profile updated!")
                            onBack()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            val firestore = e as? FirebaseFirestoreException
                            error = when (firestore?.code) {
                                FirebaseFirestoreException.Code.PERMISSION_DENIED -> "The server denied this profile change. Your previous profile is still saved. Try again or contact support."
                                FirebaseFirestoreException.Code.UNAUTHENTICATED -> "Please sign in again before saving."
                                FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> "Could not connect. Your changes are still here; retry when online."
                                else -> if (firestore == null) e.message ?: "Could not save your profile." else "Could not save your profile. Retry."
                            }
                            viewModel.showToast(error ?: "Could not save profile.")
                        } finally {
                            saving = false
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
    val savedPostIds by viewModel.savedPostIdsState.collectAsStateWithLifecycle()
    val likedPostIds by viewModel.likedPostIdsState.collectAsStateWithLifecycle()
    val friendIds by viewModel.feedFriendIdsState.collectAsStateWithLifecycle()
    val availablePosts = (feedState as? UiState.Success)?.data.orEmpty().filter {
        com.example.core.PostAccessPolicy.accessible(it, me.userId, friendIds, blockedUsers.map { b -> b.blockedUid }.toSet())
    }
    val savedPosts = availablePosts.filter { it.id in savedPostIds }
    val likedPosts = availablePosts.filter { it.id in likedPostIds }

    var page by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("")}
    var query by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("")}
    val pages = listOf(
        Triple("privacy", "Account privacy", "Visibility, online status, read receipts"),
        Triple("notifications", "Notifications", "Push messages and device permissions"),
        Triple("blocked", "Blocked accounts", "Manage and unblock people"),
        Triple("appearance", "Profile appearance", "Colors, theme, personalization"),
        Triple("hidden", "Hidden posts", "Not interested, restore posts to feed"),
        Triple("archive", "Story archive", "View your archived stories"),
        Triple("close_friends", "Close friends", "Manage your story audience"),
        Triple("muted_stories", "Muted stories", "Unmute story accounts"),
        Triple("saved", "Saved posts", "Bookmarks"),
        Triple("liked", "Liked posts", "Your activity and likes"),
        Triple("clip_storage", "Video upload storage", "Manage media"),
        Triple("help", "Help and support", "Report problems"),
        Triple("about", "About For You", "Version and app information"),
        Triple("logout", "Log out", "Sign out")
    )
    BackHandler{if(page.isNotBlank())page="" else onBack()}
    if(page.isNotBlank()){
        val title=when(page){"appearance"->"Profile appearance";"hidden"->"Hidden posts";"blocked"->"Blocked accounts";"saved"->"Saved posts";"liked"->"Liked posts";"archive"->"Story archive";"close_friends"->"Close friends";"muted_stories"->"Muted stories";"clip_storage"->"Video upload storage";"privacy"->"Privacy";"notifications"->"Notifications";"help"->"Help and support";"about"->"About For You";else->"Log out"}
        ProfilePage(title,{page=""}){
            when(page){
                "saved","liked"->{
                    val list=if(page=="saved")savedPosts else likedPosts
                    if(list.isEmpty())Text("No posts yet",Modifier.padding(20.dp))
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(columns=androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),contentPadding=androidx.compose.foundation.layout.PaddingValues(6.dp),horizontalArrangement=Arrangement.spacedBy(3.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                        items(list.size){i->ProfileMediaTile(list[i]){onOpenPost(list[i].id)}}
                    }
                }
                "appearance" -> ProfileAppearanceContent(me.userId)
                "hidden" -> HiddenPostsSettings(viewModel,me.userId,availablePosts)
                "archive"->StoryArchiveContent(viewModel.storyV2Repo,me.userId)
                "close_friends","muted_stories"->StoryAudienceSettingsContent(viewModel,me.userId,page=="muted_stories")
                "blocked" -> {
                    var unblocking by remember { mutableStateOf<String?>(null) }
                    var status by remember { mutableStateOf<String?>(null) }
                    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { Text("People you block cannot interact with you.", color = SoftLoveSecondaryText) }
                        status?.let { item { Text(it, color = SoftLoveDeepPink) } }
                        if (blockedUsers.isEmpty()) item { Text("You have no blocked accounts.") }
                        items(blockedUsers, key = { it.blockedUid }) { b ->
                            Surface(shape = RoundedCornerShape(16.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(b.blockedName.ifBlank { "Blocked account" }, Modifier.weight(1f), color = SoftLoveDarkText)
                                    TextButton(enabled = unblocking == null, onClick = {
                                        unblocking = b.blockedUid
                                        scope.launch {
                                            try {
                                                viewModel.socialRepo.unblockUser(b.blockedUid).getOrThrow()
                                                status = "Account unblocked."
                                            } catch (e: CancellationException) { throw e }
                                            catch (e: Exception) { status = "Could not unblock. Please retry." }
                                            finally { unblocking = null }
                                        }
                                    }) { Text(if (unblocking == b.blockedUid) "Unblocking..." else "Unblock") }
                                }
                            }
                        }
                    }
                }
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
            OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search settings") },
                placeholder = { Text("Privacy, notifications, saved posts…") }, singleLine = true,
                shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().testTag("settings_search"))
            if (query.isNotBlank()) {
                val matches = pages.filter { (_, title, detail) -> "$title $detail".contains(query.trim(), ignoreCase = true) }
                SettingsCard("Search results") {
                    if (matches.isEmpty()) Text("No matching settings.", color = SoftLoveSecondaryText)
                    matches.forEach { (id, title, detail) ->
                        Row(Modifier.fillMaxWidth().clickable { page = id }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(title, fontWeight = FontWeight.Medium, color = SoftLoveDarkText)
                                Text(detail, style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                            }
                            Text("›", color = SoftLoveDeepPink)
                        }
                    }
                }
            } else {
            SettingsCard("Personalize For You") {
                val appearance = rememberProfileAppearance(me.userId)
                Row(Modifier.fillMaxWidth().clickable { page = "appearance" }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Profile appearance", fontWeight = FontWeight.Medium, color = SoftLoveDarkText)
                        Text("Choose colors for profile screens on this device", style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                    }
                    Text("${appearance.title}  ›", color = SoftLoveDeepPink)
                }
            }
            SettingsCard("App Updates") { AppUpdatePanel() }

            SettingsCard("Your Stories") {
                TextButton(onClick={page="archive"},modifier=Modifier.fillMaxWidth()){Text("Story archive")}
                TextButton(onClick={page="close_friends"},modifier=Modifier.fillMaxWidth()){Text("Close friends")}
                TextButton(onClick={page="muted_stories"},modifier=Modifier.fillMaxWidth()){Text("Muted stories")}
            }

            SettingsCard("Your Posts") {
                Row(Modifier.fillMaxWidth().clickable { page = "hidden" }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Hidden posts", fontWeight = FontWeight.Medium, color = SoftLoveDarkText)
                        Text("Restore posts hidden from your feed", style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                    }
                    Text("›", color = SoftLoveDeepPink)
                }
                HorizontalDivider(color = SoftLoveBorder)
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
                    Text(savedPostIds.size.toString(), color = SoftLoveDeepPink, fontWeight = FontWeight.SemiBold)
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

            SettingsCard("Blocked accounts") {
                Row(Modifier.fillMaxWidth().clickable { page = "blocked" }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Manage blocked accounts", Modifier.weight(1f), color = SoftLoveDarkText)
                    Text("${blockedUsers.size}  ›", color = SoftLoveDeepPink)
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
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = deviceEnabled() }
    androidx.compose.runtime.DisposableEffect(lifecycle, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) allowed = deviceEnabled()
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

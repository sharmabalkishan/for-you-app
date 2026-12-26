package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FeedMediaPolicy
import com.example.core.MediaUtils
import com.example.data.model.DirectoryEntry
import com.example.data.model.ShayariCategories
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.theme.SoftLoveBackground
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveLightPink
import com.example.ui.theme.SoftLoveSecondaryText
import kotlinx.coroutines.launch

private data class SelectedMediaItem(val uri: Uri, val rotation: Float = 0f, val dataUri: String = "")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatePostScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    initialMediaUris: List<Uri> = emptyList(),
    initialMediaType: String = "photo",
    onBack: () -> Unit,
    onPublished: () -> Unit = onBack
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val friendUids = remember(friendships, me.userId) {
        viewModel.friendUidsFrom(friendships)
    }

    val mediaItems = remember { mutableStateListOf<SelectedMediaItem>() }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var loadingInitialMedia by remember { mutableStateOf(false) }

    val taggedUsers = remember { mutableStateListOf<DirectoryEntry>() }
    var showTagDialog by remember { mutableStateOf(false) }
    var tagSearchQuery by remember { mutableStateOf("") }

    var caption by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var tagQuery by remember{mutableStateOf("")}
    var tags by remember{mutableStateOf(setOf<String>())}
    var audience by remember { mutableStateOf("friends") }
    var postType by remember { mutableStateOf("post") }
    var shayariCategory by remember { mutableStateOf(ShayariCategories.first()) }
    var publishing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    suspend fun addAndCompressUri(uri: Uri) {
        if (mediaItems.size >= 3) {
            viewModel.showToast("Up to 3 photos per post.")
            return
        }
        val res = MediaUtils.compressUriToDataUri(context, uri, maxDimension = 720, quality = 72)
        res.onSuccess { dataUri ->
            mediaItems.add(SelectedMediaItem(uri = uri, dataUri = dataUri))
        }.onFailure {
            errorMsg = "Could not process selected photo."
        }
    }

    LaunchedEffect(initialMediaUris, initialMediaType) {
        if (initialMediaUris.isEmpty()) return@LaunchedEffect
        if (initialMediaType == "video") {
            selectedVideoUri = initialMediaUris.first()
        } else {
            loadingInitialMedia = true
            initialMediaUris.take(3).forEach { uri ->
                if (mediaItems.none { it.uri == uri }) {
                    addAndCompressUri(uri)
                }
            }
            loadingInitialMedia = false
        }
    }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        scope.launch {
            if (uris.isNotEmpty()) selectedVideoUri = null
            uris.take((3 - mediaItems.size).coerceAtLeast(0)).forEach { addAndCompressUri(it) }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            scope.launch {
                selectedVideoUri = null
                addAndCompressUri(uri)
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = MediaUtils.createCameraImageUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            viewModel.showToast("Camera permission is needed to take a photo.")
        }
    }

    val availableTagCandidates = remember(directory, friendUids, me.userId, tagSearchQuery) {
        val q = tagSearchQuery.trim().lowercase()
        directory
            .filter { it.userId != me.userId }
            .filter {
                q.isEmpty() ||
                    it.fullName.lowercase().contains(q) ||
                    it.username.lowercase().contains(q)
            }
            .sortedWith(
                compareByDescending<DirectoryEntry> { it.userId in friendUids }
                    .thenBy { it.fullName.lowercase() }
            )
    }

    fun buildFinalCaption(): String {
        val base = caption.trim()
        val handles = taggedUsers
            .map { "@${it.username.ifBlank { it.fullName.replace(" ", "") }}" }
            .distinct()
            .filter { handle -> !base.contains(handle, ignoreCase = true) }
        return when {
            handles.isEmpty() -> base
            base.isEmpty() -> "with ${handles.joinToString(", ")}"
            else -> "$base\nwith ${handles.joinToString(", ")}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFFFF2F7), Color(0xFFF4F0FF), Color(0xFFFFF7ED))))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top bar
        Surface(color = Color(0xFFFFFBFD), shadowElevation = 2.dp, border = BorderStroke(1.dp, Color(0xFFF2DCE5))) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("new_post_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SoftLoveDarkText)
                }
                Text(
                    text = "New Post",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SoftLoveDarkText,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = !publishing && !loadingInitialMedia && selectedVideoUri == null &&
                        FeedMediaPolicy.hasSupportedMedia("photo", mediaItems.map { it.dataUri }),
                    onClick = {
                        publishing = true
                        errorMsg = null
                        val finalCaption = buildFinalCaption()
                        scope.launch {
                            val res = viewModel.socialRepo.createPost(
                                me = me,
                                caption = finalCaption,
                                mediaDataUris = mediaItems.map { it.dataUri },
                                mediaType = "photo",
                                location = location,
                                audience = if (postType == "shayari" && audience == "friends") "public" else audience,
                                postType = postType,
                                category = if (postType == "shayari") shayariCategory else "",
                                taggedUserIds=tags.toList()
                            )
                            publishing = false
                            res.onSuccess {
                                viewModel.showToast(if (postType == "shayari") "Shayari shared!" else "Post shared!")
                                onPublished()
                            }.onFailure {
                                errorMsg = it.localizedMessage ?: "Upload failed. Tap Share to retry."
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SoftLoveDeepPink),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .testTag("publish_post_button")
                ) {
                    Text(
                        text = if (publishing) "Sharing..." else "Share",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (publishing || loadingInitialMedia) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = SoftLoveDeepPink,
                trackColor = SoftLoveLightPink
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero media preview (captured photo / selected gallery media)
            if (loadingInitialMedia && mediaItems.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SoftLoveBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = SoftLoveDeepPink, strokeWidth = 2.5.dp)
                            Text("Preparing your photo...", style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                        }
                    }
                }
            } else if (mediaItems.isNotEmpty()) {
                if (mediaItems.size == 1) {
                    val item = mediaItems.first()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                    ) {
                        MediaImage(
                            mediaUrl = item.dataUri,
                            contentDescription = "Selected post photo",
                            modifier = Modifier.fillMaxSize()
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        val nextRot = (item.rotation + 90f) % 360f
                                        val res = MediaUtils.compressUriToDataUri(
                                            context, item.uri, maxDimension = 720, quality = 72, rotationDegrees = nextRot
                                        )
                                        res.onSuccess { rotated ->
                                            mediaItems[0] = item.copy(rotation = nextRot, dataUri = rotated)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .testTag("rotate_photo_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate photo", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { mediaItems.removeAt(0) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .testTag("remove_photo_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(mediaItems) { idx, item ->
                            Box(
                                modifier = Modifier
                                    .size(180.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                            ) {
                                MediaImage(
                                    mediaUrl = item.dataUri,
                                    contentDescription = "Selected photo ${idx + 1}",
                                    modifier = Modifier.fillMaxSize()
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f))
                                            .clickable {
                                                scope.launch {
                                                    val nextRot = (item.rotation + 90f) % 360f
                                                    val res = MediaUtils.compressUriToDataUri(
                                                        context, item.uri, maxDimension = 720, quality = 72, rotationDegrees = nextRot
                                                    )
                                                    res.onSuccess { rotated ->
                                                        mediaItems[idx] = item.copy(rotation = nextRot, dataUri = rotated)
                                                    }
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f))
                                            .clickable { mediaItems.removeAt(idx) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (selectedVideoUri != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFFFFF4F8),
                    border = BorderStroke(1.dp, SoftLoveDeepPink.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SoftLoveLightPink),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = null, tint = SoftLoveDeepPink)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Video selected", style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Video upload is not available yet. Choose a photo to publish; a caption alone cannot be shared.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftLoveSecondaryText
                            )
                        }
                        IconButton(onClick = { selectedVideoUri = null }) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove video", tint = SoftLoveSecondaryText)
                        }
                    }
                }
            }

            if (mediaItems.isEmpty() && selectedVideoUri == null) {
                Text("Choose at least one photo to share a post.",
                    style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
            }

            // Title / Caption input
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                label = {
                    Text(if (postType == "shayari") "Write your Shayari..." else "Write a title or caption...")
                },
                minLines = 3,
                maxLines = 8,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = SoftLoveDeepPink,
                    unfocusedBorderColor = SoftLoveBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_caption_input")
            )

            // Tag People row (Instagram/Facebook style)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, SoftLoveBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tag_people_button")
                    .clickable { showTagDialog = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.PersonAdd,
                        contentDescription = null,
                        tint = SoftLoveDeepPink,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tag people",
                            style = MaterialTheme.typography.bodyLarge,
                            color = SoftLoveDarkText,
                            fontWeight = FontWeight.Medium
                        )
                        if (taggedUsers.isNotEmpty()) {
                            Text(
                                text = "${taggedUsers.size} tagged",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftLoveDeepPink
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = SoftLoveSecondaryText
                    )
                }
            }

            if (taggedUsers.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    taggedUsers.forEach { user ->
                        InputChip(
                            selected = true,
                            onClick = { taggedUsers.remove(user) },
                            label = {
                                Text("@${user.username.ifBlank { user.fullName }}")
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove tag",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = InputChipDefaults.inputChipColors(
                                selectedContainerColor = SoftLoveLightPink,
                                selectedLabelColor = SoftLoveDeepPink,
                                selectedTrailingIconColor = SoftLoveDeepPink
                            )
                        )
                    }
                }
            }

            // Location input
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Add location (optional)") },
                leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null, tint = SoftLoveDeepPink) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = SoftLoveDeepPink,
                    unfocusedBorderColor = SoftLoveBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_location_input")
            )

            Text("Tag people (up to 5)",color=SoftLoveDarkText)
            OutlinedTextField(tagQuery,{tagQuery=it},label={Text("Search username")},singleLine=true,modifier=Modifier.fillMaxWidth())
            directory.filter{it.userId in tags||(tagQuery.isNotBlank()&&it.userId!=me.userId&&(it.username.contains(tagQuery,true)||it.fullName.contains(tagQuery,true)))}.distinctBy{it.userId}.take(8).forEach{person->
                TextButton(onClick={tags=if(person.userId in tags)tags-person.userId else if(tags.size<5)tags+person.userId else tags}){Text((if(person.userId in tags)"✓ " else "+ ")+"@"+person.username)}
            }

            // Add / Replace media buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pick_photo_button")
                        .clickable {
                            multiPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SoftLoveBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = SoftLoveDeepPink, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (mediaItems.isEmpty()) "Add Photos" else "Add More",
                            fontWeight = FontWeight.SemiBold,
                            color = SoftLoveDarkText,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("camera_capture_button")
                        .clickable {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val uri = MediaUtils.createCameraImageUri(context)
                                pendingCameraUri = uri
                                cameraLauncher.launch(uri)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SoftLoveBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = SoftLoveDeepPink, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Camera", fontWeight = FontWeight.SemiBold, color = SoftLoveDarkText, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Post Type selector (Regular Post | Shayari)
            Text("Post Type", style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("post" to "Regular Post", "shayari" to "Shayari").forEach { (key, label) ->
                    FilterChip(
                        selected = postType == key,
                        onClick = {
                            postType = key
                            if (key == "shayari") audience = "public"
                        },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SoftLoveLightPink,
                            selectedLabelColor = SoftLoveDeepPink
                        ),
                        modifier = Modifier.testTag("post_type_$key")
                    )
                }
            }

            if (postType == "shayari") {
                Text("Shayari Category", style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(ShayariCategories) { _, cat ->
                        FilterChip(
                            selected = shayariCategory == cat,
                            onClick = { shayariCategory = cat },
                            label = { Text(cat) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SoftLoveLightPink,
                                selectedLabelColor = SoftLoveDeepPink
                            )
                        )
                    }
                }
            }

            // Audience selector
            Text("Audience", style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("friends" to "Friends", "private" to "Private", "public" to "Public").forEach { (key, label) ->
                    FilterChip(
                        selected = audience == key,
                        onClick = { audience = key },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SoftLoveLightPink,
                            selectedLabelColor = SoftLoveDeepPink
                        )
                    )
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFE5EC),
                    border = BorderStroke(1.dp, SoftLoveDeepPink.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = SoftLoveDeepPink,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Text(
                text = "Photos are compressed cleanly before sharing so your feed loads fast.",
                style = MaterialTheme.typography.bodySmall,
                color = SoftLoveSecondaryText
            )
        }
    }

    if (showTagDialog) {
        AlertDialog(
            onDismissRequest = {
                showTagDialog = false
                tagSearchQuery = ""
            },
            containerColor = Color.White,
            title = {
                Text("Tag People", color = SoftLoveDarkText, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = tagSearchQuery,
                        onValueChange = { tagSearchQuery = it },
                        placeholder = { Text("Search friends or users...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SoftLoveSecondaryText) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SoftLoveDeepPink,
                            unfocusedBorderColor = SoftLoveBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tag_people_search_input")
                    )
                    if (availableTagCandidates.isEmpty()) {
                        Text(
                            text = "No matching users found yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftLoveSecondaryText,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                        ) {
                            items(availableTagCandidates, key = { it.userId }) { candidate ->
                                val isSelected = taggedUsers.any { it.userId == candidate.userId }
                                val isFriend = candidate.userId in friendUids
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isSelected) {
                                                taggedUsers.removeAll { it.userId == candidate.userId }
                                            } else {
                                                taggedUsers.add(candidate)
                                            }
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(
                                        name = candidate.fullName,
                                        photoUrl = candidate.photoUrl,
                                        size = 40.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = candidate.fullName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SoftLoveDarkText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append("@${candidate.username}")
                                                if (isFriend) append(" • Friend")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isFriend) SoftLoveDeepPink else SoftLoveSecondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(SoftLoveDeepPink),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Filled.Check, contentDescription = "Tagged", tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                HorizontalDivider(color = SoftLoveBorder.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTagDialog = false
                        tagSearchQuery = ""
                    }
                ) {
                    Text("Done", color = SoftLoveDeepPink, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

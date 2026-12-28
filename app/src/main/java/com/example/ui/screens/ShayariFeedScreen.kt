package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.MediaUtils
import com.example.data.model.AiCompanions
import com.example.data.model.Post
import com.example.data.model.ShayariCategories
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.AiBotBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.theme.AppearanceBackground as SoftLoveBackground
import com.example.ui.theme.AppearanceBorder as SoftLoveBorder
import com.example.ui.theme.AppearanceDarkText as SoftLoveDarkText
import com.example.ui.theme.AppearanceDeepPink as SoftLoveDeepPink
import com.example.ui.theme.AppearanceLightPink as SoftLoveLightPink
import com.example.ui.theme.AppearancePrimaryPink as SoftLovePrimaryPink
import com.example.ui.theme.AppearanceSecondaryText as SoftLoveSecondaryText
import kotlinx.coroutines.launch

@Composable
fun ShayariFeedScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenPost:(String)->Unit = {}
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val postsState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val hiddenIds by viewModel.hiddenPostIdsState.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val blockedUids = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }

    var selectedCategory by remember { mutableStateOf("All") }
    var generatingBot by remember { mutableStateOf<String?>(null) }
    var commentTargetPost by remember { mutableStateOf<Post?>(null) }
    var deleteTargetPost by remember { mutableStateOf<Post?>(null) }
    var reportTargetPost by remember { mutableStateOf<Post?>(null) }
    var reportReason by remember { mutableStateOf("Inappropriate content") }

    val categories = remember { listOf("All") + ShayariCategories }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Header (no duplicate Create Post button — users publish Shayari using the main + upload button!)
        Surface(color = Color.White, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("shayari_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SoftLoveDarkText)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Shayari Feed",
                        style = MaterialTheme.typography.headlineMedium,
                        color = SoftLoveDarkText
                    )
                    Text(
                        text = "Daily by Sanvi & Jordan + Community",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftLoveSecondaryText
                    )
                }
            }
        }

        // Category filter row (All + 11 requested categories)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(categories, key = { it }) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SoftLoveLightPink,
                        selectedLabelColor = SoftLoveDeepPink
                    ),
                    modifier = Modifier.testTag("shayari_cat_${cat.lowercase().replace(" ", "_")}")
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // On-demand AI Shayari generation row
                item(key = "ai_shayari_generator") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, SoftLoveBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = SoftLoveDeepPink,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Ask Sanvi or Jordan for fresh Shayari",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SoftLoveDarkText
                                )
                            }
                            Text(
                                text = "To post your own Shayari, tap + in the Home header and select Shayari.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftLoveSecondaryText
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf("sanvi" to "Sanvi AI", "jordan" to "Jordan AI").forEach { (botId, label) ->
                                    val busy = generatingBot == botId
                                    OutlinedButton(
                                        enabled = generatingBot == null,
                                        onClick = {
                                            val cat = if (selectedCategory == "All") ShayariCategories.first() else selectedCategory
                                            generatingBot = botId
                                            scope.launch {
                                                viewModel.aiRepo.publishAiShayariPost(me, botId, cat)
                                                    .onSuccess { viewModel.showToast("$label published a fresh $cat Shayari!") }
                                                    .onFailure { err ->
                                                        viewModel.showToast(err.localizedMessage ?: "Could not generate Shayari right now.")
                                                    }
                                                generatingBot = null
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, SoftLovePrimaryPink.copy(alpha = 0.5f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("generate_shayari_$botId")
                                    ) {
                                        if (busy) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = SoftLoveDeepPink
                                            )
                                        } else {
                                            Text(label, color = SoftLoveDeepPink, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                when (val state = postsState) {
                    is UiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(color = SoftLoveDeepPink)
                            }
                        }
                    }
                    is UiState.Error -> {
                        item {
                            EmptyStateCard(title = "Could not load Shayari", subtitle = state.message)
                        }
                    }
                    is UiState.Success -> {
                        val filtered = state.data.filter { post ->
                            post.postType == "shayari" &&
                                post.id !in hiddenIds &&
                                (post.botPost || post.authorId !in blockedUids) &&
                                (selectedCategory == "All" || post.category.equals(selectedCategory, ignoreCase = true))
                        }
                        if (filtered.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    title = if (selectedCategory == "All") "No Shayari yet" else "No $selectedCategory Shayari yet",
                                    subtitle = "Tap Sanvi AI or Jordan AI above to compose original poetry, or publish your own via + on Home."
                                )
                            }
                        } else {
                            items(filtered, key = { it.id }) { post ->
                                ShayariCard(
                                    post = post,
                                    viewer = me,
                                    viewModel = viewModel,
                                    onOpenComments = { commentTargetPost = post },
                                    onOpenProfile = {
                                        if (!post.botPost) onOpenProfile(post.authorId)
                                    },
                                    onShare = {
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, "${post.caption}\n\n— ${post.authorName} (${post.category})")
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share Shayari"))
                                    },
                                    onCopyText = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Shayari", post.caption))
                                        viewModel.showToast("Shayari copied!")
                                    },
                                    onReport = { reportTargetPost = post },
                                    onDelete = { deleteTargetPost = post },
                                    onOpenMedia={onOpenPost(post.id)}
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    commentTargetPost?.let { post ->
        CommentsSheet(
            post = post,
            me = me,
            viewModel = viewModel,
            onDismiss = { commentTargetPost = null }
        )
    }

    deleteTargetPost?.let { post ->
        AlertDialog(
            onDismissRequest = { deleteTargetPost = null },
            containerColor = Color.White,
            title = { Text("Delete Shayari?", color = SoftLoveDarkText) },
            text = { Text("This will permanently remove this Shayari post.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTargetPost = null
                        scope.launch {
                            viewModel.socialRepo.deletePost(post.id)
                                .onSuccess { viewModel.showToast("Shayari deleted.") }
                                .onFailure { viewModel.showToast("Could not delete Shayari.") }
                        }
                    }
                ) { Text("Delete", color = SoftLoveDeepPink) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargetPost = null }) { Text("Cancel") }
            }
        )
    }

    reportTargetPost?.let { post ->
        AlertDialog(
            onDismissRequest = { reportTargetPost = null },
            containerColor = Color.White,
            title = { Text("Report Shayari", color = SoftLoveDarkText) },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it },
                    label = { Text("Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        reportTargetPost = null
                        scope.launch {
                            viewModel.socialRepo.submitReport("post", post.id, reportReason)
                                .onSuccess { viewModel.showToast("Report submitted.") }
                        }
                    }
                ) { Text("Submit", color = SoftLoveDeepPink) }
            },
            dismissButton = {
                TextButton(onClick = { reportTargetPost = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ShayariCard(
    post: Post,
    viewer: UserProfile,
    viewModel: MainViewModel,
    onOpenComments: () -> Unit,
    onOpenProfile: () -> Unit,
    onShare: () -> Unit,
    onCopyText: () -> Unit,
    onReport: () -> Unit,
    onDelete: () -> Unit,
    onOpenMedia:()->Unit
) {
    val scope = rememberCoroutineScope()
    val saveControl=savedPostControl(viewModel,viewer.userId,post.id)
    val performSave:()->Unit={
        if(saveControl.retry)viewModel.retrySavedPosts()
        else if(saveControl.enabled)viewModel.toggleSavedPost(post.id,viewer.userId)
    }
    val bookmarkLabel=when{
        saveControl.retry->"Retry bookmark sync"
        saveControl.busy->"Syncing bookmark…"
        saveControl.saved->"Unsave Shayari"
        else->"Save Shayari"
    }
    val likesFlow = remember(post.id) { viewModel.socialRepo.observePostLikes(post.id) }
    val likedBy by likesFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    val serverLiked = viewer.userId in likedBy
    var optimisticLiked by remember(post.id) { mutableStateOf(serverLiked) }
    var optimisticCount by remember(post.id) { mutableStateOf(post.likesCount.coerceAtLeast(0L)) }
    var likeInFlight by remember(post.id) { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(serverLiked, post.likesCount) {
        if (!likeInFlight) {
            optimisticLiked = serverLiked
            optimisticCount = post.likesCount.coerceAtLeast(0L)
        }
    }

    val heartScale by animateFloatAsState(
        targetValue = if (optimisticLiked) 1.18f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "shayariHeartScale"
    )
    val botAvatarRes = remember(post.botPost, post.botId) {
        if (post.botPost) AiCompanions.byId(post.botId).avatarRes else null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = Color.White,
        border = BorderStroke(1.dp, SoftLoveBorder),
        shadowElevation = 2.dp
    ) {
        Column {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    name = post.authorName,
                    photoUrl = if (post.botPost) "" else post.authorPhotoUrl,
                    drawableRes = botAvatarRes,
                    size = 42.dp,
                    modifier = Modifier.clickable { onOpenProfile() }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenProfile() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = post.authorName,
                            style = MaterialTheme.typography.titleMedium,
                            color = SoftLoveDarkText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (post.botPost) {
                            AiBotBadge()
                        }
                    }
                    val createdMs = post.createdAt?.toDate()?.time ?: 0L
                    Text(
                        text = "@${post.authorUsername} • ${MediaUtils.formatDateHeader(createdMs)} ${MediaUtils.formatClockTime(createdMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLoveSecondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (post.category.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = SoftLoveLightPink
                    ) {
                        Text(
                            text = post.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLoveDeepPink,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            Icons.Filled.MoreVert,
                            contentDescription = "Shayari options",
                            tint = SoftLoveSecondaryText
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = Color.White
                    ) {
                        DropdownMenuItem(
                            text = { Text(bookmarkLabel) },
                            enabled=saveControl.enabled,
                            onClick = {menuExpanded=false;performSave()}
                        )
                        DropdownMenuItem(
                            text = { Text("Copy Shayari") },
                            onClick = { menuExpanded = false; onCopyText() }
                        )
                        DropdownMenuItem(
                            text = { Text("Report") },
                            onClick = { menuExpanded = false; onReport() }
                        )
                        DropdownMenuItem(
                            text = { Text("Hide") },
                            onClick = {
                                menuExpanded = false
                                scope.launch {
                                    viewModel.socialRepo.hidePost(post.id)
                                    viewModel.showToast("Hidden from feed.")
                                }
                            }
                        )
                        if (post.authorId == viewer.userId) {
                            DropdownMenuItem(
                                text = { Text("Delete", color = SoftLoveDeepPink) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Delete, contentDescription = null, tint = SoftLoveDeepPink)
                                },
                                onClick = { menuExpanded = false; onDelete() }
                            )
                        }
                    }
                }
            }

            // Shayari body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(SoftLoveLightPink.copy(alpha = 0.55f), Color(0xFFFFEBF2))
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 22.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (post.mediaUrls.isNotEmpty()) {
                        val modifier=Modifier.fillMaxWidth().height(200.dp).clickable(onClick=onOpenMedia)
                        if(com.example.core.CarouselMediaPolicy.kindAt(post,0)=="video")ProfileVideoThumbnail(post,modifier)
                        else PostSlotImage(post,0,"Shayari photo",modifier)
                        if(post.mediaType=="carousel")TextButton(onClick=onOpenMedia){Text("Open all ${post.mediaUrls.size} media items")}
                    }
                    Text(
                        text = post.caption,
                        fontSize = 18.sp,
                        lineHeight = 28.sp,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Medium,
                        color = SoftLoveDarkText
                    )
                }
            }

            // Actions row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    enabled = !likeInFlight,
                    onClick = {
                        val prevLiked = optimisticLiked
                        val prevCount = optimisticCount
                        val nextLiked = !prevLiked
                        val nextCount = if (nextLiked) prevCount + 1L else (prevCount - 1L).coerceAtLeast(0L)
                        optimisticLiked = nextLiked
                        optimisticCount = nextCount
                        likeInFlight = true
                        scope.launch {
                            viewModel.socialRepo.toggleLike(post, viewer, prevLiked)
                                .onSuccess { persistedLiked ->
                                    optimisticLiked = persistedLiked
                                }
                                .onFailure { err ->
                                    optimisticLiked = prevLiked
                                    optimisticCount = prevCount
                                    viewModel.showToast(err.localizedMessage ?: "Could not update like.")
                                }
                            likeInFlight = false
                        }
                    },
                    modifier = Modifier.testTag("like_shayari_button_${post.id}")
                ) {
                    Icon(
                        imageVector = if (optimisticLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = "Like Shayari",
                        tint = if (optimisticLiked) SoftLoveDeepPink else SoftLoveDarkText,
                        modifier = Modifier.size(24.dp).scale(heartScale)
                    )
                }
                Text(
                    text = "$optimisticCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = SoftLoveDarkText
                )
                IconButton(onClick = onOpenComments) {
                    Icon(
                        imageVector = Icons.Filled.ChatBubbleOutline,
                        contentDescription = "Comments",
                        tint = SoftLoveDarkText,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = "${post.commentsCount}",
                    style = MaterialTheme.typography.labelMedium,
                    color = SoftLoveDarkText
                )
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = "Share Shayari",
                        tint = SoftLoveDarkText,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick=performSave,enabled=saveControl.enabled) {
                    Icon(
                        imageVector=if(saveControl.retry)Icons.Filled.Refresh else if(saveControl.saved)Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        contentDescription=bookmarkLabel,
                        tint=if(saveControl.saved)SoftLoveDeepPink else if(saveControl.busy)SoftLoveSecondaryText else SoftLoveDarkText,
                        modifier=Modifier.size(23.dp)
                    )
                }
            }
        }
    }
}

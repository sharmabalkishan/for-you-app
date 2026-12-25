package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.example.core.FeedMediaPolicy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Post
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.theme.SoftLoveBackground
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveLightPink
import com.example.ui.theme.SoftLoveSecondaryText
import kotlinx.coroutines.launch

@Composable
fun FriendProfileScreen(
    userId: String,
    me: UserProfile,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onMessage: (String, String) -> Unit,
    onPlayGame: (String, String) -> Unit = { _, _ -> }
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val feedState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val entry = remember(directory, userId) { directory.firstOrNull { it.userId == userId } }
    val isFriend = remember(friendships, userId) { userId in viewModel.friendUidsFrom(friendships) }
    val followRepo = remember(viewModel) { com.example.data.repository.FollowRepository(viewModel.socialRepo.firestoreDb) }
    val actualFlow = remember(me.userId, userId) { followRepo.relationship(me.userId, userId) }
    val actualState by actualFlow.collectAsStateWithLifecycle(initialValue = null)
    val followerFlow = remember(userId) { followRepo.ids(userId, "followers") }
    val followingFlow = remember(userId) { followRepo.ids(userId, "following") }
    val followers by followerFlow.collectAsStateWithLifecycle(initialValue = null)
    val following by followingFlow.collectAsStateWithLifecycle(initialValue = null)
    var optimisticState by remember(userId) { mutableStateOf<String?>(null) }
    var actionPending by remember(userId) { mutableStateOf(false) }
    val relationship = optimisticState ?: actualState
    LaunchedEffect(actualState, actionPending) { if (!actionPending && optimisticState == actualState) optimisticState = null }
    fun changeFollow(target: String, action: suspend () -> Result<Unit>) {
        if (actionPending) return
        optimisticState = target; actionPending = true
        scope.launch {
            try { action().onFailure { optimisticState = null; viewModel.showToast(it.message ?: "Follow action failed") } }
            finally { actionPending = false }
        }
    }
    val userPosts = remember(feedState, userId, isFriend, me.userId) {
        val all = (feedState as? UiState.Success)?.data.orEmpty()
        all.filter { post ->
            !post.botPost && post.authorId == userId && FeedMediaPolicy.hasSupportedMedia(post.mediaType,post.mediaUrls) &&
                (userId == me.userId || post.audience == "public" || (post.audience == "friends" && isFriend))
        }
    }
    var confirmUnfollow by remember(userId) { mutableStateOf(false) }
    var selectedPost by remember { mutableStateOf<Post?>(null) }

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
                Text(entry?.fullName ?: "Profile", style = MaterialTheme.typography.headlineMedium, color = SoftLoveDarkText)
            }
        }

        if (entry == null) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text("Profile unavailable. Check your connection or access.", color = SoftLoveSecondaryText)
                TextButton(onClick=viewModel::refreshHome){Text("Retry")}
                TextButton(onClick={scope.launch{viewModel.socialRepo.submitReport("user",userId,"Profile could not be opened").onSuccess{viewModel.showToast("Report submitted")}.onFailure{viewModel.showToast("Report could not be sent")}}}){Text("Report a problem")}
            }
            return@Column
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(span = { GridItemSpan(3) }) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        shape = RoundedCornerShape(24.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, SoftLoveBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UserAvatar(name = entry.fullName, photoUrl = entry.photoUrl, size = 92.dp, showOnline = true, online = entry.online)
                            Text(entry.fullName, style = MaterialTheme.typography.headlineLarge, color = SoftLoveDarkText)
                            Text("@${entry.username}", style = MaterialTheme.typography.bodyMedium, color = SoftLoveSecondaryText)
                            Surface(shape = RoundedCornerShape(999.dp), color = SoftLoveLightPink) {
                                Text(entry.friendCode, style = MaterialTheme.typography.labelMedium, color = SoftLoveDeepPink, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                            }
                            if (entry.bio.isNotBlank()) Text(entry.bio, style = MaterialTheme.typography.bodyMedium, color = SoftLoveDarkText)
                            if (entry.location.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = SoftLoveDeepPink)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(entry.location, style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            viewModel.chatRepo.ensureChat(userId, isFriend)
                                                .onSuccess { chatId -> onMessage(chatId, userId) }
                                                .onFailure { viewModel.showToast(it.message ?: "Could not open chat") }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = SoftLoveDeepPink),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f)
                                ) { Text("Message") }
                                when (relationship) {
                                    "following" -> OutlinedButton(onClick = { confirmUnfollow = true }, enabled = !actionPending, modifier = Modifier.weight(1f)) { Text("Following") }
                                    "requested" -> OutlinedButton(onClick = { changeFollow("none") { followRepo.remove(me.userId, userId) } }, enabled = !actionPending, modifier = Modifier.weight(1f)) { Text("Requested") }
                                    else -> OutlinedButton(onClick = { changeFollow(if (entry.privateProfile) "requested" else "following") {
                                        followRepo.follow(me.userId, userId, entry.privateProfile)
                                    } }, enabled = !actionPending && actualState != null && userId != me.userId, modifier = Modifier.weight(1f)) { Text("Follow") }
                                }
                            }
                            Text("${followers?.size?.toString() ?: "—"} followers · ${following?.size?.toString() ?: "—"} following", color = SoftLoveSecondaryText)
                            if (isFriend) TextButton(onClick = { onPlayGame(userId, entry.fullName) }) { Text("Play game") }
                        }
                    }
                }

                item(span = { GridItemSpan(3) }) {
                    com.example.ui.screens.stories.StoryHighlightsRow(viewModel.storyV2Repo,me.userId,userId,isFriend)
                }
                item(span = { GridItemSpan(3) }) {
                    Text(
                        text = "Posts (${userPosts.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = SoftLoveDarkText,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }

                if (userPosts.isEmpty()) {
                    item(span = { GridItemSpan(3) }) {
                        EmptyStateCard(
                            title = "No visible posts yet",
                            subtitle = if (isFriend) "${entry.fullName} hasn't shared any posts yet." else "Only posts available to your account appear here."
                        )
                    }
                } else {
                    items(userPosts, key = { it.id }) { post ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White)
                                .clickable { selectedPost = post }
                        ) {
                            if (post.mediaType == "video") Text("▶ Clip",modifier=Modifier.align(Alignment.Center))
                            else if (post.mediaUrls.isNotEmpty()) {
                                MediaImage(
                                    mediaUrl = post.mediaUrls.first(),
                                    contentDescription = post.caption,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.linearGradient(listOf(SoftLoveLightPink, Color(0xFFFFE5EE))))
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = post.caption,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftLoveDarkText,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black.copy(alpha = 0.4f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(Icons.Filled.Favorite, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
                                Text(post.likesCount.toString(), color = Color.White, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmUnfollow) AlertDialog(
        onDismissRequest = { confirmUnfollow = false },
        title = { Text("Unfollow?") },
        text = { Text("Your existing messages and accepted friendships will remain.") },
        confirmButton = { TextButton(onClick = { confirmUnfollow = false; changeFollow("none") { followRepo.remove(me.userId, userId) } }) { Text("Unfollow") } },
        dismissButton = { TextButton(onClick = { confirmUnfollow = false }) { Text("Cancel") } }
    )

    selectedPost?.let { post ->
        AlertDialog(
            onDismissRequest = { selectedPost = null },
            containerColor = Color.White,
            title = {
                val displayName = entry?.fullName ?: post.authorName
                Text(
                    if (post.postType == "shayari" && post.category.isNotBlank()) "$displayName • ${post.category}" else displayName,
                    color = SoftLoveDarkText
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (post.mediaType == "video") PostVideoPlayer(post.mediaUrls.first(),Modifier.fillMaxWidth().height(220.dp))
                    else if (post.mediaUrls.isNotEmpty()) {
                        MediaImage(
                            mediaUrl = post.mediaUrls.first(),
                            contentDescription = post.caption,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    Text(post.caption, color = SoftLoveDarkText)
                    Text(
                        "${post.likesCount} likes • ${post.commentsCount} comments",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLoveSecondaryText
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedPost = null }) { Text("Close", color = SoftLoveDeepPink) }
            }
        )
    }
}

package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.data.model.UiState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FeedMediaPolicy
import com.example.data.model.Post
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

@Composable
fun ProfileScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    onEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onCreatePost: () -> Unit,
    onOpenPost: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val myPosts by viewModel.myPostsState.collectAsStateWithLifecycle()
    // Keep the profile grid strictly scoped to posts authored by this profile owner.
    // Likes are feed interactions and must never populate the profile grid.
    val profilePosts = remember(myPosts, me.userId) { myPosts.filter { it.authorId == me.userId && FeedMediaPolicy.hasSupportedMedia(it.mediaType,it.mediaUrls) }.distinctBy { it.id } }
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val followRepo = remember(viewModel) { com.example.data.repository.FollowRepository(viewModel.socialRepo.firestoreDb) }
    val followerFlow = remember(me.userId) { followRepo.ids(me.userId, "followers") }
    val followingFlow = remember(me.userId) { followRepo.ids(me.userId, "following") }
    val requestsFlow = remember(me.userId) { followRepo.ids(me.userId, "followRequests") }
    val followers by followerFlow.collectAsStateWithLifecycle(initialValue = null)
    val following by followingFlow.collectAsStateWithLifecycle(initialValue = null)
    val requests by requestsFlow.collectAsStateWithLifecycle(initialValue = null)
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var showRequests by remember { mutableStateOf(false) }
    var responding by remember { mutableStateOf(false) }
    val savedIds by viewModel.savedPostIdsState.collectAsStateWithLifecycle()
    val feed by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    var savedTab by rememberSaveable(me.userId) { mutableStateOf(false) }
    val savedPosts = remember(feed, savedIds, friendships, blocked) {
        val friendIds = viewModel.friendUidsFrom(friendships)
        (feed as? UiState.Success)?.data.orEmpty().filter { p -> p.id in savedIds && FeedMediaPolicy.hasSupportedMedia(p.mediaType,p.mediaUrls) && blocked.none { it.blockedUid == p.authorId } &&
            (p.authorId == me.userId || p.audience == "public" || (p.audience == "friends" && p.authorId in friendIds)) }
    }
    val displayedPosts = if (savedTab) savedPosts else profilePosts

    var selectedPost by remember { mutableStateOf<Post?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF4F1EA)),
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
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SoftLoveBorder),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("profile_settings_button")
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = SoftLoveDarkText)
                            }
                        }

                        UserAvatar(
                            name = me.fullName,
                            photoUrl = me.photoUrl,
                            size = 92.dp,
                            showStoryRing = true
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = me.fullName,
                            style = MaterialTheme.typography.headlineLarge,
                            color = SoftLoveDarkText
                        )
                        Text(
                            text = "@${me.username}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SoftLoveSecondaryText
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = SoftLoveLightPink,
                            modifier = Modifier.clickable {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Friend Code", me.friendCode))
                                viewModel.showToast("Friend Code copied!")
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(me.friendCode, style = MaterialTheme.typography.labelMedium, color = SoftLoveDeepPink)
                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", tint = SoftLoveDeepPink, modifier = Modifier.size(13.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            ProfileStat("Posts", profilePosts.size.toString())
                            ProfileStat("Followers", followers?.size?.toString() ?: "—")
                            ProfileStat("Following", following?.size?.toString() ?: "—")
                        }
                        TextButton(onClick = { showRequests = true }) { Text("Follow requests (${requests?.size ?: 0})") }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onEditProfile,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SoftLoveDeepPink),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("edit_profile_button")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Edit Profile")
                            }
                            OutlinedButton(
                                onClick = onOpenSettings,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, SoftLoveBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = null, tint = SoftLoveDarkText, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Settings", color = SoftLoveDarkText)
                            }
                        }

                        if (me.bio.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(me.bio, style = MaterialTheme.typography.bodyMedium, color = SoftLoveDarkText)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${me.gender} • ${me.maritalStatus}",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftLoveSecondaryText
                            )
                        }
                        if (me.location.isNotBlank() || me.dateOfBirth.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (me.location.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.LocationOn, contentDescription = null, tint = SoftLoveDeepPink, modifier = Modifier.size(13.dp))
                                        Text(me.location, style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                                    }
                                }
                                if (me.dateOfBirth.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Cake, contentDescription = null, tint = SoftLoveDeepPink, modifier = Modifier.size(13.dp))
                                        Text(me.dateOfBirth, style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(span = { GridItemSpan(3) }) {
                com.example.ui.screens.stories.StoryHighlightsRow(viewModel.storyV2Repo,me.userId,me.userId,true)
            }
            item(span = { GridItemSpan(3) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (savedTab) OutlinedButton(onClick = { savedTab = false }, modifier = Modifier.weight(1f)) { Text("Posts") }
                    else Button(onClick = { savedTab = false }, modifier = Modifier.weight(1f)) { Text("Posts") }
                    if (savedTab) Button(onClick = { savedTab = true }, modifier = Modifier.weight(1f)) { Text("Saved") }
                    else OutlinedButton(onClick = { savedTab = true }, modifier = Modifier.weight(1f)) { Text("Saved") }
                }
            }
            if (displayedPosts.isEmpty()) {
                item(span = { GridItemSpan(3) }) {
                    if (savedTab) Text("No saved posts yet", modifier = Modifier.padding(20.dp))
                    else EmptyStateCard(
                        title = "No posts yet",
                        subtitle = "Capture your favorite moments to fill your grid.",
                        actionLabel = "Share a Post",
                        onAction = onCreatePost
                    )
                }
            } else {
                items(displayedPosts, key = { it.id }) { post ->
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .clickable {
                                if (onOpenPost != null) onOpenPost(post.id) else selectedPost = post
                            }
                    ) {
                        if (post.mediaType == "video") Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("▶ Clip") }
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

    if (showRequests) AlertDialog(onDismissRequest = { if (!responding) showRequests = false }, title = { Text("Follow requests") },
        text = {
            val ids = requests.orEmpty().toList()
            if (ids.isEmpty()) Text(if (requests == null) "Could not load requests" else "No pending requests")
            else androidx.compose.foundation.lazy.LazyColumn(Modifier.height(260.dp)) {
                items(ids.size) { index ->
                    val uid = ids[index]
                    val user = directory.firstOrNull { it.userId == uid }
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(user?.fullName ?: "For You user")
                        Row {
                            TextButton(enabled = !responding, onClick = { responding = true; scope.launch {
                                followRepo.respond(me.userId, uid, true).onFailure { viewModel.showToast("Could not accept request") }
                                responding = false
                            } }) { Text("Accept") }
                            TextButton(enabled = !responding, onClick = { responding = true; scope.launch {
                                followRepo.respond(me.userId, uid, false).onFailure { viewModel.showToast("Could not decline request") }
                                responding = false
                            } }) { Text("Decline") }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { showRequests = false }, enabled = !responding) { Text("Close") } })
    selectedPost?.let { post ->
        AlertDialog(
            onDismissRequest = { selectedPost = null },
            containerColor = Color.White,
            title = { Text(me.fullName, color = SoftLoveDarkText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (post.mediaUrls.isNotEmpty()) {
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

@Composable
private fun ProfileStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = SoftLoveDarkText)
        Text(label, style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
    }
}

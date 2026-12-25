package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UserProfile
import com.example.data.model.UiState
import com.example.ui.MainViewModel

@Composable
fun PostDetailScreen(postId: String, me: UserProfile, viewModel: MainViewModel, onBack: () -> Unit, onOpenProfile: (String) -> Unit) {
    BackHandler { onBack() }
    val feed by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val friends by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val friendIds = viewModel.friendUidsFrom(friends)
    val context = LocalContext.current
    val post = (feed as? UiState.Success)?.data?.firstOrNull {
        it.id == postId && it.authorId !in blocked.map { b -> b.blockedUid } &&
        (it.authorId == me.userId || it.audience == "public" || (it.audience == "friends" && it.authorId in friendIds))
    }
    var comments by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Color(0xFFF4F1EA)).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        TextButton(onClick = onBack) { Text("‹ Back") }
        when {
            feed is UiState.Loading -> CircularProgressIndicator()
            post == null -> Text("Post unavailable", modifier = Modifier.padding(18.dp))
            else -> {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    com.example.ui.components.UserAvatar(post.authorName, post.authorPhotoUrl)
                    TextButton(onClick = { onOpenProfile(post.authorId) }) { Text("@${post.authorUsername}") }
                }
                post.mediaUrls.firstOrNull()?.let { if (post.mediaType == "video") PostVideoPlayer(it, Modifier.fillMaxWidth().aspectRatio(4f/5f)) else com.example.ui.components.MediaImage(it, post.caption, Modifier.fillMaxWidth().aspectRatio(1f)) }
                Text(post.caption, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 12.dp))
                Text("${post.likesCount} likes")
                TextButton(onClick = { comments = true }) { Text("View ${post.commentsCount} comments") }
                if (post.audience != "private") TextButton(onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "https://for-you-f6027.web.app/post/${post.id}") }
                    context.startActivity(Intent.createChooser(intent, "Share post"))
                }) { Text("Share post") }
            }
        }
    }
    if (comments && post != null) CommentsSheet(post, me, viewModel) { comments = false }
}

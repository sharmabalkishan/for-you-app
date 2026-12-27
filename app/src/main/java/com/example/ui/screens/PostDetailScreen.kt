package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import com.example.core.PostLinks
import com.example.data.model.Post
import com.example.data.model.Story
import com.example.data.model.StoryV2
import com.example.data.model.UserProfile
import com.example.data.model.UiState
import com.example.ui.MainViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun PostDetailScreen(postId: String, me: UserProfile, viewModel: MainViewModel, onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenStory: (List<Story>, Int) -> Unit = { _, _ -> },
    onOpenStoryV2: (List<StoryV2>, Int) -> Unit = { _, _ -> },
    initialMediaPage:Int=0
) {
    BackHandler { onBack() }
    var retry by remember(postId) { mutableIntStateOf(0) }
    val source = remember(postId, retry, me.userId) {
        if (!PostLinks.validId(postId)) flowOf<UiState<Post?>>(UiState.Success(null))
        else viewModel.socialRepo.observePostById(postId)
            .map<Post?, UiState<Post?>> { UiState.Success(it) }
            .catch { emit(UiState.Error("This post isn't available or could not be loaded.")) }
    }
    val state by source.collectAsStateWithLifecycle(initialValue = UiState.Loading)
    val feedFriends by viewModel.feedFriendIdsState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val saved by viewModel.savedPostIdsState.collectAsStateWithLifecycle()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val following by viewModel.followingIdsState.collectAsStateWithLifecycle()
    val stories by viewModel.storiesState.collectAsStateWithLifecycle()
    val v2Stories by viewModel.storyTrayV2State.collectAsStateWithLifecycle()
    val seenV2 by viewModel.storyTraySeenIdsState.collectAsStateWithLifecycle()
    val blockedIds = blocked.map { it.blockedUid }.toSet()
    val post = (state as? UiState.Success)?.data?.takeIf {
        it.id==postId && com.example.core.PostAccessPolicy.accessible(it, me.userId, feedFriends, blockedIds)
    }
    val analytics = remember(viewModel){com.example.data.repository.ProfileAnalyticsRepository(viewModel.socialRepo.firestoreDb)}
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val lifecycleState by owner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    LaunchedEffect(me.userId,post?.id,post?.audience,lifecycleState){
        if(lifecycleState==androidx.lifecycle.Lifecycle.State.RESUMED)post?.let{
            com.example.data.repository.ProfileRepository(viewModel.socialRepo.firestoreDb).recordOpen(me.userId,it)
            analytics.record(me.userId,it)
        }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var comments by remember { mutableStateOf(false) }
    var share by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Color.White).safeDrawingPadding().verticalScroll(rememberScrollState())) {
        TextButton(onClick = onBack) { Text("‹ Back to For You") }
        when {
            state is UiState.Loading -> CircularProgressIndicator(Modifier.padding(20.dp))
            post == null -> Column(Modifier.padding(20.dp)) {
                Text("This post isn't available", style = MaterialTheme.typography.titleLarge)
                Text("It may have been deleted, restricted, or could not be loaded.")
                TextButton(onClick = { retry++ }) { Text("Retry") }
            }
            else -> {
                val activeV2 = v2Stories.filter { it.isActive() && it.authorId !in blocked.map { b -> b.blockedUid } }
                val activeLegacy = stories.filter { it.expiresAtMillis > System.currentTimeMillis() &&
                    it.authorId !in blocked.map { b -> b.blockedUid } &&
                    (it.authorId == me.userId || it.audience == "public" || (it.audience == "friends" && it.authorId in feedFriends)) }
                PostFeedCard(post, me, post.id in saved, viewModel,
                    onPostTapped = {}, onOpenComments = { comments = true },
                    onOpenProfile = { onOpenProfile(post.authorId) },
                    onCopyLink = {
                        if (post.audience == "private") viewModel.showToast("Private posts cannot be shared.")
                        else {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("For You Post", PostLinks.url(post.id)))
                            viewModel.showToast("Link copied")
                            scope.launch { viewModel.socialRepo.recordPostShare(post.id).onFailure { viewModel.showToast("Link copied; share count could not sync") } }
                        }
                    },
                    onShare = { share = true }, onReport = { report = true }, onDelete = { delete = true },
                    isFollowing = post.authorId in following.orEmpty(),
                    authorEntry = directory.firstOrNull { it.userId == post.authorId },
                    onMention = { handle -> directory.firstOrNull { it.username.equals(handle, true) }?.let { onOpenProfile(it.userId) } ?: viewModel.showToast("Profile unavailable") },
                    hasActiveStory = activeV2.any { it.authorId == post.authorId } || activeLegacy.any { it.authorId == post.authorId },
                    storySeen = activeV2.any { it.authorId == post.authorId } &&
                        activeV2.filter { it.authorId == post.authorId }.all { it.id in seenV2 } &&
                        activeLegacy.none { it.authorId == post.authorId },
                    onOpenAuthorAvatar = {
                        val unseen = activeV2.indexOfFirst { it.authorId == post.authorId && it.isActive() && it.id !in seenV2 }
                        val vi = if (unseen >= 0) unseen else activeV2.indexOfFirst { it.authorId == post.authorId && it.isActive() }
                        val li = activeLegacy.indexOfFirst { it.authorId == post.authorId && it.expiresAtMillis > System.currentTimeMillis() }
                        when {
                            vi >= 0 -> onOpenStoryV2(activeV2, vi)
                            li >= 0 -> onOpenStory(activeLegacy, li)
                            else -> onOpenProfile(post.authorId)
                        }
                    }, autoPlayVideo = lifecycleState==androidx.lifecycle.Lifecycle.State.RESUMED && !comments && !share && !delete && !report,
                    initialMediaPage=initialMediaPage
                )
            }
        }
    }
    if (post != null) {
        if (comments) CommentsSheet(post, me, viewModel) { comments = false }
        if (share) PostShareSheet(post, me, viewModel) { share = false }
        if (delete) AlertDialog(onDismissRequest = { delete = false }, title = { Text("Delete post?") },
            confirmButton = { TextButton(onClick = { delete = false; scope.launch {
                viewModel.socialRepo.deletePost(post.id).onSuccess { onBack() }.onFailure { viewModel.showToast("Could not delete post") }
            } }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { delete = false }) { Text("Cancel") } })
        if (report) AlertDialog(onDismissRequest = { report = false }, title = { Text("Report post") },
            text = { OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Reason") }) },
            confirmButton = { TextButton(enabled = reason.isNotBlank(), onClick = { report = false; scope.launch {
                viewModel.socialRepo.submitReport("post", post.id, reason).onSuccess { viewModel.showToast("Report submitted") }.onFailure { viewModel.showToast("Could not submit report") }
            } }) { Text("Submit") } }, dismissButton = { TextButton(onClick = { report = false }) { Text("Cancel") } })
    }
}

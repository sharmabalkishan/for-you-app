package com.example.ui.screens

import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.core.FeedEngagement
import com.example.core.PostLikeRead
import com.example.core.PostLikePolicy
import com.example.core.CommentThreadPolicy
import com.example.core.CommentThreadNode
import com.example.data.repository.CommentStreamState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.DiscoveryPolicy
import com.example.core.FeedMediaPolicy
import com.example.core.CarouselMediaPolicy
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalView
import com.example.core.FeedViewportPolicy
import com.example.core.VisibleFeedItem
import com.example.core.MediaUtils
import com.example.data.model.AiCompanions
import com.example.data.model.Post
import com.example.data.model.PostComment
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.AiBotBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.theme.SoftLoveBackground
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveGradient
import com.example.ui.theme.SoftLoveLightPink
import com.example.ui.theme.SoftLovePrimaryPink
import com.example.ui.theme.SoftLoveSecondaryText
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.ProfileAnalyticsPolicy
import com.example.data.repository.ProfileAnalyticsRepository

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    onCreatePost: () -> Unit,
    onOpenStory: (List<Story>, Int) -> Unit,
    onOpenProfile: (String) -> Unit,
    openPostId: String? = null,
    onPostOpened: () -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    clipsOnly: Boolean = false,
    onComposeStory: (() -> Unit)? = null,
    onOpenStoryV2: (List<com.example.data.model.StoryV2>, Int) -> Unit = { _, _ -> },
    onOpenPostDetail:(String,Int)->Unit = {_,_->}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val postsState by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val refreshGeneration by viewModel.feedRefreshGeneration.collectAsStateWithLifecycle()
    val followingIds by viewModel.followingIdsState.collectAsStateWithLifecycle()
    val stories by viewModel.storiesState.collectAsStateWithLifecycle()
    val storyError by viewModel.storyError.collectAsStateWithLifecycle()
    val savedIds by viewModel.savedPostIdsState.collectAsStateWithLifecycle()
    val hiddenIds by viewModel.hiddenPostIdsState.collectAsStateWithLifecycle()
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val feedFriends by viewModel.feedFriendIdsState.collectAsStateWithLifecycle()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()

    LaunchedEffect(openPostId) {
        val requestedId = openPostId ?: return@LaunchedEffect
        if(com.example.core.PostLinks.validId(requestedId))onOpenPostDetail(requestedId,0)
        else viewModel.showToast("This post is not available.")
        onPostOpened()
    }

    val storyV2Repo = viewModel.storyV2Repo
    val friendUids = feedFriends
    val blockedUids = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }

    val v2Stories by viewModel.storyTrayV2State.collectAsStateWithLifecycle()
    val mutedFlow = remember(me.userId){storyV2Repo.muted(me.userId)}
    val mutedV2 by mutedFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    var commentTargetPost by remember { mutableStateOf<Post?>(null) }
    var shareTargetPost by remember { mutableStateOf<Post?>(null) }
    var deleteTargetPost by remember { mutableStateOf<Post?>(null) }
    var reportTargetPost by remember { mutableStateOf<Post?>(null) }
    var reportReason by remember { mutableStateOf("Spam or inappropriate content") }

    // Zero-permission Photo Picker for adding a 24h story
    var storyCaptionDialogUri by remember { mutableStateOf<String?>(null) }
    var storyCaption by remember { mutableStateOf("") }
    var storyAudience by rememberSaveable { mutableStateOf("friends") }
    var uploadingStory by remember { mutableStateOf(false) }

    val storyPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = MediaUtils.compressUriToDataUri(context, uri, maxDimension = 720, quality = 70)
                res.onSuccess { storyCaptionDialogUri = it }
                    .onFailure { viewModel.showToast("Could not load story image.") }
            }
        }
    }

    var storyClock by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { delay(30_000); storyClock = System.currentTimeMillis() }
    }
    var seenStoryIds by rememberSaveable(me.userId) { mutableStateOf(arrayListOf<String>()) }
    val visibleStories = remember(stories, friendUids, blockedUids, me.userId, storyClock) {
        stories.filter { it.expiresAtMillis > storyClock &&
            it.authorId !in blockedUids &&
                (it.authorId == me.userId || it.audience == "public" || (it.audience == "friends" && it.authorId in friendUids))
        }.sortedBy { it.createdAt?.toDate()?.time ?: 0L }.groupBy { it.authorId }.values.flatten()
    }
    val activeV2Stories = remember(v2Stories, blockedUids, storyClock) {
        v2Stories.filter { it.authorId !in blockedUids && it.isActive(storyClock) }
            .distinctBy { it.id }
            .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            .groupBy { it.authorId }.values.flatten()
    }
    val activeStoryAuthors = remember(visibleStories, activeV2Stories) {
        (visibleStories.map { it.authorId } + activeV2Stories.map { it.authorId }).toSet()
    }
    val trayAuthors = remember(activeV2Stories, visibleStories, mutedV2, me.userId) {
        (activeV2Stories.map { it.authorId } + visibleStories.map { it.authorId })
            .distinct().filter { it != me.userId && it !in mutedV2 }
    }
    val ownActive = me.userId in activeStoryAuthors
    val allSeenV2 by viewModel.storyTraySeenIdsState.collectAsStateWithLifecycle()
    fun hasUnseen(author: String): Boolean =
        activeV2Stories.any { it.authorId == author && it.id !in allSeenV2 } ||
            visibleStories.any { it.authorId == author && it.id !in seenStoryIds }
    fun openAuthorStory(author: String): Boolean {
        val now = System.currentTimeMillis()
        val v2 = activeV2Stories.filter { it.isActive(now) }
        val firstUnseen = v2.indexOfFirst { it.authorId == author && it.id !in allSeenV2 }
        val v2Index = if(author!=me.userId && firstUnseen>=0)firstUnseen else v2.indexOfFirst { it.authorId == author }
        if (v2Index >= 0) {
            onOpenStoryV2(v2, v2Index)
            return true
        }
        val legacy = visibleStories.filter { it.expiresAtMillis > now }
        val index = legacy.indexOfFirst { it.authorId == author }
        if (index < 0) return false
        seenStoryIds = ArrayList((seenStoryIds + legacy[index].id).distinct())
        onOpenStory(legacy, index)
        return true
    }
    fun openStories(author: String) {
        val index = visibleStories.indexOfFirst { it.authorId == author }
        if (index >= 0) {
            seenStoryIds = ArrayList((seenStoryIds + visibleStories[index].id).distinct())
            onOpenStory(visibleStories, index)
        }
    }
    fun addStory() = storyPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    var selectedHashtag by rememberSaveable { mutableStateOf<String?>(null) }
    var clipModeName by rememberSaveable(me.userId){mutableStateOf(DiscoveryPolicy.ClipMode.FOR_YOU.name)}
    val clipMode=DiscoveryPolicy.ClipMode.valueOf(clipModeName)
    val privateAuthors=remember(directory){directory.filter{it.privateProfile}.map{it.userId}.toSet()}
    val knownAuthors=remember(directory){directory.map{it.userId}.toSet()}
    val eligiblePosts=remember(postsState,hiddenIds,blockedUids,feedFriends,me.userId,clipsOnly,selectedHashtag,clipMode,followingIds,privateAuthors,knownAuthors){
        val all=(postsState as? UiState.Success)?.data.orEmpty()
        val visible=if(clipsOnly)DiscoveryPolicy.clips(all,clipMode,me.userId,feedFriends,hiddenIds,blockedUids,privateAuthors,followingIds.orEmpty())
            .filter{clipMode!=DiscoveryPolicy.ClipMode.FOR_YOU||it.authorId in knownAuthors}
            else all.filter{DiscoveryPolicy.visible(it,me.userId,feedFriends,hiddenIds,blockedUids)}
        visible.filter{post->selectedHashtag?.let{DiscoveryPolicy.normalized(it) in DiscoveryPolicy.hashtags(post.caption)}?:true}.distinctBy{it.id}
    }
    val clipIds=remember(eligiblePosts){eligiblePosts.map{it.id}.toSet()}
    val clipRanking=remember(clipIds,refreshGeneration,clipMode,followingIds,clipsOnly){
        if(clipsOnly&&clipMode==DiscoveryPolicy.ClipMode.FOR_YOU)DiscoveryPolicy.ranked(DiscoveryPolicy.recent(eligiblePosts).take(500),followingIds.orEmpty(),System.currentTimeMillis())
        else eligiblePosts
    }
    var stableClipIds by remember(me.userId,clipMode,refreshGeneration,selectedHashtag,clipsOnly){mutableStateOf(emptyList<String>())}
    val orderedClipIds=if(clipsOnly)DiscoveryPolicy.ordered(stableClipIds,clipRanking)else emptyList()
    SideEffect{if(clipsOnly&&stableClipIds!=orderedClipIds)stableClipIds=orderedClipIds}
    val filteredPosts=remember(eligiblePosts,orderedClipIds,clipsOnly){
        if(!clipsOnly)eligiblePosts else {val index=eligiblePosts.associateBy{it.id};orderedClipIds.mapNotNull{index[it]}}
    }
    val activeMediaPages=remember(me.userId){mutableStateMapOf<String,Int>()}
    val videoPostIds=filteredPosts.filter{CarouselMediaPolicy.kindAt(it,activeMediaPages[it.id]?:0)=="video"}.map{it.id}.toSet()
    val primaryVideoId by remember(listState, videoPostIds) {
        derivedStateOf {
            val layout = listState.layoutInfo
            FeedViewportPolicy.select(
                layout.visibleItemsInfo.mapNotNull { item ->
                    (item.key as? String)?.takeIf { it in videoPostIds }?.let { VisibleFeedItem(it, item.offset, item.size) }
                }, layout.viewportStartOffset, layout.viewportEndOffset
            )
        }
    }
    val mediaObscured = commentTargetPost != null || shareTargetPost != null ||
        deleteTargetPost != null || reportTargetPost != null || storyCaptionDialogUri != null
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val analytics = remember(viewModel) { ProfileAnalyticsRepository(viewModel.socialRepo.firestoreDb) }
    val eligible = remember(filteredPosts, me.userId) {
        filteredPosts.filter { it.audience == "public" && it.authorId != me.userId }.associateBy { it.id }
    }
    // Stay on a visible card for one second; don't record a quick fling or background app.
    LaunchedEffect(listState, eligible, me.userId, mediaObscured, lifecycleState) {
        if (mediaObscured || lifecycleState != Lifecycle.State.RESUMED) return@LaunchedEffect
        snapshotFlow {
            val layout = listState.layoutInfo
            layout.visibleItemsInfo.mapNotNull { item ->
                (item.key as? String)?.takeIf { it in eligible &&
                    ProfileAnalyticsPolicy.qualifies(item.offset, item.size, layout.viewportStartOffset, layout.viewportEndOffset) }
            }.toSet()
        }.distinctUntilChanged().collectLatest { visible ->
            delay(ProfileAnalyticsPolicy.DWELL_MS)
            if (lifecycle.currentState == Lifecycle.State.RESUMED) visible.forEach { id ->
                eligible[id]?.let { analytics.record(me.userId, it) }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.White)){
    if(clipsOnly){
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
            listOf(DiscoveryPolicy.ClipMode.FOR_YOU to "For You",DiscoveryPolicy.ClipMode.FOLLOWING to "Following",DiscoveryPolicy.ClipMode.RECENT to "Recent").forEach{(mode,label)->
                FilterChip(selected=clipMode==mode,onClick={
                    if(clipMode!=mode){clipModeName=mode.name;selectedHashtag=null;scope.launch{listState.scrollToItem(0)}}
                },label={Text(label)},modifier=Modifier.testTag("clips_mode_"+mode.name.lowercase()))
            }
        }
        selectedHashtag?.let{tag->
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
                Text(tag,modifier=Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                TextButton(onClick={selectedHashtag=null;scope.launch{listState.scrollToItem(0)}}){Text("Clear")}
            }
        }
    }
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = if(clipsOnly)viewModel::refreshDiscovery else viewModel::refreshHome,
        modifier = Modifier.weight(1f).fillMaxWidth().background(Color.White),
        contentAlignment = Alignment.TopCenter
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(bottom = if(clipsOnly) 0.dp else 16.dp),
            flingBehavior = if(clipsOnly) rememberSnapFlingBehavior(lazyListState=listState) else ScrollableDefaults.flingBehavior(),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            if (!clipsOnly) item(key = "feed_story_tray") {
                Column {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "your_story") {
                            Column(
                                Modifier.width(76.dp).testTag("your_story_button").combinedClickable(
                                    onClick = { if (!openAuthorStory(me.userId)) { if (onComposeStory != null) onComposeStory() else addStory() } },
                                    onLongClick = { if (onComposeStory != null) onComposeStory() else addStory() }
                                ),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(contentAlignment = Alignment.BottomEnd) {
                                    UserAvatar(me.fullName, me.photoUrl, size = 60.dp, showStoryRing = ownActive, storySeen = ownActive && !hasUnseen(me.userId))
                                    Box(
                                        Modifier.size(22.dp).clip(CircleShape).background(SoftLoveDeepPink)
                                            .border(2.dp, Color.White, CircleShape).clickable {
                                                if (onComposeStory != null) onComposeStory() else addStory()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) { Icon(Icons.Filled.Add, "Add story", tint = Color.White, modifier = Modifier.size(14.dp)) }
                                }
                                Spacer(Modifier.height(5.dp))
                                Text("Your story", fontSize = 11.sp, color = SoftLoveDarkText, maxLines = 1)
                            }
                        }
                        items(trayAuthors, key = { it }) { author ->
                            val v2 = activeV2Stories.firstOrNull { it.authorId == author }
                            val old = visibleStories.firstOrNull { it.authorId == author }
                            val name = v2?.authorName ?: old?.authorName.orEmpty()
                            val handle = v2?.authorUsername ?: old?.authorUsername.orEmpty()
                            val avatar = v2?.authorAvatar ?: old?.authorPhotoUrl.orEmpty()
                            Column(Modifier.width(76.dp).clickable { if (!openAuthorStory(author)) onOpenProfile(author) },
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                UserAvatar(name, avatar, size = 60.dp, showStoryRing = true, storySeen = !hasUnseen(author))
                                Spacer(Modifier.height(5.dp))
                                Text(handle.ifBlank { name }, fontSize = 11.sp, color = SoftLoveDarkText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    HorizontalDivider(color = Color(0xFFF0EDE9))
                }
            }
            if (!clipsOnly && storyError != null) item(key = "story_error") {
                TextButton(onClick = viewModel::refreshHome) { Text(storyError.orEmpty()) }
            }

            if(!clipsOnly)selectedHashtag?.let { tag -> item(key = "hashtag_filter") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tag, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    TextButton(onClick = { selectedHashtag = null }) { Text("Clear") }
                }
            } }

            // Media-only social feed
            when (val state = postsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = SoftLoveDeepPink)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        EmptyStateCard(
                            title = "Could not load feed",
                            subtitle = state.message,
                            actionLabel = "Retry",
                            onAction = if(clipsOnly)viewModel::refreshDiscovery else viewModel::refreshHome
                        )
                    }
                }
                is UiState.Success -> {
                    val filtered = filteredPosts
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = if (clipsOnly) "No clips yet" else "No posts yet",
                                subtitle = if(!clipsOnly)"Create a post or connect with people to see their latest moments."
                                    else if(clipMode==DiscoveryPolicy.ClipMode.FOLLOWING&&followingIds==null)"Following is syncing. Refresh to retry."
                                    else if(clipMode==DiscoveryPolicy.ClipMode.FOLLOWING)"Clips from accounts you follow will appear here when you have access."
                                    else if(clipMode==DiscoveryPolicy.ClipMode.FOR_YOU)"New public clips from discoverable profiles will appear here."
                                    else "Shared videos will appear here.",
                                actionLabel = if(clipsOnly&&clipMode!=DiscoveryPolicy.ClipMode.RECENT)"Refresh clips" else "Create First Post",
                                onAction = if(clipsOnly&&clipMode!=DiscoveryPolicy.ClipMode.RECENT)viewModel::refreshDiscovery else onCreatePost
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { post ->
                            PostFeedCard(
                                post = post,
                                viewer = me,
                                isSaved = post.id in savedIds,
                                viewModel = viewModel,
                                autoPlayVideo = !mediaObscured && lifecycleState == Lifecycle.State.RESUMED && primaryVideoId == post.id && (!clipsOnly||!listState.isScrollInProgress),
                                cardModifier = if(clipsOnly) Modifier.fillParentMaxHeight() else Modifier,
                                clipPage = clipsOnly,
                                onPostTapped = { onOpenPostDetail(post.id,0) },
                                onMediaTapped = { page -> onOpenPostDetail(post.id,page) },
                                onMediaPageChanged = { page -> if(page==null)activeMediaPages.remove(post.id)else activeMediaPages[post.id]=page },
                                onOpenComments = { commentTargetPost = post },
                                onOpenProfile = { onOpenProfile(post.authorId) },
                                onMention = { handle -> directory.firstOrNull { it.username.equals(handle, true) }?.let { onOpenProfile(it.userId) } ?: viewModel.showToast("Profile unavailable") },
                                onHashtag = { selectedHashtag = it;if(clipsOnly)scope.launch{listState.scrollToItem(0)} },
                                hasActiveStory = post.authorId in activeStoryAuthors,
                                isFollowing = post.authorId in followingIds.orEmpty(),
                                authorEntry = directory.firstOrNull { it.userId == post.authorId },
                                storySeen = post.authorId in activeStoryAuthors && !hasUnseen(post.authorId),
                                onOpenAuthorAvatar = { if (!openAuthorStory(post.authorId)) onOpenProfile(post.authorId) },
                                onCopyLink = {
                                    if (post.audience == "private") viewModel.showToast("Private posts cannot be shared.")
                                    else {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("For You Post", com.example.core.PostLinks.url(post.id)))
                                    viewModel.showToast("Link copied")
                                    scope.launch { viewModel.socialRepo.recordPostShare(post.id).onFailure { viewModel.showToast("Link copied; share count could not sync") } }
                                    }
                                },
                                onShare = { shareTargetPost = post },
                                onReport = { reportTargetPost = post },
                                onDelete = { deleteTargetPost = post }
                            )
                        }
                    }
                }
            }
        }
    }

    } // pull-to-refresh container
    } // feed or clip controls

    // Story caption confirm dialog
    if (storyCaptionDialogUri != null) {
        AlertDialog(
            onDismissRequest = { if (!uploadingStory) storyCaptionDialogUri = null },
            containerColor = Color.White,
            title = { Text("Share to Your Story", color = SoftLoveDarkText) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MediaImage(
                        mediaUrl = storyCaptionDialogUri.orEmpty(),
                        contentDescription = "Story preview",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { storyAudience = "friends" }) { Text(if (storyAudience == "friends") "✓ Friends" else "Friends") }
                        TextButton(onClick = { storyAudience = "public" }) { Text(if (storyAudience == "public") "✓ Public" else "Public") }
                    }
                    Text(if (storyAudience == "friends") "Accepted friends can see this story." else "Signed-in For You users can see this story.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = storyCaption,
                        onValueChange = { storyCaption = it },
                        label = { Text("Caption (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Disappears automatically after 24 hours.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLoveSecondaryText
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !uploadingStory,
                    onClick = {
                        val uriData = storyCaptionDialogUri ?: return@TextButton
                        uploadingStory = true
                        scope.launch {
                            val res = viewModel.socialRepo.createStory(me, uriData, storyCaption, storyAudience)
                            uploadingStory = false
                            storyCaptionDialogUri = null
                            storyCaption = ""
                            res.onSuccess { viewModel.showToast("Story shared!") }
                                .onFailure { viewModel.showToast(it.localizedMessage ?: "Failed to share story.") }
                        }
                    }
                ) { Text(if (uploadingStory) "Sharing..." else "Share", color = SoftLoveDeepPink) }
            },
            dismissButton = {
                TextButton(onClick = { storyCaptionDialogUri = null }) { Text("Cancel") }
            }
        )
    }

    shareTargetPost?.let { post -> PostShareSheet(post, me, viewModel) { shareTargetPost = null } }

    // Comments modal bottom sheet
    commentTargetPost?.let { post ->
        CommentsSheet(
            post = post,
            me = me,
            viewModel = viewModel,
            onDismiss = { commentTargetPost = null }
        )
    }

    // Delete post confirmation
    deleteTargetPost?.let { post ->
        AlertDialog(
            onDismissRequest = { deleteTargetPost = null },
            containerColor = Color.White,
            title = { Text("Delete Post?", color = SoftLoveDarkText) },
            text = { Text("This will permanently remove your post from the feed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTargetPost = null
                        scope.launch {
                            viewModel.socialRepo.deletePost(post.id)
                                .onSuccess { viewModel.showToast("Post deleted.") }
                                .onFailure { viewModel.showToast("Failed to delete post.") }
                        }
                    }
                ) { Text("Delete", color = SoftLoveDeepPink) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTargetPost = null }) { Text("Cancel") }
            }
        )
    }

    // Report post dialog
    reportTargetPost?.let { post ->
        AlertDialog(
            onDismissRequest = { reportTargetPost = null },
            containerColor = Color.White,
            title = { Text("Report Post", color = SoftLoveDarkText) },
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
                                .onSuccess { viewModel.showToast("Report submitted. Thank you.") }
                                .onFailure { viewModel.showToast("Could not submit report.") }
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
private fun FeedCountAction(icon: ImageVector, label: String, count: Long, modifier: Modifier,
                            tint: Color = SoftLoveDarkText, enabled: Boolean = true, onClick: () -> Unit) {
    Row(modifier.height(48.dp).clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, label, tint = if (enabled) tint else SoftLoveSecondaryText, modifier = Modifier.size(23.dp))
        Text(FeedEngagement.compact(count), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            color = if (enabled) tint else SoftLoveSecondaryText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun PostFeedCard(
    post: Post,
    viewer: UserProfile,
    isSaved: Boolean,
    viewModel: MainViewModel,
    onPostTapped: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenProfile: () -> Unit,
    onCopyLink: () -> Unit,
    onShare: () -> Unit,
    onReport: () -> Unit,
    onDelete: () -> Unit,
    hasActiveStory: Boolean = false,
    onOpenAuthorAvatar: () -> Unit = onOpenProfile,
    autoPlayVideo: Boolean = false,
    storySeen: Boolean = false,
    isFollowing: Boolean = false,
    authorEntry: com.example.data.model.DirectoryEntry? = null,
    onMention: (String) -> Unit = {},
    onHashtag: (String) -> Unit = {},
    cardModifier:Modifier=Modifier,
    clipPage:Boolean=false,
    initialMediaPage:Int=0,
    onMediaTapped:(Int)->Unit = {onPostTapped()},
    onMediaPageChanged:(Int?)->Unit = {}
) {
    if (!FeedMediaPolicy.hasSupportedMedia(post)) return
    val scope = rememberCoroutineScope()
    val likesFlow = remember(viewModel,viewer.userId,post.id){viewModel.feedLikeRead(post.id)}
    val actualLikes by likesFlow.collectAsStateWithLifecycle()
    val likeGeneration by viewModel.feedRefreshGeneration.collectAsStateWithLifecycle()
    val likeActions by viewModel.feedLikeActions.collectAsStateWithLifecycle()
    val readLikes=if(actualLikes.generation==likeGeneration)actualLikes else PostLikeRead(null,likeGeneration)
    val likedBy=readLikes.ids.orEmpty()
    val likeAction=likeActions[post.id]
    var likesTimedOut by remember(post.id,viewer.userId,likeGeneration){mutableStateOf(false)}
    LaunchedEffect(readLikes.ids,likeGeneration,post.id){
        likesTimedOut=false
        if(readLikes.ids==null){delay(PostLikePolicy.READ_TIMEOUT_MS);likesTimedOut=true}
    }
    LaunchedEffect(readLikes,likeAction){viewModel.reconcilePostLike(post.id,readLikes)}
    val likeControl=PostLikePolicy.control(readLikes,likeAction,viewer.userId,post.likesCount,likesTimedOut)
    val isLiked=likeControl.liked
    val displayLikeCount=likeControl.count
    val likeInFlight=!likeControl.enabled
    val postReactionsFlow = remember(post.id) { viewModel.socialRepo.observePostReactions(post.id) }
    val postReactions by postReactionsFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val myReaction = postReactions[viewer.userId]

    val repostIds by viewModel.repostIdsState.collectAsStateWithLifecycle()
    val serverReposted = post.id in repostIds.orEmpty()
    var pendingRepost by remember(post.id, viewer.userId) { mutableStateOf<Boolean?>(null) }
    var repostBusy by remember(post.id, viewer.userId) { mutableStateOf(false) }
    val displayReposted = pendingRepost ?: serverReposted
    val displayRepostCount = (post.repostCount + when {
        displayReposted && !serverReposted -> 1L
        !displayReposted && serverReposted -> -1L
        else -> 0L
    }).coerceAtLeast(0L)
    LaunchedEffect(serverReposted, pendingRepost, repostBusy) {
        if (!repostBusy && serverReposted == pendingRepost) pendingRepost = null
    }
    val performRepost: () -> Unit = {
        if (!repostBusy && pendingRepost == null && repostIds != null && post.audience == "public") {
            val desired = !displayReposted
            pendingRepost = desired
            repostBusy = true
            scope.launch {
                viewModel.profileRepo.setRepost(viewer.userId, post, desired)
                    .onSuccess { viewModel.showToast(if (desired) "Reposted to profile" else "Repost removed") }
                    .onFailure { pendingRepost = null; viewModel.showToast(it.localizedMessage ?: "Could not update repost.") }
                repostBusy = false
                // Recover if a listener is disconnected after the transaction completes.
                delay(3500)
                if (pendingRepost == desired) pendingRepost = null
            }
        }
    }
    val pinnedIds by viewModel.pinnedPostsState.collectAsStateWithLifecycle()
    var pinBusy by remember(post.id){mutableStateOf(false)}
    var menuExpanded by remember { mutableStateOf(false) }
    var showLikes by remember(post.id) { mutableStateOf(false) }
    var showPostReactionPicker by remember { mutableStateOf(false) }
    var showHeart by remember(post.id) { mutableStateOf(false) }
    var expandedCaption by rememberSaveable(post.id) { mutableStateOf(false) }
    LaunchedEffect(showHeart) { if (showHeart) { delay(650); showHeart = false } }

    var optimisticSaved by remember(post.id) { mutableStateOf<Boolean?>(null) }
    var saveInFlight by remember(post.id) { mutableStateOf(false) }
    val displaySaved = optimisticSaved ?: isSaved
    LaunchedEffect(isSaved, saveInFlight) { if (!saveInFlight && isSaved == optimisticSaved) optimisticSaved = null }
    val performSave: () -> Unit = {
        if (!saveInFlight) {
            val target = !displaySaved
            optimisticSaved = target
            saveInFlight = true
            scope.launch {
                viewModel.socialRepo.toggleSavePost(post.id, !target)
                    .onSuccess { viewModel.showToast(if (target) "Saved!" else "Removed from saved") }
                    .onFailure { optimisticSaved = null; viewModel.showToast(it.localizedMessage ?: "Could not update saved post.") }
                saveInFlight = false
            }
        }
    }

    val performLike: () -> Unit = {
        if(likeControl.retry)viewModel.retryPostLikes(post.id)
        else if(likeControl.enabled)viewModel.togglePostLike(post,viewer)
    }

    val heartScale by animateFloatAsState(
        targetValue = if (isLiked) 1.18f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "heartScale"
    )

    var mediaInViewport by remember(post.id){mutableStateOf(false)}
    val view=LocalView.current
    val videoActive=autoPlayVideo&&mediaInViewport&&!menuExpanded&&!showLikes&&!showPostReactionPicker
    Surface(
        modifier = cardModifier.fillMaxWidth(),
        color = Color.White
    ) {
        Column {
            // TOP: Avatar, name, username, time, three-dot menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                     .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatar(
                    name = post.authorName,
                    photoUrl = post.authorPhotoUrl,
                    size = 38.dp,
                    showStoryRing = hasActiveStory,
                    storySeen = storySeen,
                    modifier = Modifier.testTag("post_avatar_${post.id}").clickable { onOpenAuthorAvatar() }
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("post_author_${post.id}")
                        .clickable { onOpenProfile() }
                ) {
                    Text(
                        text = "@${post.authorUsername.ifBlank { post.authorName }}",
                        style = MaterialTheme.typography.titleMedium,
                        color = SoftLoveDarkText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val audio = listOf(post.audioArtist, post.audioTitle).filter { it.isNotBlank() }.joinToString(" · ")
                    val audioInfo = audio.ifBlank { if (CarouselMediaPolicy.hasVideo(post)) "Video audio" else "" }
                    val subtitle = audioInfo.ifBlank { post.location }
                    if (subtitle.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Icon(
                                imageVector = if (audioInfo.isNotBlank()) Icons.Filled.MusicNote else Icons.Filled.LocationOn,
                                contentDescription = if (audioInfo.isNotBlank()) "Audio" else "Location",
                                tint = SoftLovePrimaryPink,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = SoftLoveSecondaryText,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (post.authorId != viewer.userId && authorEntry != null) {
                    ProfileFollowButton(viewModel, viewer.userId, authorEntry, compact = true)
                } else if (isFollowing && post.authorId != viewer.userId) {
                    Text("Following", color = SoftLoveSecondaryText, fontSize = 11.sp)
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Post options",
                            tint = SoftLoveSecondaryText
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = Color.White
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (displaySaved) "Unsave Post" else "Save Post") },
                            onClick = {
                                menuExpanded = false
                                performSave()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Copy Link") },
                            onClick = { menuExpanded = false; onCopyLink() }
                        )
                        DropdownMenuItem(
                            text = { Text("Report Post") },
                            onClick = { menuExpanded = false; onReport() }
                        )
                        DropdownMenuItem(
                            text = { Text("Hide Post") },
                            onClick = {
                                menuExpanded = false
                                scope.launch {
                                    viewModel.socialRepo.hidePost(post.id)
                                        .onSuccess { viewModel.showToast("Post hidden from feed.") }
                                        .onFailure { viewModel.showToast(it.localizedMessage ?: "Could not hide post.") }
                                }
                            }
                        )
                        if (post.authorId == viewer.userId) {
                            if(post.audience=="public"||post.id in pinnedIds.orEmpty())DropdownMenuItem(
                                text={Text(if(post.id in pinnedIds.orEmpty())"Unpin from profile" else "Pin to profile")},
                                enabled=pinnedIds!=null&&!pinBusy,
                                onClick={
                                    menuExpanded=false;pinBusy=true
                                    val desired=post.id !in pinnedIds.orEmpty()
                                    scope.launch{
                                        viewModel.profileRepo.setPin(viewer.userId,post,desired)
                                            .onSuccess{viewModel.showToast(if(desired)"Pinned to profile" else "Post unpinned")}
                                            .onFailure{viewModel.showToast(it.message?:"Could not update pin")}
                                        pinBusy=false
                                    }
                                })
                            DropdownMenuItem(
                                text = { Text("Delete Post", color = SoftLoveDeepPink) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Delete, contentDescription = null, tint = SoftLoveDeepPink)
                                },
                                onClick = { menuExpanded = false; onDelete() }
                            )
                        }
                    }
                }
            }

            // CENTER: Media only; use actual photo dimensions rather than a decorative square.
            if (post.mediaUrls.isNotEmpty()) {
                val pagerState = rememberPagerState(initialPage=initialMediaPage.coerceIn(0,post.mediaUrls.lastIndex),pageCount = { post.mediaUrls.size })
                val aspectRatios = remember(post.id, post.mediaUrls) { mutableStateMapOf<Int, Float>() }
                val currentKind=CarouselMediaPolicy.kindAt(post,pagerState.currentPage)
                val currentVideo=currentKind=="video"&&!pagerState.isScrollInProgress&&pagerState.currentPage==pagerState.settledPage
                val mediaRatio = aspectRatios[pagerState.currentPage] ?: if (currentKind == "video") 4f / 5f else 1f
                var videoMuted by remember(post.id, autoPlayVideo,pagerState.settledPage) { mutableStateOf(true) }
                var videoPaused by remember(post.id, autoPlayVideo,pagerState.settledPage) { mutableStateOf(false) }
                LaunchedEffect(pagerState.settledPage,pagerState.isScrollInProgress,mediaInViewport){
                    onMediaPageChanged(if(pagerState.isScrollInProgress||!mediaInViewport)-1 else pagerState.settledPage)
                }
                DisposableEffect(post.id){onDispose{onMediaPageChanged(null)}}
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if(clipPage) Modifier.weight(1f) else Modifier.aspectRatio(mediaRatio))
                        .onGloballyPositioned { coords ->
                            val bounds=coords.boundsInWindow()
                            mediaInViewport=bounds.height>=0.5f*minOf(coords.size.height,view.height).coerceAtLeast(1) && bounds.width>0f
                        }
                        .pointerInput(post.id, isLiked, likeInFlight, likeControl.retry, post.likesCount, likeGeneration, videoActive,currentVideo,pagerState.currentPage) {
                            detectTapGestures(
                                onTap = {
                                    if (currentVideo && videoActive) videoMuted = !videoMuted
                                    else onMediaTapped(pagerState.currentPage)
                                },
                                onDoubleTap = {
                                    if(likeControl.enabled&&!likeControl.retry){
                                        if(!isLiked)viewModel.togglePostLike(post,viewer,onlyLike=true)
                                        showHeart=true
                                    }
                                }
                            )
                        }
                ) {
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        if (CarouselMediaPolicy.kindAt(post,page)=="video") {
                            if (CarouselMediaPolicy.shouldPlay("video",videoActive,!pagerState.isScrollInProgress,page,pagerState.settledPage)) {
                                InlineFeedVideo(post.mediaUrls[page], muted = videoMuted, paused = videoPaused,
                                    modifier = Modifier.fillMaxSize(), onVideoRatio = { aspectRatios[page] = it })
                            } else Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                                if (post.thumbnailUrl.isNotBlank()) MediaImage(mediaUrl = post.thumbnailUrl, contentDescription = "Video preview", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                Icon(Icons.Filled.PlayArrow, "Play clip", tint = Color.White, modifier = Modifier.size(44.dp))
                            }
                        } else PostPinchZoom("${post.id}:$page",Modifier.fillMaxSize()) { PostSlotImage(
                            post = post,index=page,
                            description = "Post photo ${page + 1}",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit,
                            onImageDimensions = { width, height ->
                                if (width > 0 && height > 0) aspectRatios[page] =
                                    (width.toFloat() / height.toFloat()).coerceIn(0.5f, 2.4f)
                            }
                        ) }
                    }
                    if (currentVideo && videoActive) {
                        Row(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            IconButton(onClick = { videoPaused = !videoPaused }, modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = .55f))) {
                                Icon(if (videoPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (videoPaused) "Play" else "Pause", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = { videoMuted = !videoMuted }, modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = .55f))) {
                                Icon(if (videoMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp, if (videoMuted) "Unmute" else "Mute", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    if (showHeart) Icon(Icons.Filled.Favorite, contentDescription = "Liked", tint = Color.White,
                        modifier = Modifier.align(Alignment.Center).size(72.dp))
                    if (post.mediaUrls.size > 1) {
                        Text("${pagerState.currentPage+1}/${post.mediaUrls.size}",color=Color.White,
                            modifier=Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha=.55f)).padding(horizontal=8.dp,vertical=4.dp),
                            style=MaterialTheme.typography.labelSmall)
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.Black.copy(alpha = 0.35f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            repeat(post.mediaUrls.size) { idx ->
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (pagerState.currentPage == idx) Color.White else Color.White.copy(alpha = 0.4f))
                                )
                            }
                        }
                    }
                }
            }

            // Compact, readable engagement row. Counts are live; no synthetic metrics.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(Modifier.weight(1f).height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier.size(width = 32.dp, height = 48.dp)
                            .testTag("like_post_button_${post.id}")
                            .combinedClickable(enabled = !likeInFlight, onClick = performLike, onLongClick = { showPostReactionPicker = true }),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Icon(if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            if (likeControl.retry) "Retry likes" else if (isLiked) "Unlike" else "Like",
                            tint = if (isLiked) SoftLoveDeepPink else SoftLoveDarkText,
                            modifier = Modifier.size(24.dp).scale(heartScale))
                    }
                    Text(if(likeControl.retry)"Retry" else FeedEngagement.compact(displayLikeCount), fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp, color = SoftLoveDarkText, maxLines = 1,
                        modifier = Modifier.clickable { if(likeControl.retry)viewModel.retryPostLikes(post.id)else showLikes = true })
                }
                FeedCountAction(Icons.Filled.ChatBubbleOutline, "Comments", post.commentsCount,
                    Modifier.weight(1f), onClick = onOpenComments)
                FeedCountAction(Icons.Filled.Repeat, if (displayReposted) "Remove repost" else "Repost",
                    displayRepostCount, Modifier.weight(1f),
                    tint = if (displayReposted) SoftLoveDeepPink else SoftLoveDarkText,
                    enabled = post.audience == "public" && repostIds != null && !repostBusy && pendingRepost == null,
                    onClick = performRepost)
                FeedCountAction(Icons.AutoMirrored.Filled.Send, "Send post", post.shareCount,
                    Modifier.weight(1f), enabled = post.audience != "private", onClick = onShare)
                IconButton(onClick = performSave, enabled = !saveInFlight, modifier = Modifier.size(44.dp)) {
                    Icon(if (displaySaved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        if (displaySaved) "Remove bookmark" else "Save post",
                        tint = if (displaySaved) SoftLoveDeepPink else SoftLoveDarkText, modifier = Modifier.size(24.dp))
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 11.dp, end = 11.dp, bottom = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showPostReactionPicker) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("❤️", "😍", "😂", "🥹", "🔥", "👏", "✨").forEach { emoji ->
                            Surface(
                                modifier = Modifier.clickable {
                                    scope.launch {
                                        viewModel.socialRepo.reactToPost(post, viewer, emoji)
                                            .onFailure { viewModel.showToast("Could not add reaction.") }
                                    }
                                    showPostReactionPicker = false
                                },
                                color = if (myReaction == emoji) Color(0xFFFFE0EA) else Color(0xFFF8F1F5),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, if (myReaction == emoji) SoftLoveDeepPink else Color(0xFFEEDDE5))
                            ) {
                                Text(emoji, modifier = Modifier.padding(8.dp), fontSize = 19.sp)
                            }
                        }
                    }
                }
                if (postReactions.isNotEmpty()) {
                    Text(
                        text = postReactions.values.groupingBy { it }.eachCount()
                            .entries.sortedByDescending { it.value }.joinToString("  ") { "${it.key} ${it.value}" },
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftLoveSecondaryText
                    )
                }
                if (post.mediaUrls.isNotEmpty() && post.caption.isNotBlank()) {
                    val caption = if (expandedCaption || post.caption.length <= 90) post.caption else post.caption.take(90) + "…"
                    val richCaption = androidx.compose.ui.text.buildAnnotatedString {
                        pushStringAnnotation("author", post.authorId)
                        pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
                        append("@${post.authorUsername.ifBlank { post.authorName }}")
                        pop(); pop()
                        append("  ")
                        var cursor = 0
                        Regex("[@#][\\p{L}\\p{N}_.]+").findAll(caption).forEach { match ->
                            append(caption.substring(cursor, match.range.first))
                            pushStringAnnotation(if (match.value.startsWith("@")) "mention" else "hashtag", match.value)
                            pushStyle(androidx.compose.ui.text.SpanStyle(color = SoftLoveDeepPink, fontWeight = FontWeight.Medium))
                            append(match.value); pop(); pop()
                            cursor = match.range.last + 1
                        }
                        append(caption.substring(cursor))
                    }
                    androidx.compose.foundation.text.ClickableText(
                        text = richCaption,
                        style = MaterialTheme.typography.bodyMedium.copy(color = SoftLoveDarkText),
                        maxLines = if(clipPage) (if(expandedCaption) 5 else 2) else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis,
                        onClick = { offset ->
                            val annotation = richCaption.getStringAnnotations(offset, offset).firstOrNull()
                            when (annotation?.tag) {
                                "author" -> onOpenProfile()
                                "mention" -> onMention(annotation.item.removePrefix("@"))
                                "hashtag" -> onHashtag(annotation.item)
                                else -> expandedCaption = !expandedCaption
                            }
                        }
                    )
                    if (post.caption.length > 90) Text(if (expandedCaption) "less" else "more",
                        color = SoftLoveSecondaryText, fontSize = 12.sp,
                        modifier = Modifier.clickable { expandedCaption = !expandedCaption })
                }
                if (post.commentsCount > 0) {
                    Text(
                        text = "View all ${post.commentsCount} comments",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftLoveSecondaryText,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clickable { onOpenComments() }
                    )
                }
                Text(MediaUtils.formatRelativeTime(post.createdAt?.toDate()?.time ?: 0L),
                    style = MaterialTheme.typography.labelSmall, color = SoftLoveSecondaryText)
            }
            HorizontalDivider(color = Color(0xFFF0EDE9))
        }
    }
    if (showLikes) {
        val directory by viewModel.directoryState.collectAsStateWithLifecycle()
        val users = directory.filter { it.userId in likedBy }
        AlertDialog(onDismissRequest = { showLikes = false }, title = { Text("Likes") }, text = {
            if(readLikes.ids==null)Column {
                Text(if(likeControl.retry)"Could not sync likes." else "Loading likes…")
                TextButton(onClick={viewModel.retryPostLikes(post.id)},enabled=likeControl.retry){Text("Retry likes")}
            }
            else if (users.isEmpty()) Text(if (likedBy.isEmpty()) "No likes yet" else "No available profiles")
            else LazyColumn(Modifier.height(240.dp)) {
                items(users, key = { it.userId }) { user ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(user.fullName, user.photoUrl, size = 36.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("@${user.username.ifBlank { user.fullName }}")
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { showLikes = false }) { Text("Close") } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommentsSheet(
    post: Post,
    me: UserProfile,
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var retry by remember(post.id,me.userId){androidx.compose.runtime.mutableIntStateOf(0)}
    val commentsFlow=remember(post.id,me.userId,retry){viewModel.socialRepo.observeCommentStream(post.id)}
    val stream by commentsFlow.collectAsStateWithLifecycle(initialValue=CommentStreamState.Loading)
    var lastData by remember(post.id,me.userId){mutableStateOf<CommentStreamState.Data?>(null)}
    LaunchedEffect(stream){
        when(val current=stream){
            is CommentStreamState.Data->lastData=current
            is CommentStreamState.Failure->{if(current.accessDenied)lastData=null;Unit}
            CommentStreamState.Loading->Unit
        }
    }
    val snapshot=if((stream as? CommentStreamState.Failure)?.accessDenied==true)null else (stream as? CommentStreamState.Data)?:lastData
    val comments=snapshot?.comments.orEmpty()
    var input by remember(post.id,me.userId){mutableStateOf("")}
    var sending by remember(post.id,me.userId){mutableStateOf(false)}
    var botBusy by remember(post.id,me.userId){mutableStateOf<String?>(null)}
    var replyTarget by remember(post.id,me.userId){mutableStateOf<PostComment?>(null)}
    var expanded by remember(post.id,me.userId){mutableStateOf(emptySet<String>())}
    val commentIndex=remember(comments){comments.associateBy{it.id}}
    val threadRows=remember(comments){CommentThreadPolicy.rows(comments.map{CommentThreadNode(it.id,it.parentCommentId)})}
    val orderedComments=remember(threadRows,expanded){CommentThreadPolicy.visible(threadRows,expanded)}

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Comments",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SoftLoveDarkText,
                    modifier = Modifier.weight(1f)
                )
                listOf("sanvi" to "Ask Sanvi", "jordan" to "Ask Jordan").forEach { (botId, label) ->
                    TextButton(
                        enabled = botBusy == null && (stream as? CommentStreamState.Failure)?.accessDenied!=true,
                        onClick = {
                            botBusy = botId
                            scope.launch {
                                viewModel.aiRepo.generateAndPostBotComment(me, post, botId)
                                    .onSuccess { viewModel.showToast("${label.removePrefix("Ask ")} commented!") }
                                    .onFailure { err -> viewModel.showToast(err.localizedMessage ?: "Could not add AI comment.") }
                                botBusy = null
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (botBusy == botId) "..." else label,
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLoveDeepPink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            HorizontalDivider(color = SoftLoveBorder)
            if(stream is CommentStreamState.Failure || stream==CommentStreamState.Loading || snapshot?.fromCache==true){
                Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                    if(stream==CommentStreamState.Loading)CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp)
                    Text(
                        when(val current=stream){
                            is CommentStreamState.Failure->if(current.accessDenied)"Comments are unavailable for this post." else "Could not refresh comments."
                            CommentStreamState.Loading->"Loading comments…"
                            is CommentStreamState.Data->if(snapshot?.comments.isNullOrEmpty())"No cached comments. Waiting for server." else "Showing cached comments."
                        },
                        modifier=Modifier.weight(1f).padding(horizontal=6.dp),style=MaterialTheme.typography.bodySmall
                    )
                    TextButton(onClick={retry++}){Text("Retry")}
                }
            }
            if (orderedComments.isEmpty()&&stream is CommentStreamState.Data&&snapshot?.fromCache==false) {
                Text(
                    text = "No comments yet. Say something sweet!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SoftLoveSecondaryText,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else if(orderedComments.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(270.dp),
                    contentPadding = PaddingValues(vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(orderedComments, key = { it.id }) { row ->
                        commentIndex[row.id]?.let{comment->
                            Column{
                                CommentRow(comment=comment,depth=row.depth,post=post,me=me,
                                    viewModel=viewModel,onReply={replyTarget=comment})
                                if(row.directReplies>0){
                                    TextButton(onClick={expanded=if(row.id in expanded)expanded-row.id else expanded+row.id},
                                        modifier=Modifier.padding(start=(row.depth*14+42).dp).testTag("comment_thread_"+row.id)){
                                        Text(if(row.id in expanded)"Hide replies (${row.directReplies})" else "View replies (${row.directReplies})",
                                            style=MaterialTheme.typography.labelMedium,color=SoftLoveSecondaryText)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            replyTarget?.let { target ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SoftLoveLightPink.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Replying to ${target.authorName}" + if (target.botComment) " (AI will reply back)" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLoveDarkText,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLoveDeepPink,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { replyTarget = null }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(600) },
                    placeholder = { Text(if (replyTarget != null) "Write a reply..." else "Write a comment...") },
                    singleLine = true,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SoftLoveDeepPink,
                        unfocusedBorderColor = SoftLoveBorder
                    ),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    enabled = input.isNotBlank() && !sending && (stream as? CommentStreamState.Failure)?.accessDenied!=true,
                    onClick = {
                        sending = true
                        val txt = input.trim()
                        val target = replyTarget
                        input = ""
                        replyTarget = null
                        scope.launch {
                            val res = viewModel.socialRepo.addComment(
                                post = post,
                                me = me,
                                text = txt,
                                parentCommentId = target?.id.orEmpty()
                            )
                            res.onSuccess {
                                target?.let{expanded=expanded+it.id}
                                if (target?.botComment == true) {
                                    viewModel.aiRepo.generateAndPostBotReply(me, post, target, txt)
                                }
                            }.onFailure {
                                if (input.isBlank()) { input = txt; replyTarget = target }
                                viewModel.showToast("Failed to post comment. Please retry.")
                            }
                            sending = false
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send comment",
                        tint = if (input.isNotBlank()) SoftLoveDeepPink else SoftLoveSecondaryText
                    )
                }
            }
        }
    }
}

@Composable
private fun CommentRow(
    comment: PostComment,
    depth: Int,
    post: Post,
    me: UserProfile,
    viewModel: MainViewModel,
    onReply: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val isReply = depth > 0
    val source = remember(post.id, comment.id, me.userId) { viewModel.socialRepo.observeCommentLiked(post.id, comment.id, me.userId) }
    val liked by source.collectAsStateWithLifecycle(initialValue = false)
    var optimistic by remember(comment.id) { mutableStateOf<Boolean?>(null) }
    var count by remember(comment.id) { mutableStateOf<Long?>(null) }
    var busy by remember(comment.id) { mutableStateOf(false) }
    var confirmDelete by remember(comment.id) { mutableStateOf(false) }
    LaunchedEffect(liked, comment.likesCount, busy) { if (!busy && liked == optimistic) { optimistic = null; count = null } }
    val shownLiked = optimistic ?: liked
    val shownCount = count ?: comment.likesCount
    val botAvatar = if (comment.botComment) AiCompanions.byId(comment.botId).avatarRes else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 15).dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        UserAvatar(
            name = comment.authorName,
            photoUrl = if (comment.botComment) "" else comment.authorPhotoUrl,
            drawableRes = botAvatar,
            size = if (isReply) 28.dp else 34.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(comment.authorName, style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
                if (comment.botComment) {
                    AiBotBadge()
                }
                Text(
                    MediaUtils.formatRelativeTime(comment.createdAt?.toDate()?.time ?: 0L),
                    style = MaterialTheme.typography.labelSmall,
                    color = SoftLoveSecondaryText
                )
            }
            Text(comment.text, style = MaterialTheme.typography.bodyMedium, color = SoftLoveDarkText)
            Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Reply",
                style = MaterialTheme.typography.labelSmall,
                color = SoftLoveDeepPink,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clickable(onClick = onReply)
            )
                if (comment.authorId == me.userId || post.authorId == me.userId)
                    TextButton(onClick = { confirmDelete = true }) { Text("Delete", fontSize = 11.sp) }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(enabled = !busy, onClick = {
                val next = !shownLiked
                optimistic = next; count = (shownCount + if (next) 1L else -1L).coerceAtLeast(0L); busy = true
                scope.launch {
                    viewModel.socialRepo.setCommentLike(post.id, comment.id, next).onFailure {
                        optimistic = null; count = null; viewModel.showToast("Could not update comment like")
                    }
                    busy = false
                }
            }) { Icon(if (shownLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, if (shownLiked) "Unlike comment" else "Like comment", tint = if (shownLiked) SoftLoveDeepPink else SoftLoveSecondaryText, modifier = Modifier.size(18.dp)) }
            if (shownCount > 0) Text(shownCount.toString(), fontSize = 11.sp)
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("Delete comment?") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; scope.launch {
            viewModel.socialRepo.deleteComment(post.id, comment.id).onFailure { viewModel.showToast("Could not delete comment") }
        } }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } })
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PostShareSheet(initialPost: Post, me: UserProfile, viewModel: MainViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val friendUids by viewModel.feedFriendIdsState.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val blockedUids = remember(blockedUsers) { blockedUsers.map { it.blockedUid }.toSet() }
    var retry by remember(initialPost.id){androidx.compose.runtime.mutableIntStateOf(0)}
    val liveFlow=remember(initialPost.id,retry){
        viewModel.socialRepo.observePostById(initialPost.id)
    }
    var resolved by remember(initialPost.id,retry){mutableStateOf(false)}
    var live by remember(initialPost.id,retry){mutableStateOf<Post?>(null)}
    LaunchedEffect(liveFlow){
        try{liveFlow.collect{live=it;resolved=true}}
        catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){live=null;resolved=true}
    }
    val post=live?.takeIf{it.id==initialPost.id&&com.example.core.PostAccessPolicy.sharedPreview(it,me.userId,friendUids,blockedUids)}
    if(post==null){
        ModalBottomSheet(onDismissRequest=onDismiss){
            Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                if(!resolved)CircularProgressIndicator()else{
                    Text("Post unavailable or private")
                    TextButton(onClick={retry++}){Text("Retry")}
                }
                TextButton(onClick=onDismiss){Text("Close")}
            }
        }
        return
    }
    val follows by viewModel.followingIdsState.collectAsStateWithLifecycle()
    val profileRepo=viewModel.profileRepo
    val reposted by viewModel.repostIdsState.collectAsStateWithLifecycle()
        var query by remember(post.id) { mutableStateOf("") }
        var sending by remember(post.id) { mutableStateOf(false) }
        val chats by viewModel.chatsState.collectAsStateWithLifecycle()
        val recipients = remember(directory, friendUids, chats, query, blockedUids, follows) {
            val recent = chats.flatMap { it.participantUids }.filter { it != me.userId }.distinct()
            directory.filter { it.userId != me.userId && it.userId !in blockedUids &&
                (it.userId in friendUids || it.userId in recent || it.userId in follows.orEmpty()) &&
                (it.fullName.contains(query, true) || it.username.contains(query, true)) }
                .sortedBy { if (it.userId in recent) recent.indexOf(it.userId) else Int.MAX_VALUE }
        }
        val url = com.example.core.PostLinks.url(post.id)
        ModalBottomSheet(onDismissRequest = { if (!sending) onDismiss() }, containerColor = Color(0xFFFFFCF7)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Share post", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search chats and friends") }, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.fillMaxWidth().height(250.dp)) {
                    items(recipients, key = { it.userId }) { friend ->
                        Row(Modifier.fillMaxWidth().clickable(enabled = !sending && post.audience != "private") {
                            sending = true
                            scope.launch {
                                val chat = viewModel.chatRepo.ensureChat(friend.userId, friend.userId in friendUids)
                                chat.onSuccess { chatId ->
                                    viewModel.chatRepo.sharePost(chatId, friend.userId, post)
                                        .onSuccess { viewModel.socialRepo.recordPostShare(post.id); viewModel.showToast("Shared with ${friend.fullName}"); onDismiss() }
                                        .onFailure { viewModel.showToast(it.localizedMessage ?: "Could not share post.") }
                                }.onFailure { viewModel.showToast(it.localizedMessage ?: "Could not open chat.") }
                                sending = false
                            }
                        }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            UserAvatar(friend.fullName, friend.photoUrl, size = 42.dp)
                            Spacer(Modifier.width(10.dp))
                            Column { Text(friend.fullName); Text("@${friend.username}", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                if(post.audience=="public")TextButton(enabled=!sending&&reposted!=null,onClick={val desired=post.id !in reposted.orEmpty();sending=true;scope.launch{profileRepo.setRepost(me.userId,post,desired).onSuccess{viewModel.showToast(if(desired)"Reposted to profile" else "Repost removed");onDismiss()}.onFailure{viewModel.showToast(it.message?:"Could not repost")};sending=false}}){Text(if(post.id in reposted.orEmpty())"Remove repost" else "Repost to profile")}
                TextButton(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("For You Post", url)); viewModel.showToast("Link copied")
                    scope.launch { viewModel.socialRepo.recordPostShare(post.id).onFailure { viewModel.showToast("Link copied; share count could not sync") } }
                }, enabled = post.audience != "private") { Text("Copy link") }
                TextButton(onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, if (post.audience == "public") "${post.caption}\n$url" else url)
                    }
                    try{
                        context.startActivity(Intent.createChooser(intent, "Share post"))
                        scope.launch { viewModel.socialRepo.recordPostShare(post.id).onFailure{viewModel.showToast("Share count could not sync")};onDismiss() }
                    }catch(_:Exception){viewModel.showToast("Sharing unavailable. Try Copy link.")}
                }, enabled = post.audience != "private") { Text("Share outside") }
                Spacer(Modifier.height(12.dp))
            }
        }

}

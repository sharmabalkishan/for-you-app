package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.snapshots.SnapshotStateList
import org.json.JSONObject
import org.json.JSONArray
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.example.ui.screens.stories.openStoryCameraGesture
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.LaunchDeepLink
import com.example.R
import com.example.core.ForYouMessagingService
import com.example.core.VoiceGreetingManager
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.AiCompanionRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.CallSignalingRepository
import com.example.data.repository.GameRepository
import com.example.data.repository.SocialRepository
import com.example.data.repository.signOutUser
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MainBottomBar
import com.example.ui.components.MainHeader
import com.example.ui.components.MainNavRail
import com.example.ui.components.MainTab
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CameraCaptureScreen
import com.example.ui.screens.ChatInboxScreen
import com.example.ui.screens.CreatePostScreen
import com.example.ui.screens.EditProfileScreen
import com.example.ui.screens.FriendProfileScreen
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.GamesPickerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.IndividualChatScreen
import com.example.ui.screens.LiveGameScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ProfileActions
import com.example.ui.screens.ProfileAvatarScreen
import com.example.ui.screens.ProfileShareScreen
import com.example.ui.screens.ProfileConnectionsScreen
import com.example.ui.screens.ProfileDashboardScreen
import com.example.ui.screens.ProfileBannersScreen
import com.example.ui.screens.ProfileSetupScreen
import com.example.ui.screens.RequestsScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShayariFeedScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StoryViewerScreen
import com.example.ui.theme.AppearanceBackground as SoftLoveBackground
import com.example.ui.theme.AppearanceDarkText as SoftLoveDarkText
import com.example.ui.theme.AppearanceDeepPink as SoftLoveDeepPink
import com.example.ui.theme.AppearancePrimaryPink as SoftLovePrimaryPink
import com.example.ui.theme.AppearanceSecondaryText as SoftLoveSecondaryText
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

sealed interface AppOverlay {
    data object CreatePost : AppOverlay
    data class NewPostDetails(
        val mediaUris: List<Uri> = emptyList(),
        val mediaType: String = "photo"
    ) : AppOverlay
    data class StoryViewer(val stories: List<Story>, val initialIndex: Int) : AppOverlay
    data class StoryViewerV2(val ids: List<String>, val initialIndex: Int, val authors: List<String> = emptyList(), val openShare:Boolean=false) : AppOverlay
    data object StoryCamera : AppOverlay
    data object PostCamera : AppOverlay
    data class StoryComposerV2(val repostId: String = "", val initialUri:String="", val initialVideo:Boolean=false, val textMode:Boolean=false, val autoSave:Boolean=false, val tone:Int=0,val allowReplies:Boolean=true) : AppOverlay
    data object Search : AppOverlay
    data object EditProfile : AppOverlay
    data class ProfileAvatar(val uid:String):AppOverlay
    data class ProfileShare(val uid:String):AppOverlay
    data class ProfileConnections(val uid:String,val kind:String):AppOverlay
    data object ProfileDashboard:AppOverlay
    data object ProfileBanners:AppOverlay
    data object Settings : AppOverlay
    data object Notifications : AppOverlay
    data object ChatInbox : AppOverlay
    data class IndividualChat(val chatId: String, val otherUid: String) : AppOverlay
    data class AiChat(val botId: String) : AppOverlay
    data class GamesPicker(val chatId: String, val friendUid: String, val friendName: String) : AppOverlay
    data class LiveGame(val sessionId: String) : AppOverlay
    data class FriendProfile(val userId: String) : AppOverlay
    data object ShayariFeed : AppOverlay
    data class PostDetail(val postId: String,val mediaPage:Int=0) : AppOverlay
}

// Save route identifiers, not Firestore media or user documents, across Activity recreation.
private val overlayStackSaver = listSaver<SnapshotStateList<AppOverlay>, String>(
    save = { stack -> stack.mapNotNull { route ->
        val j=JSONObject()
        when(route){
            AppOverlay.CreatePost -> j.put("kind","create")
            is AppOverlay.NewPostDetails -> j.put("kind","postMedia").put("uris",JSONArray(route.mediaUris.map{it.toString()})).put("mediaType",route.mediaType)
            is AppOverlay.StoryViewer -> null // legacy viewer contains large in-memory data-URI stories; don't serialize those.
            is AppOverlay.StoryViewerV2 -> j.put("kind","story").put("ids",JSONArray(route.ids)).put("index",route.initialIndex).put("authors",JSONArray(route.authors)).put("openShare",route.openShare)
            AppOverlay.StoryCamera -> j.put("kind","storyCamera")
            AppOverlay.PostCamera -> j.put("kind","postCamera")
            is AppOverlay.StoryComposerV2 -> j.put("kind","composer").put("id",route.repostId).put("uri",route.initialUri).put("video",route.initialVideo).put("textMode",route.textMode).put("autoSave",route.autoSave).put("tone",route.tone).put("allowReplies",route.allowReplies)
            AppOverlay.Search -> j.put("kind","search")
            AppOverlay.EditProfile -> j.put("kind","edit")
            is AppOverlay.ProfileAvatar -> j.put("kind","avatar").put("id",route.uid)
            is AppOverlay.ProfileShare -> j.put("kind","profileShare").put("id",route.uid)
            is AppOverlay.ProfileConnections -> j.put("kind","connections").put("id",route.uid).put("list",route.kind)
            AppOverlay.ProfileDashboard -> j.put("kind","dashboard")
            AppOverlay.ProfileBanners -> j.put("kind","banners")
            AppOverlay.Settings -> j.put("kind","settings")
            AppOverlay.Notifications -> j.put("kind","notifications")
            AppOverlay.ChatInbox -> j.put("kind","chatInbox")
            is AppOverlay.IndividualChat -> j.put("kind","chat").put("id",route.chatId).put("other",route.otherUid)
            is AppOverlay.AiChat -> j.put("kind","ai").put("id",route.botId)
            is AppOverlay.GamesPicker -> j.put("kind","games").put("id",route.chatId).put("other",route.friendUid).put("name",route.friendName)
            is AppOverlay.LiveGame -> j.put("kind","game").put("id",route.sessionId)
            is AppOverlay.FriendProfile -> j.put("kind","profile").put("id",route.userId)
            AppOverlay.ShayariFeed -> j.put("kind","shayari")
            is AppOverlay.PostDetail -> j.put("kind","post").put("id",route.postId).put("mediaPage",route.mediaPage)
        }?.toString()
    } },
    restore = { saved -> mutableStateListOf<AppOverlay>().apply {
        addAll(saved.mapNotNull { raw -> try {
            val j=JSONObject(raw)
            fun strings(key:String):List<String>{val list=j.optJSONArray(key)?:return emptyList();return (0 until list.length()).map{list.getString(it)}}
            when(j.getString("kind")){
                "create" -> AppOverlay.CreatePost
                "postMedia" -> AppOverlay.NewPostDetails(strings("uris").map(Uri::parse),j.optString("mediaType","photo"))
                "story" -> AppOverlay.StoryViewerV2(strings("ids"),j.optInt("index"),strings("authors"),j.optBoolean("openShare"))
                "storyCamera" -> AppOverlay.StoryCamera
                "postCamera" -> AppOverlay.PostCamera
                "composer" -> AppOverlay.StoryComposerV2(j.optString("id"),j.optString("uri"),j.optBoolean("video"),j.optBoolean("textMode"),j.optBoolean("autoSave"),j.optInt("tone"),j.optBoolean("allowReplies",true))
                "search" -> AppOverlay.Search
                "edit" -> AppOverlay.EditProfile
                "avatar" -> AppOverlay.ProfileAvatar(j.getString("id"))
                "profileShare" -> AppOverlay.ProfileShare(j.getString("id"))
                "connections" -> AppOverlay.ProfileConnections(j.getString("id"),j.getString("list"))
                "dashboard" -> AppOverlay.ProfileDashboard
                "banners" -> AppOverlay.ProfileBanners
                "settings" -> AppOverlay.Settings
                "notifications" -> AppOverlay.Notifications
                "chatInbox" -> AppOverlay.ChatInbox
                "chat" -> AppOverlay.IndividualChat(j.getString("id"),j.getString("other"))
                "ai" -> AppOverlay.AiChat(j.getString("id"))
                "games" -> AppOverlay.GamesPicker(j.getString("id"),j.getString("other"),j.getString("name"))
                "game" -> AppOverlay.LiveGame(j.getString("id"))
                "profile" -> AppOverlay.FriendProfile(j.getString("id"))
                "shayari" -> AppOverlay.ShayariFeed
                "post" -> AppOverlay.PostDetail(j.getString("id"),j.optInt("mediaPage",0))
                else -> null
            }
        } catch(_:Exception){null} })
    } }
)

@Composable
fun ForYouAppRoot(
    voiceManager: VoiceGreetingManager,
    deepLink: LaunchDeepLink? = null,
    onConsumeDeepLink: () -> Unit = {}
) {
    val auth = remember { Firebase.auth }
    var currentUser by remember { mutableStateOf<FirebaseUser?>(auth.currentUser) }
    var isCreatingAccount by remember { mutableStateOf(false) }
    var showSplash by remember { mutableStateOf(true) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
        return
    }

    val user = currentUser
    if (user == null || isCreatingAccount) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = auth.currentUser
            },
            onAccountCreationInProgress = { inProgress ->
                isCreatingAccount = inProgress
            }
        )
    } else {
        key(user.uid) {
            AuthenticatedSession(
                uid = user.uid,
                voiceManager = voiceManager,
                deepLink = deepLink,
                onConsumeDeepLink = onConsumeDeepLink,
                onSignedOut = {
                    currentUser = auth.currentUser
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedSession(
    uid: String,
    voiceManager: VoiceGreetingManager,
    deepLink: LaunchDeepLink?,
    onConsumeDeepLink: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: MainViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as Application
                val dbId = app.getString(R.string.firestore_database_id)
                val db = if (dbId.isBlank() || dbId == "(default)") FirebaseFirestore.getInstance() else FirebaseFirestore.getInstance(dbId)
                val socialRepo = SocialRepository(db)
                val chatRepo = ChatRepository(db)
                val callRepo = CallSignalingRepository(db)
                val gameRepo = GameRepository(db)
                val aiRepo = AiCompanionRepository(db)
                MainViewModel(
                    currentUserId = uid,
                    socialRepo = socialRepo,
                    chatRepo = chatRepo,
                    callRepo = callRepo,
                    gameRepo = gameRepo,
                    aiRepo = aiRepo,
                    voiceManager = voiceManager
                )
            }
        }
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setOnline(true)
                Lifecycle.Event.ON_STOP -> viewModel.setOnline(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        viewModel.setOnline(true)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setOnline(false)
        }
    }

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground)
    ) {
        when (val state = profileState) {
            is UiState.Loading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        color = SoftLovePrimaryPink,
                        modifier = Modifier.size(36.dp),
                        strokeWidth = 3.dp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Loading your FOR YOU space...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftLoveSecondaryText
                    )
                }
            }

            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.widthIn(max = 420.dp)
                    ) {
                        EmptyStateCard(
                            title = "Could not load your profile",
                            subtitle = state.message
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        androidx.compose.material3.TextButton(onClick = viewModel::retryProfile) { Text("Retry") }
                        PrimaryGradientButton(
                            text = "Sign Out",
                            onClick = {
                                signOutUser(credentialManager, scope) { onSignedOut() }
                            },
                            modifier = Modifier.widthIn(max = 260.dp)
                        )
                    }
                }
            }

            is UiState.Success -> {
                val profile = state.data
                if (profile == null || !profile.profileCompleted) {
                    ProfileSetupScreen(
                        socialRepo = viewModel.socialRepo,
                        onCompleted = {
                            viewModel.showToast("Welcome to FOR YOU! Sanvi & Jordan are waiting.")
                        }
                    )
                } else {
                    ForYouMainShell(
                        viewModel = viewModel,
                        me = profile,
                        deepLink = deepLink,
                        onConsumeDeepLink = onConsumeDeepLink,
                        snackbarHostState = snackbarHostState,
                        onSignedOut = onSignedOut
                    )
                }
            }
        }

        if (profileState !is UiState.Success || (profileState as UiState.Success<UserProfile?>).data?.profileCompleted != true) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(16.dp)
            )
        }
    }
}

@Composable
private fun ForYouMainShell(
    viewModel: MainViewModel,
    me: UserProfile,
    deepLink: LaunchDeepLink?,
    onConsumeDeepLink: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var showFeedCreatePicker by rememberSaveable { mutableStateOf(false) }
    val homeListState = rememberLazyListState()
    val clipsListState = rememberLazyListState()
    var pendingPostId by remember { mutableStateOf<String?>(null) }
    val updateContext = LocalContext.current
    LaunchedEffect(me.userId, me.notificationsEnabled) {
        com.example.core.ForYouMessagingService.cacheChatPreference(updateContext, me.userId, me.notificationsEnabled)
    }
    val backStack = rememberSaveable(me.userId, saver=overlayStackSaver) { mutableStateListOf<AppOverlay>() }
    val chatStateHolder = rememberSaveableStateHolder()

    LaunchedEffect(me.userId) {
        ForYouMessagingService.syncFcmToken(context)
    }
    LaunchedEffect(me.userId) {
        viewModel.ensureDailyBotShayari(me)
        viewModel.checkAndPlayScheduledGreeting(me)
    }

    LaunchedEffect(me.userId) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            viewModel.ensureDailyBotShayari(me)
        }
    }
    val chats by viewModel.chatsState.collectAsStateWithLifecycle()
    val incomingCalls by viewModel.incomingCallsState.collectAsStateWithLifecycle()
    val notifications by viewModel.notificationsState.collectAsStateWithLifecycle()
    val requests by viewModel.friendRequestsState.collectAsStateWithLifecycle()
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()

    // Observe calls at the authenticated app-shell level, not only inside a chat.
    // This brings the full-screen incoming-call UI forward even when the receiver
    // is browsing another tab while the app is active.
    LaunchedEffect(incomingCalls, me.userId) {
        val incoming = incomingCalls.firstOrNull {
            it.receiverId == me.userId && it.status == "ringing" && it.chatId.isNotBlank()
        } ?: return@LaunchedEffect
        val alreadyShowing = backStack.any {
            it is AppOverlay.IndividualChat && it.chatId == incoming.chatId
        }
        if (!alreadyShowing) {
            backStack.add(AppOverlay.IndividualChat(incoming.chatId, incoming.callerId))
        }
    }

    // Mark incoming unread messages as delivered when chats sync in foreground
    LaunchedEffect(chats, me.userId) {
        viewModel.chatRepo.markChatMessagesDeliveredOnly(chats, me.userId)
    }

    fun pushUnique(route: AppOverlay) {
        val previous=backStack.lastOrNull()
        if(previous==route)return
        if(previous is AppOverlay.PostDetail && route is AppOverlay.PostDetail && previous.postId==route.postId)return
        backStack.add(route)
    }

    var pendingNotificationAccept by remember(me.userId){mutableStateOf<LaunchDeepLink?>(null)}
    LaunchedEffect(pendingNotificationAccept?.nonce){
        if(pendingNotificationAccept!=null){kotlinx.coroutines.delay(60_000L);pendingNotificationAccept=null}
    }
    // Keep public links pending until authenticated profile setup finishes.
    LaunchedEffect(deepLink?.nonce) {
        val link = deepLink ?: return@LaunchedEffect
        when {
            link.postId.isNotBlank() -> pushUnique(AppOverlay.PostDetail(link.postId))
            link.storyId.isNotBlank() -> pushUnique(AppOverlay.StoryViewerV2(listOf(link.storyId),0))
            link.profileUid.isNotBlank() -> if(link.profileUid==me.userId){backStack.clear();currentTab=MainTab.PROFILE}else pushUnique(AppOverlay.FriendProfile(link.profileUid))
            link.aiBotId in setOf("sanvi","jordan") -> pushUnique(AppOverlay.AiChat(link.aiBotId))
            link.chatId.isNotBlank() && link.otherUid.isNotBlank() -> {
                // Preserve notification Accept until the matching ringing session is actually observed.
                if(link.acceptCallId.isNotBlank()&&com.example.core.ChatRoutePolicy.validKeys(link.chatId,me.userId,link.otherUid)&&com.example.core.PostLinks.validId(link.acceptCallId)){
                    pendingNotificationAccept=link
                    pushUnique(AppOverlay.IndividualChat(link.chatId,link.otherUid))
                }
                else if (com.example.core.ChatRoutePolicy.validKeys(link.chatId,me.userId,link.otherUid))
                    pushUnique(AppOverlay.IndividualChat(link.chatId,link.otherUid))
                else viewModel.showToast("Chat unavailable.")
            }
        }
        onConsumeDeepLink()
    }

    val inboxView by viewModel.inboxViewState.collectAsStateWithLifecycle()
    val inboxBlocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val unreadMessages=remember(inboxView,inboxBlocked,me.userId){
        inboxView.counts(me.userId,inboxBlocked.map{it.blockedUid}.toSet()).total
    }
    val unreadNotifications = remember(notifications) {
        notifications.count { !it.read }
    }
    val pendingRequests = remember(requests, me.userId) {
        requests.count { it.toUid == me.userId && it.status == "pending" }
    }

    val push: (AppOverlay) -> Unit = { overlay -> pushUnique(overlay) }
    val pop: () -> Unit = {
        if (backStack.isNotEmpty()) {
            backStack.removeAt(backStack.lastIndex)
        }
    }

    val openProfile:(String)->Unit={uid->if(uid==me.userId){backStack.clear();currentTab=MainTab.PROFILE}else push(AppOverlay.FriendProfile(uid))}
    val profileActions=ProfileActions(onBack=pop,onEdit={push(AppOverlay.EditProfile)},onSettings={push(AppOverlay.Settings)},onCreate={push(AppOverlay.StoryCamera)},onPost={push(AppOverlay.PostDetail(it))},onAvatar={push(AppOverlay.ProfileAvatar(it))},onConnections={uid,kind->push(AppOverlay.ProfileConnections(uid,kind))},onShare={push(AppOverlay.ProfileShare(it))},onDashboard={push(AppOverlay.ProfileDashboard)},onBanners={push(AppOverlay.ProfileBanners)},onProfile=openProfile,onStory={items->push(AppOverlay.StoryViewerV2(items.map{it.id},0,items.map{it.authorId}))},onLegacyStory={items->push(AppOverlay.StoryViewer(items,0))})
    val selectMainTab:(MainTab)->Unit={tab->if(tab==MainTab.CREATE)push(AppOverlay.PostCamera)else{currentTab=tab;if(tab==MainTab.HOME){viewModel.refreshHome();scope.launch{homeListState.scrollToItem(0)}}}}
    val openDirectChat: (String, String) -> Unit = { targetUid, _ ->
        val friendUids = viewModel.friendUidsFrom(friendships)
        scope.launch {
            viewModel.chatRepo.ensureChat(
                otherUid = targetUid,
                isFriend = targetUid in friendUids
            ).onSuccess { chatId ->
                push(AppOverlay.IndividualChat(chatId = chatId, otherUid = targetUid))
            }.onFailure { err ->
                viewModel.showToast(err.localizedMessage ?: "Unable to open chat")
            }
        }
    }

    val currentOverlay = backStack.lastOrNull()

    BackHandler(enabled = currentOverlay != null || currentTab != MainTab.HOME) {
        if (currentOverlay != null) {
            pop()
        } else {
            currentTab = MainTab.HOME
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (currentOverlay != null) {
            AnimatedContent(
                targetState = currentOverlay,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "overlay_transition"
            ) { overlay ->
                when (overlay) {
                    is AppOverlay.CreatePost -> CameraCaptureScreen(
                        onBack = pop,
                        onMediaReady = { uris, mediaType ->
                            pop()
                            push(AppOverlay.NewPostDetails(mediaUris = uris, mediaType = mediaType))
                        },
                        onWriteTextPost = {
                            pop()
                            push(AppOverlay.NewPostDetails(mediaUris = emptyList(), mediaType = "text"))
                        }
                    )

                    is AppOverlay.NewPostDetails -> CreatePostScreen(
                        viewModel = viewModel,
                        me = me,
                        initialMediaUris = overlay.mediaUris,
                        initialMediaType = overlay.mediaType,
                        onBack = pop,
                        onPublished = {
                            backStack.clear()
                            currentTab = MainTab.HOME
                        }
                    )

                    is AppOverlay.StoryViewerV2 -> com.example.ui.screens.stories.StoryViewerV2Screen(
                        overlay.ids, overlay.initialIndex, me, viewModel, viewModel.storyV2Repo,
                        onClose = pop, onOpen = { id -> push(AppOverlay.StoryViewerV2(listOf(id),0)) },
                        onRepost = { id -> push(AppOverlay.StoryComposerV2(id)) }, authors = overlay.authors, initialShare = overlay.openShare,
                        onOpenProfile = { uid ->
                            if (uid == me.userId) { backStack.clear(); currentTab = MainTab.PROFILE }
                            else push(AppOverlay.FriendProfile(uid))
                        }
                    )
                    AppOverlay.StoryCamera, AppOverlay.PostCamera -> com.example.ui.screens.stories.StoryCameraContainer(me,viewModel,onClose=pop,
                        onStory={r->push(AppOverlay.StoryComposerV2(initialUri=r.uri,initialVideo=r.video,textMode=r.textMode,autoSave=r.autoSave,tone=r.tone,allowReplies=r.allowReplies))},
                        onPost={uri,type->push(AppOverlay.NewPostDetails(listOf(uri),type))},
                        onCarousel={uris->push(AppOverlay.NewPostDetails(uris,"carousel"))},
                        initialMode=if(overlay==AppOverlay.PostCamera)com.example.ui.screens.stories.StoryCaptureMode.POST else com.example.ui.screens.stories.StoryCaptureMode.STORY)
                    is AppOverlay.StoryComposerV2 -> com.example.ui.screens.stories.StoryComposerScreen(
                        me,viewModel,viewModel.storyV2Repo,overlay.repostId,onBack=pop,
                        onPublished={backStack.clear();currentTab=MainTab.HOME}, initialUri=overlay.initialUri, initialVideo=overlay.initialVideo, initialText=overlay.textMode, autoSave=overlay.autoSave, initialTone=overlay.tone, allowReplies=overlay.allowReplies,
                        onPublishedForShare={id->backStack.clear();currentTab=MainTab.HOME;push(AppOverlay.StoryViewerV2(listOf(id),0,openShare=true))}
                    )
                    is AppOverlay.StoryViewer -> StoryViewerScreen(
                        stories = overlay.stories,
                        initialIndex = overlay.initialIndex,
                        me = me,
                        viewModel = viewModel,
                        onClose = pop,
                        onOpenProfile = openProfile
                    )

                    is AppOverlay.Search -> SearchScreen(
                        viewModel = viewModel,
                        me = me,
                        onBack = pop,
                        onOpenPost = { push(AppOverlay.PostDetail(it)) },
                        onOpenProfile = { targetUid ->
                            if (targetUid == me.userId) {
                                backStack.clear()
                                currentTab = MainTab.PROFILE
                            } else {
                                push(AppOverlay.FriendProfile(targetUid))
                            }
                        }
                    )

                    is AppOverlay.EditProfile -> EditProfileScreen(
                        viewModel = viewModel,
                        me = me,
                        onBack = pop
                    )

                    is AppOverlay.ProfileAvatar -> ProfileAvatarScreen(overlay.uid,me,viewModel,pop,{push(AppOverlay.EditProfile)},{push(AppOverlay.StoryCamera)})
                    is AppOverlay.ProfileShare -> ProfileShareScreen(overlay.uid,me,viewModel,pop)
                    is AppOverlay.ProfileConnections -> ProfileConnectionsScreen(overlay.uid,overlay.kind,me,viewModel,pop,openProfile)
                    AppOverlay.ProfileDashboard -> ProfileDashboardScreen(me,viewModel,pop)
                    AppOverlay.ProfileBanners -> ProfileBannersScreen(me,viewModel,pop)
                    is AppOverlay.Settings -> SettingsScreen(
                        viewModel = viewModel,
                        me = me,
                        onBack = pop,
                        onLoggedOut = onSignedOut,
                        onOpenPost={push(AppOverlay.PostDetail(it))}
                    )

                    is AppOverlay.Notifications -> NotificationsScreen(
                        viewModel = viewModel,
                        onBack = pop,
                        onFollowRequests={push(AppOverlay.ProfileConnections(me.userId,"followRequests"))},
                        onOpen = { item, destination ->
                            when (destination) {
                                com.example.core.ActivityPolicy.Destination.POST -> push(AppOverlay.PostDetail(item.targetId))
                                com.example.core.ActivityPolicy.Destination.PROFILE -> openProfile(item.actorId)
                                com.example.core.ActivityPolicy.Destination.FOLLOW_REQUESTS -> push(AppOverlay.ProfileConnections(me.userId,"followRequests"))
                                com.example.core.ActivityPolicy.Destination.FRIEND_REQUESTS -> { backStack.clear(); currentTab = MainTab.REQUESTS }
                                com.example.core.ActivityPolicy.Destination.GAME -> push(AppOverlay.LiveGame(item.targetId))
                                com.example.core.ActivityPolicy.Destination.STORY -> {
                                    val legacy = viewModel.storiesState.value.firstOrNull { it.id == item.targetId && it.expiresAtMillis > System.currentTimeMillis() }
                                    if (legacy != null) push(AppOverlay.StoryViewer(listOf(legacy),0))
                                    else push(AppOverlay.StoryViewerV2(listOf(item.targetId),0))
                                }
                                com.example.core.ActivityPolicy.Destination.UNAVAILABLE -> viewModel.showToast("This activity is no longer available.")
                            }
                        }
                    )

                    is AppOverlay.ChatInbox -> ChatInboxScreen(
                        viewModel = viewModel,
                        me = me,
                        onBack = pop,
                        onOpenAiChat = { botId -> push(AppOverlay.AiChat(botId)) },
                        onOpenDirectChat = { chatId, otherUid ->
                            push(AppOverlay.IndividualChat(chatId = chatId, otherUid = otherUid))
                        },
                        onOpenSettings = { push(AppOverlay.Settings) },
                        onOpenStory = { stories,index -> push(AppOverlay.StoryViewerV2(stories.map{it.id},index,stories.map{it.authorId})) },
                        onOpenLegacyStory = { stories,index -> push(AppOverlay.StoryViewer(stories,index)) },
                        onOpenProfile = { uid -> if(uid==me.userId){backStack.clear();currentTab=MainTab.PROFILE}else push(AppOverlay.FriendProfile(uid)) },
                        onNavigate = { destination ->
                            if(destination!="inbox"){
                                backStack.clear()
                                currentTab=when(destination){"clips"->MainTab.CLIPS;"search"->MainTab.SEARCH;"profile"->MainTab.PROFILE;else->MainTab.HOME}
                            }
                        }
                    )

                    is AppOverlay.IndividualChat -> chatStateHolder.SaveableStateProvider(overlay.chatId) { IndividualChatScreen(
                        chatId = overlay.chatId,
                        otherUid = overlay.otherUid,
                        me = me,
                        viewModel = viewModel,
                        onBack = pop,
                        onOpenProfile = { targetUid ->
                            push(AppOverlay.FriendProfile(targetUid))
                        },
                        onOpenGamesPicker = { chatId, friendUid, friendName ->
                            push(AppOverlay.GamesPicker(chatId, friendUid, friendName))
                        },
                        onOpenGameSession = { sessionId ->
                            push(AppOverlay.LiveGame(sessionId))
                        },
                        acceptCallId = pendingNotificationAccept?.takeIf{it.chatId==overlay.chatId&&it.otherUid==overlay.otherUid}?.acceptCallId.orEmpty(),
                        onOpenPost = { id -> push(AppOverlay.PostDetail(id)) },
                        onOpenStory = { id -> push(AppOverlay.StoryViewerV2(listOf(id),0)) }
                    ) }

                    is AppOverlay.AiChat -> AiChatScreen(
                        botId = overlay.botId,
                        me = me,
                        viewModel = viewModel,
                        onBack = pop
                    )

                    is AppOverlay.GamesPicker -> GamesPickerScreen(
                        chatId = overlay.chatId,
                        friendUid = overlay.friendUid,
                        friendName = overlay.friendName,
                        me = me,
                        viewModel = viewModel,
                        onBack = pop,
                        onGameCreated = { sessionId ->
                            pop()
                            push(AppOverlay.LiveGame(sessionId))
                        }
                    )

                    is AppOverlay.LiveGame -> LiveGameScreen(
                        sessionId = overlay.sessionId,
                        me = me,
                        viewModel = viewModel,
                        onExit = pop
                    )

                    is AppOverlay.FriendProfile -> FriendProfileScreen(
                        userId = overlay.userId,
                        me = me,
                        viewModel = viewModel,
                        actions = profileActions,
                        onMessage = openDirectChat,
                        onPlayGame = { targetUid, targetName ->
                            val friendUids = viewModel.friendUidsFrom(friendships)
                            scope.launch {
                                viewModel.chatRepo.ensureChat(
                                    otherUid = targetUid,
                                    isFriend = targetUid in friendUids
                                ).onSuccess { chatId ->
                                    push(AppOverlay.GamesPicker(chatId, targetUid, targetName))
                                }.onFailure { err ->
                                    viewModel.showToast(err.localizedMessage ?: "Unable to start game")
                                }
                            }
                        }
                    )

                    is AppOverlay.PostDetail -> com.example.ui.screens.PostDetailScreen(
                        postId = overlay.postId, me = me, viewModel = viewModel, onBack = pop, initialMediaPage=overlay.mediaPage,
                        onOpenProfile = openProfile,
                        onOpenStory = { stories, index -> push(AppOverlay.StoryViewer(stories, index)) },
                        onOpenStoryV2 = { stories,index -> push(AppOverlay.StoryViewerV2(stories.map { it.id },index,stories.map { it.authorId })) }
                    )

                    is AppOverlay.ShayariFeed -> ShayariFeedScreen(
                        viewModel = viewModel,
                        me = me,
                        onBack = pop,onOpenPost={push(AppOverlay.PostDetail(it))},
                        onOpenProfile = { targetUid ->
                            push(AppOverlay.FriendProfile(targetUid))
                        }
                    )
                }
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    if (useNavRail) {
                        MainNavRail(
                            currentTab = currentTab,
                            pendingRequestsCount = pendingRequests,
                            onSelectTab = selectMainTab
                        )
                    }

                    Scaffold(
                        modifier = Modifier.weight(1f),
                        containerColor = com.example.ui.theme.AppAppearance.backgroundFor(Color(0xFFF4F1EA)),
                        topBar = {
                            androidx.compose.foundation.layout.Column {
                                if(currentTab!=MainTab.PROFILE)MainHeader(
                                    unreadMessages = unreadMessages,
                                    unreadNotifications = unreadNotifications,
                                    onChatClick = { push(AppOverlay.ChatInbox) },
                                    onNotificationsClick = { push(AppOverlay.Notifications) },
                                    onCreatePostClick = { push(AppOverlay.PostCamera) }
                                )
                                val adminNotice = com.example.core.OwnerAppControl.state.value.notice
                                if (currentTab == MainTab.HOME && adminNotice.isNotBlank()) {
                                    androidx.compose.material3.Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(adminNotice, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                            color = androidx.compose.material3.MaterialTheme.colorScheme.onPrimaryContainer)
                                    }
                                }
                            }
                        },
                        bottomBar = {
                            if (!useNavRail) {
                                MainBottomBar(
                                    profileName = me.fullName,
                                    profilePhotoUrl = me.photoUrl,
                                    currentTab = currentTab,
                                    pendingRequestsCount = pendingRequests,
                                    onSelectTab = selectMainTab
                                )
                            }
                        },
                        snackbarHost = {
                            SnackbarHost(hostState = snackbarHostState) { data ->
                                Snackbar(
                                    snackbarData = data,
                                    containerColor = SoftLoveDarkText,
                                    contentColor = Color.White,
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .widthIn(max = if (useNavRail) 720.dp else 600.dp)
                            ) {
                                AnimatedContent(
                                    targetState = currentTab,
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "tab_transition"
                                ) { tab ->
                                    when (tab) {
                                        MainTab.HOME, MainTab.CLIPS -> Box(Modifier.fillMaxSize().openStoryCameraGesture(tab==MainTab.HOME){push(AppOverlay.StoryCamera)}) { HomeScreen(
                                            viewModel = viewModel,
                                            me = me,
                                            onCreatePost = { push(AppOverlay.PostCamera) },
                                            onOpenStory = { stories, index ->
                                                push(AppOverlay.StoryViewer(stories, index))
                                            },
                                            onOpenProfile = { targetUid ->
                                                if (targetUid == me.userId) {
                                                    currentTab = MainTab.PROFILE
                                                } else {
                                                    push(AppOverlay.FriendProfile(targetUid))
                                                }
                                            },
                                            openPostId = pendingPostId,
                                            onPostOpened = { pendingPostId = null },
                                            listState = if (tab == MainTab.CLIPS) clipsListState else homeListState,
                                            onComposeStory = { push(AppOverlay.StoryCamera) },
                                            onOpenStoryV2 = { stories,index -> push(AppOverlay.StoryViewerV2(stories.map { it.id },index,stories.map { it.authorId })) },
                                            clipsOnly = tab == MainTab.CLIPS,
                                            onOpenPostDetail = { id,page -> push(AppOverlay.PostDetail(id,page)) }
                                        ) }

                                        MainTab.SEARCH -> SearchScreen(
                                            viewModel = viewModel, me = me, onBack = { currentTab = MainTab.HOME },
                                            onOpenProfile = openProfile,
                                            onOpenPost = { push(AppOverlay.PostDetail(it)) },
                                            embedded = true,
                                            onOpenFriends = { currentTab = MainTab.FRIENDS },
                                            onOpenRequests = { currentTab = MainTab.REQUESTS }
                                        )
                                        MainTab.CREATE -> Unit

                                        MainTab.FRIENDS -> FriendsScreen(
                                            viewModel = viewModel,
                                            me = me,
                                            onOpenSearch = { push(AppOverlay.Search) },
                                            onOpenAiChat = { botId -> push(AppOverlay.AiChat(botId)) },
                                            onOpenFriendChat = { entry ->
                                                openDirectChat(entry.userId, entry.fullName)
                                            },
                                            onOpenProfile = { targetUid ->
                                                push(AppOverlay.FriendProfile(targetUid))
                                            },
                                            onOpenShayariFeed = {
                                                push(AppOverlay.ShayariFeed)
                                            }
                                        )

                                        MainTab.REQUESTS -> RequestsScreen(
                                            viewModel = viewModel,
                                            me = me
                                        )

                                        MainTab.PROFILE -> ProfileScreen(viewModel,me,profileActions)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        com.example.ui.screens.StartupUpdatePrompt(
            eligible = com.example.core.OwnerAppControl.state.value.startupUpdateEnabled && com.example.core.StartupUpdatePolicy.eligible(
                home = currentTab == MainTab.HOME,
                overlayOpen = currentOverlay != null,
                deepLinkPending = deepLink != null || pendingNotificationAccept != null,
                incomingCall = incomingCalls.any { it.receiverId == me.userId && it.status == "ringing" },
                createPickerOpen = showFeedCreatePicker
            )
        )
        if (showFeedCreatePicker && currentOverlay == null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showFeedCreatePicker = false },
                title = { Text("Create") },
                text = {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.TextButton(onClick = { showFeedCreatePicker = false; push(AppOverlay.CreatePost) }) { Text("Photo / media post") }
                        androidx.compose.material3.TextButton(onClick = { showFeedCreatePicker = false; push(AppOverlay.StoryCamera) }) { Text("Story") }
                    }
                },
                confirmButton = {},
                dismissButton = { androidx.compose.material3.TextButton(onClick = { showFeedCreatePicker = false }) { Text("Cancel") } }
            )
        }
        if (currentOverlay != null) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SoftLoveDarkText,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    }
}

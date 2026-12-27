package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.net.Uri
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.data.model.Post
import com.example.data.model.UiState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Gif
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FirebaseWebRtcCallSession
import com.example.core.WebRtcCallClient
import com.example.core.MediaUtils
import com.example.core.ChatSyncPolicy
import com.example.core.LocationSharePolicy
import com.example.data.model.ChatMessage
import com.example.data.repository.CallSession
import com.example.data.model.ChatThemeOption
import com.example.data.model.LocalDeliveryState
import com.example.data.model.PendingChatMessage
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveLightPink
import com.example.ui.theme.SoftLovePrimaryPink
import com.example.ui.theme.SoftLoveSecondaryText
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import com.example.data.model.ChatThread
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("MissingPermission")
@Composable
fun IndividualChatScreen(
    chatId: String,
    otherUid: String,
    me: UserProfile,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenGamesPicker: (String, String, String) -> Unit,
    onOpenGameSession: (String) -> Unit,
    acceptCallId: String = "",
    onOpenPost: (String) -> Unit = {},
    onOpenStory: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pageLimit by rememberSaveable(chatId) { mutableIntStateOf(40) }
    var chatRetry by remember(chatId,me.userId) { mutableIntStateOf(0) }
    val validKeys = com.example.core.ChatRoutePolicy.validKeys(chatId, me.userId, otherUid)
    val chatFlow = remember(chatId, me.userId, otherUid, chatRetry) {
        if (!validKeys) flowOf<UiState<ChatThread?>>(UiState.Error("Chat unavailable"))
        else viewModel.chatRepo.observeChat(chatId).map<ChatThread?,UiState<ChatThread?>> { UiState.Success(it) }
            .catch { e -> if(e is CancellationException)throw e;emit(UiState.Error(ChatSyncPolicy.failure(e, "Chat"))) }
    }
    val chatState by chatFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)
    val chat = (chatState as? UiState.Success)?.data
    val incomingCallRoute = acceptCallId.isNotBlank() || viewModel.incomingCallsState.value.any {
        it.chatId==chatId && it.receiverId==me.userId && it.status=="ringing"
    }
    if (!incomingCallRoute && !com.example.core.ChatRoutePolicy.matches(chat,chatId,me.userId,otherUid)) {
        BackHandler { onBack() }
        ProfilePage("Chat",onBack) {
            if (chatState is UiState.Loading) CircularProgressIndicator(Modifier.padding(20.dp))
            else {
                Text((chatState as? UiState.Error)?.message ?: "Chat unavailable or restricted.",Modifier.padding(16.dp))
                if (validKeys) TextButton(onClick={chatRetry++}) { Text("Retry") }
            }
        }
        return
    }
    val incomingRequest=chat?.takeIf{com.example.data.model.InboxPolicy.incoming(it,me.userId)}
    // Profile/deep-link entry points must respect the same read-only request screen as the inbox.
    // A dedicated incoming-call route is deliberately left unchanged.
    if(incomingRequest!=null&&acceptCallId.isBlank()){
        val entries by viewModel.directoryState.collectAsStateWithLifecycle()
        val preferences by viewModel.inboxPreferencesState.collectAsStateWithLifecycle()
        val pending by viewModel.inboxPendingState.collectAsStateWithLifecycle()
        val pref=preferences[chatId]?:com.example.data.model.InboxPreference(id=chatId)
        var working by remember(chatId){mutableStateOf(false)}
        var confirmDecline by remember(chatId){mutableStateOf(false)}
        com.example.ui.screens.inbox.InboxRequestPreview(incomingRequest,entries.firstOrNull{it.userId==otherUid},me.userId,viewModel.chatRepo,
            pref.declinedRequest,working||chatId in pending,onBack=onBack,onAccept={
                if(!working){working=true;scope.launch{try{viewModel.chatRepo.acceptMessageRequest(chatId).onFailure{viewModel.showToast("Could not accept request. Retry.")}}finally{working=false}}}
            },onDecline={confirmDecline=true},onRestore={viewModel.changeInboxPreference(chatId,pref.copy(declinedRequest=false),mapOf("declinedRequest" to false))},
            onBlock={if(!working){working=true;scope.launch{try{viewModel.socialRepo.blockUser(otherUid,entries.firstOrNull{it.userId==otherUid}?.fullName.orEmpty())
                .onSuccess{onBack()}.onFailure{viewModel.showToast("Block failed")}}finally{working=false}}}})
        if(confirmDecline)AlertDialog(onDismissRequest={confirmDecline=false},title={Text("Decline message request?")},
            text={Text("Existing messages are kept. New pending messages will be stopped until you restore or accept.")},
            confirmButton={TextButton(onClick={confirmDecline=false;viewModel.changeInboxPreference(chatId,pref.copy(declinedRequest=true,markedUnread=false),mapOf("declinedRequest" to true,"markedUnread" to false))}){Text("Decline")}},
            dismissButton={TextButton(onClick={confirmDecline=false}){Text("Cancel")}})
        return
    }
    var historyRetry by remember(chatId) { mutableIntStateOf(0) }
    var historyError by remember(chatId,historyRetry) { mutableStateOf<String?>(null) }
    val historyFlow=remember(chatId, historyRetry){
        viewModel.chatRepo.observeMessageHistory(chatId).map { historyError=null; it }.catch { e ->
            if (e is CancellationException) throw e
            historyError=ChatSyncPolicy.failure(e, "Messages")
            if (ChatSyncPolicy.accessDenied(e)) emit(emptyList())
        }
    }
    val history by historyFlow.collectAsStateWithLifecycle(initialValue=emptyList())
    val messages=remember(history,pageLimit){history.takeLast(pageLimit)}
    val totalMessageCount=history.size

    val otherPresenceFlow = remember(otherUid) { viewModel.socialRepo.observeUserPresence(otherUid) }
    val otherPresence by otherPresenceFlow.collectAsStateWithLifecycle(initialValue = null)

    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val other = remember(directory, otherUid) { directory.firstOrNull { it.userId == otherUid } }
    val isOtherBlocked = remember(blockedUsers, otherUid) { blockedUsers.any { it.blockedUid == otherUid } }

    val theme = remember(chat?.theme) { ChatThemeOption.fromLabel(chat?.theme ?: "Soft Love") }
    val isDark = theme == ChatThemeOption.DARK
    val isMuted = chat?.mutedBy?.contains(me.userId) == true

    // Refresh clock tick every 4s so typing indicator expires accurately
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(4000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val isOtherTyping = otherPresence?.let {
        it.typingInChatId == chatId && it.typingUntilMillis > nowMillis
    } == true

    val isOtherOnlineVisible = when {
        otherPresence != null -> otherPresence!!.online && otherPresence!!.showOnline
        else -> other?.online == true
    }

    val headerSubtitle = when {
        isOtherTyping -> "Typing..."
        isOtherOnlineVisible -> "Online"
        otherPresence?.showLastSeen == false -> "Tap to view profile"
        otherPresence?.lastSeenAt != null -> "Last seen ${MediaUtils.formatRelativeTime(otherPresence!!.lastSeenAt!!.toDate().time)}"
        other?.lastSeenAt != null -> "Last seen ${MediaUtils.formatRelativeTime(other.lastSeenAt.toDate().time)}"
        else -> "Offline"
    }

    var input by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var themeSaving by remember(chatId) { mutableStateOf(false) }
    var confirmHideChat by remember(chatId) { mutableStateOf(false) }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchInChat by remember { mutableStateOf("") }
    var showMemesSheet by remember { mutableStateOf(false) }
    var showGifDialog by remember { mutableStateOf(false) }
    var gifUrlInput by remember { mutableStateOf("") }
    var showLiveLocationPrompt by remember(chatId) { mutableStateOf(false) }
    var confirmLocation by remember(chatId) { mutableStateOf<Pair<Double, Double>?>(null) }
    var locationLoading by remember(chatId) { mutableStateOf(false) }
    var locationSending by remember(chatId) { mutableStateOf(false) }
    var locationMessageId by remember(chatId) { mutableStateOf("") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var mediaUploadProgress by remember { mutableStateOf<Float?>(null) }
    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }

    var activeCallId by remember(chatId) { mutableStateOf<String?>(null) }
    var isStartingCall by remember(chatId) { mutableStateOf(false) }
    var callStatus by remember { mutableStateOf("idle") }
    var isOutgoingCall by remember(chatId) { mutableStateOf(false) }
    var callError by remember { mutableStateOf<String?>(null) }
    var muted by remember { mutableStateOf(false) }
    var callSession by remember(chatId) { mutableStateOf<FirebaseWebRtcCallSession?>(null) }
    var pendingIncomingCall by remember { mutableStateOf<CallSession?>(null) }
    var connectedSeconds by remember(chatId) { mutableLongStateOf(0L) }
    var connectedAtMillis by remember(chatId) { mutableLongStateOf(0L) }

    // Start the duration clock once the first ICE connection succeeds. Keep it
    // running through temporary reconnecting states; stop only when the call ends.
    LaunchedEffect(callStatus, activeCallId) {
        if (activeCallId != null && callStatus == "connected" && connectedAtMillis == 0L) {
            connectedAtMillis = System.currentTimeMillis()
        }
    }
    LaunchedEffect(activeCallId, connectedAtMillis) {
        if (activeCallId != null && connectedAtMillis > 0L) {
            while (true) {
                connectedSeconds = ((System.currentTimeMillis() - connectedAtMillis) / 1_000L).coerceAtLeast(0L)
                delay(1_000L)
            }
        } else {
            connectedSeconds = 0L
        }
    }

    DisposableEffect(callStatus, isOutgoingCall) {
        // Ringback belongs only to the caller. The receiver's ringtone is the
        // incoming-call notification sound; never play a second ringtone while
        // the receiver is already answering/connecting.
        val ringing = isOutgoingCall && (callStatus == "connecting" || callStatus == "ringing")
        val tone = if (ringing) runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 75) }.getOrNull() else null
        tone?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 60_000)
        onDispose { runCatching { tone?.stopTone(); tone?.release() } }
    }

    fun handleCallState(state: String) {
        when {
            state.startsWith("failed:") -> {
                callError = state.removePrefix("failed:").trim().ifBlank { "Voice call connection failed." }
                // Tear down local media immediately and mark the shared call ended,
                // so the other participant does not remain stuck in Connecting.
                val failedCallId = activeCallId
                callSession?.close()
                callSession = null
                WebRtcCallClient.releaseCallAudioFocus(context)
                activeCallId = null
                connectedAtMillis = 0L
                connectedSeconds = 0L
                muted = false
                callStatus = "failed"
                if (failedCallId != null) {
                    scope.launch {
                        runCatching { viewModel.callRepo.updateStatus(failedCallId, "ended") }
                            .onFailure { error ->
                                callError = "${callError}. Could not sync call end: ${error.localizedMessage ?: "network error"}"
                            }
                    }
                }
                viewModel.showToast(callError!!)
            }
            state == "rejected" || state == "ended" -> {
                callSession?.close()
                callSession = null
                WebRtcCallClient.releaseCallAudioFocus(context)
                activeCallId = null
                connectedAtMillis = 0L
                callStatus = "idle"
                muted = false
            }
            // PeerConnection can report CLOSED while its native resources are
            // being torn down. It is not a remote hang-up signal and must not
            // dismiss the call UI by itself.
            state == "closed" -> Unit
            // Firestore acceptance/ringing can arrive after an ICE state event.
            // Do not replace an established connection with a stale status.
            state in listOf("ringing", "accepted", "connecting") &&
                callStatus in listOf("connected", "reconnecting") -> Unit
            else -> callStatus = state
        }
    }
    val incomingCalls by viewModel.incomingCallsState.collectAsStateWithLifecycle()
    val incomingForChat = incomingCalls.firstOrNull { it.chatId == chatId && it.receiverId == me.userId && it.callerId == otherUid && it.status == "ringing" }
    fun beginAudioCall(incoming: CallSession?) {
        scope.launch {
            try {
                // Both peers own the communication audio session; the answerer
                // acquires it on Accept before any network work, and the caller
                // acquires it before creating the outgoing peer.
                WebRtcCallClient.acquireCallAudioFocus(context)
                if (incoming != null) {
                    isOutgoingCall = false
                    // Silence the OS-owned notification-channel ringtone immediately,
                    // then take VoIP audio focus before Firebase/TURN work begins.
                    // There is no app-owned MediaPlayer/SoundPool in this code path.
                    (context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
                        .cancel(("call_${incoming.id}").hashCode())
                    viewModel.callRepo.updateStatus(incoming.id, "accepted")
                    activeCallId = incoming.id
                    callStatus = "connecting"
                    callError = null
                    val session = FirebaseWebRtcCallSession.create(
                        context, incoming.id, me.userId, false, viewModel.callRepo, scope,
                        onState = { state -> if (activeCallId == incoming.id) handleCallState(state) },
                        onError = { error -> if (activeCallId == incoming.id) handleCallState("failed:$error") }
                    )
                    if (activeCallId != incoming.id) {
                        session.close()
                        return@launch
                    }
                    callSession = session
                    session.setMuted(muted)
                    if (callSession === session) session.connect()
                } else {
                    isOutgoingCall = true
                    val id = viewModel.callRepo.startCall(chatId, otherUid, "audio")
                    activeCallId = id
                    callStatus = "connecting"
                    callError = null
                    val session = FirebaseWebRtcCallSession.create(
                        context, id, me.userId, true, viewModel.callRepo, scope,
                        onState = { state -> if (activeCallId == id) handleCallState(state) },
                        onError = { error -> if (activeCallId == id) handleCallState("failed:$error") }
                    )
                    if (activeCallId != id) {
                        session.close()
                        return@launch
                    }
                    callSession = session
                    session.setMuted(muted)
                    if (callSession === session) session.connect()
                }
            } catch (error: Exception) {
                callError = error.localizedMessage ?: if (incoming != null) "Could not accept call." else "Could not start call."
                callSession?.close()
                callSession = null
                WebRtcCallClient.releaseCallAudioFocus(context)
                val failedCallId = incoming?.id ?: activeCallId
                activeCallId = null
                connectedAtMillis = 0L
                muted = false
                callStatus = "failed"
                if (failedCallId != null) {
                    // Do not leave an accepted/ringing Firestore call orphaned when
                    // local WebRTC setup fails. This also lets the other phone exit.
                    runCatching {
                        viewModel.callRepo.updateStatus(
                            failedCallId,
                            if (incoming != null) "rejected" else "ended"
                        )
                    }
                    if (incoming != null) {
                        (context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
                            .cancel(("call_$failedCallId").hashCode())
                    }
                }
                viewModel.showToast(callError!!)
            } finally {
                pendingIncomingCall = null
                isStartingCall = false
            }
        }
    }

    val microphonePermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val incoming = pendingIncomingCall
        if (granted) {
            beginAudioCall(incoming)
        } else {
            pendingIncomingCall = null
            isStartingCall = false
            callError = "Microphone permission is required for audio calls."
            viewModel.showToast(callError!!)
            if (incoming != null) {
                (context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
                    .cancel(("call_${incoming.id}").hashCode())
                scope.launch {
                    runCatching { viewModel.callRepo.updateStatus(incoming.id, "rejected") }
                }
            }
        }
    }

    fun requestAudioCall(incoming: CallSession? = null) {
        if (isStartingCall || activeCallId != null) return
        isStartingCall = true
        pendingIncomingCall = incoming
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            // Avoid routing an already-granted permission through an ActivityResult
            // round-trip; start the accept/call transaction immediately.
            beginAudioCall(incoming)
        } else {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(acceptCallId, incomingForChat) {
        if (acceptCallId.isNotBlank() && incomingForChat?.id == acceptCallId && activeCallId == null && !isStartingCall) {
            requestAudioCall(incomingForChat)
        }
    }

    fun endAudioCall(status: String = "ended", onFinished: (() -> Unit)? = null) {
        val id = activeCallId
        callSession?.close()
        callSession = null
        WebRtcCallClient.releaseCallAudioFocus(context)
        activeCallId = null
        connectedAtMillis = 0L
        callStatus = "idle"
        muted = false
        if (id != null) {
            scope.launch {
                runCatching { viewModel.callRepo.updateStatus(id, status) }
                    .onFailure { callError = it.localizedMessage ?: "Could not update call status." }
                onFinished?.invoke()
            }
        } else {
            onFinished?.invoke()
        }
    }

    fun leaveChat() {
        if (activeCallId != null) endAudioCall(onFinished = onBack)
        else onBack()
    }

    BackHandler { leaveChat() }

    val pendingMessages = remember(chatId) { mutableStateListOf<PendingChatMessage>() }

    // Clear typing state on exit
    DisposableEffect(chatId) {
        onDispose { viewModel.setTyping(null) }
    }

    // Debounced typing indicator broadcast
    LaunchedEffect(input) {
        if (input.isNotBlank()) {
            viewModel.setTyping(chatId)
            delay(3500L)
            viewModel.setTyping(null)
        } else {
            viewModel.setTyping(null)
        }
    }

    // A background or unaccepted request must not be marked seen.
    val inboxLifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val inboxLifecycleState by inboxLifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val hasCurrentPreview = chat?.let { com.example.data.model.InboxPolicy.hasViewedLatest(it, messages.lastOrNull()) } == true
    val canMarkRead = chat != null && incomingRequest == null && !isOtherBlocked &&
        inboxLifecycleState == androidx.lifecycle.Lifecycle.State.RESUMED && historyError == null && hasCurrentPreview
    LaunchedEffect(chat?.id, chat?.updatedAt, chat?.unreadBy, chat?.unreadCounts, messages.lastOrNull()?.id, canMarkRead, me.showReadReceipts) {
        if (canMarkRead) chat?.let { viewModel.markViewedChat(it, messages, me.showReadReceipts) }
    }
    LaunchedEffect(messages, me.userId) {
        // Reconcile optimistic messages confirmed by Firestore listener
        val confirmedIds = messages.mapNotNull { it.clientMessageId.ifBlank { null } }.toSet()
        pendingMessages.removeAll { it.clientMessageId in confirmedIds }
    }

    val listState = rememberLazyListState()
    var lastMessageCount by rememberSaveable(chatId) { mutableIntStateOf(0) }
    LaunchedEffect(messages.size + pendingMessages.size) {
        val total = messages.size + pendingMessages.size
        if (total > 0 && total > lastMessageCount) {
            if (lastMessageCount == 0 || listState.firstVisibleItemIndex >= (lastMessageCount - 5).coerceAtLeast(0)) listState.scrollToItem(total - 1)
            lastMessageCount = total
        }
    }
    val livePosts by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val verifiedFeedFriends by viewModel.feedFriendIdsState.collectAsStateWithLifecycle()
    val accessiblePosts = remember(livePosts, verifiedFeedFriends, blockedUsers, me.userId) {
        val blockedIds = blockedUsers.map { it.blockedUid }.toSet()
        (livePosts as? UiState.Success)?.data.orEmpty().filter { p ->
            com.example.core.PostAccessPolicy.sharedPreview(p, me.userId, verifiedFeedFriends, blockedIds)
        }.associateBy { it.id }
    }

    fun dispatchOptimisticMessage(
        type: String,
        text: String,
        mediaUrl: String = "",
        existingClientId: String? = null,
        replyMsgId: String = "",
        replyMsgText: String = ""
    ) {
        if (isOtherBlocked) {
            viewModel.showToast("Unblock this user in Settings to send messages.")
            return
        }
        val clientId = existingClientId ?: "msg_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        val existingIdx = pendingMessages.indexOfFirst { it.clientMessageId == clientId }
        val optimistic = PendingChatMessage(
            clientMessageId = clientId,
            chatId = chatId,
            senderId = me.userId,
            receiverId = otherUid,
            type = type,
            text = text,
            mediaUrl = mediaUrl,
            failed = false
        )
        if (existingIdx >= 0) pendingMessages[existingIdx] = optimistic
        else pendingMessages.add(optimistic)

        scope.launch {
            viewModel.chatRepo.sendMessage(
                chatId = chatId,
                otherUid = otherUid,
                type = type,
                text = text,
                mediaUrl = mediaUrl,
                clientMessageId = clientId,
                mediaSizeBytes = mediaUrl.length.toLong(),
                replyToMessageId = replyMsgId,
                replyToText = replyMsgText
            ).onFailure { err ->
                val idx = pendingMessages.indexOfFirst { it.clientMessageId == clientId }
                if (idx >= 0) {
                    pendingMessages[idx] = pendingMessages[idx].copy(
                        failed = true,
                        errorMessage = err.localizedMessage ?: "Failed to send"
                    )
                }
                viewModel.showToast(err.localizedMessage ?: "Failed to send message.")
            }
        }
    }

    // Zero-permission Photo & Video Picker
    val mediaPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            if (mime.startsWith("video/")) {
                viewModel.showToast("Video uploads need Firebase Storage configured in Firebase Console. Photos and GIF links work right now.")
                return@rememberLauncherForActivityResult
            }
            scope.launch {
                mediaUploadProgress = 0.3f
                MediaUtils.compressUriToDataUri(context, uri, maxDimension = 720, quality = 70)
                    .onSuccess { dataUri ->
                        mediaUploadProgress = 0.85f
                        dispatchOptimisticMessage(if (mime.contains("gif")) "gif" else "photo", if (mime.contains("gif")) "GIF" else "Photo", dataUri)
                        mediaUploadProgress = null
                    }
                    .onFailure {
                        mediaUploadProgress = null
                        viewModel.showToast("Could not process selected photo.")
                    }
            }
        }
    }

    // Camera capture
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) {
            scope.launch {
                mediaUploadProgress = 0.4f
                MediaUtils.compressUriToDataUri(context, uri, maxDimension = 720, quality = 70)
                    .onSuccess { dataUri ->
                        mediaUploadProgress = 0.85f
                        dispatchOptimisticMessage("photo", "Photo", dataUri)
                        mediaUploadProgress = null
                    }
                    .onFailure {
                        mediaUploadProgress = null
                        viewModel.showToast("Could not process captured photo.")
                    }
            }
        }
    }
    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val uri = MediaUtils.createCameraImageUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else viewModel.showToast("Camera permission required.")
    }

    // One-time foreground-only approximate location, never background tracking.
    fun fetchCurrentLocation() {
        if (locationLoading || locationSending) return
        locationLoading = true
        scope.launch {
            val cancellation = CancellationTokenSource()
            try {
                val request = CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                    .setMaxUpdateAgeMillis(LocationSharePolicy.MAX_FIX_AGE_MS)
                    .setDurationMillis(15_000L)
                    .build()
                val loc = LocationServices.getFusedLocationProviderClient(context)
                    .getCurrentLocation(request, cancellation.token).await()
                val approximate = loc?.let { LocationSharePolicy.approximate(it.latitude, it.longitude) }
                if (approximate != null) {
                    confirmLocation = approximate
                    locationMessageId = UUID.randomUUID().toString()
                } else viewModel.showToast("No recent location available. Enable location and try again.")
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { viewModel.showToast("Location unavailable. Check permission and location settings.") }
            finally { cancellation.cancel(); locationLoading = false }
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) fetchCurrentLocation()
        else viewModel.showToast("Location permission denied. No location was shared.")
    }

    val displayedMessages = remember(messages, searchInChat) {
        if (searchInChat.isBlank()) messages
        else messages.filter { it.text.contains(searchInChat, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.bgColor)
            .imePadding()
    ) {
        // Header: Back | Avatar + Name + Live Online/Last seen/Typing | Audio Call | Video Call | 3-dot Menu
        Surface(color = if (isDark) Color(0xFF281C2C) else Color.White, shadowElevation = 2.dp) {
            Column(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { leaveChat() }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = if (isDark) Color.White else SoftLoveDarkText
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenProfile(otherUid) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatar(
                            name = other?.fullName ?: "Friend",
                            photoUrl = other?.photoUrl.orEmpty(),
                            size = 38.dp,
                            showOnline = true,
                            online = isOtherOnlineVisible
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = other?.fullName ?: "Friend",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isDark) Color.White else SoftLoveDarkText,
                                maxLines = 1
                            )
                            Text(
                                text = headerSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isOtherTyping) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    isOtherTyping -> SoftLoveDeepPink
                                    isOtherOnlineVisible -> Color(0xFF2B9E66)
                                    isDark -> Color(0xFFD6B9C7)
                                    else -> SoftLoveSecondaryText
                                },
                                maxLines = 1
                            )
                        }
                    }

                    IconButton(
                        onClick = { requestAudioCall() },
                        enabled = activeCallId == null && !isStartingCall
                    ) {
                        Icon(Icons.Filled.Call, contentDescription = "Start audio call", tint = if (isDark) SoftLoveLightPink else SoftLoveDeepPink)
                    }

                    // Two-player partner games button
                    IconButton(
                        onClick = { onOpenGamesPicker(chatId, otherUid, other?.fullName ?: "Friend") },
                        modifier = Modifier.testTag("chat_games_button")
                    ) {
                        Icon(
                            Icons.Filled.SportsEsports,
                            contentDescription = "Play partner games",
                            tint = if (isDark) SoftLoveLightPink else SoftLoveDeepPink
                        )
                    }

                    // Existing 3-dot Menu
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "Chat options",
                                tint = if (isDark) Color.White else SoftLoveDarkText
                            )
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }, containerColor = Color.White) {
                            DropdownMenuItem(text = { Text("View Profile") }, onClick = { menuExpanded = false; onOpenProfile(otherUid) })
                            DropdownMenuItem(text = { Text("Play Games") }, onClick = { menuExpanded = false; onOpenGamesPicker(chatId, otherUid, other?.fullName ?: "Friend") })
                            DropdownMenuItem(text = { Text("Chat Theme") }, onClick = { menuExpanded = false; showThemeDialog = true })
                            DropdownMenuItem(text = { Text("Refresh messages") }, onClick = { menuExpanded = false; historyRetry++ })
                            DropdownMenuItem(text = { Text("Search in Conversation") }, onClick = { menuExpanded = false; showSearchBar = !showSearchBar })
                            DropdownMenuItem(
                                text = { Text(if (isMuted) "Unmute Notifications" else "Mute Notifications") },
                                onClick = {
                                    menuExpanded = false
                                    chat?.let { scope.launch { viewModel.chatRepo.toggleMuteChat(it) } }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Block User", color = SoftLoveDeepPink) },
                                onClick = {
                                    menuExpanded = false
                                    scope.launch {
                                        viewModel.socialRepo.blockUser(otherUid, other?.fullName.orEmpty())
                                        viewModel.showToast("User blocked.")
                                        onBack()
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Report User") },
                                onClick = {
                                    menuExpanded = false
                                    scope.launch {
                                        viewModel.socialRepo.submitReport("user", otherUid, "Reported from chat")
                                        viewModel.showToast("Report submitted.")
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Hide from my inbox") },
                                onClick = { menuExpanded = false; confirmHideChat = true }
                            )
                        }
                    }
                }
                if (showSearchBar) {
                    OutlinedTextField(
                        value = searchInChat,
                        onValueChange = { searchInChat = it },
                        placeholder = { Text("Search messages...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
                mediaUploadProgress?.let { progress ->
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = SoftLoveDeepPink,
                        trackColor = SoftLoveLightPink
                    )
                }
            }
        }

        val liveLocationRepo = remember(viewModel) {
            com.example.data.repository.LiveLocationRepository(viewModel.socialRepo.firestoreDb)
        }
        com.example.ui.screens.inbox.LiveLocationPanel(
            chatId = chatId, myUid = me.userId, peerUid = otherUid,
            peerName = other?.fullName?.ifBlank { "this contact" } ?: "this contact",
            permittedChat = chat?.status == "active" && !isOtherBlocked,
            showPrompt = showLiveLocationPrompt, dismissPrompt = { showLiveLocationPrompt = false },
            repository = liveLocationRepo, toast = viewModel::showToast
        )

        // Messages list with pagination + optimistic rendering
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (historyError != null) item(key="message_load_error") {
                TextButton(onClick={historyRetry++},modifier=Modifier.fillMaxWidth()) { Text("${historyError} · Retry") }
            }
            if (totalMessageCount > messages.size && searchInChat.isBlank()) {
                item(key = "load_older") {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { pageLimit += 40 }) {
                            Text("Load earlier messages (${totalMessageCount - messages.size} more)", color = SoftLoveDeepPink)
                        }
                    }
                }
            }

            itemsIndexed(displayedMessages, key = { _, m -> m.id }) { idx, msg ->
                val dateHeader = MediaUtils.formatDateHeader(msg.createdAt?.toDate()?.time ?: 0L)
                val prevHeader = if (idx > 0) MediaUtils.formatDateHeader(displayedMessages[idx - 1].createdAt?.toDate()?.time ?: 0L) else ""
                if (idx == 0 || dateHeader != prevHeader) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.08f)
                        ) {
                            Text(
                                text = dateHeader,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isDark) Color.White else SoftLoveSecondaryText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                val deliveryState = when {
                    msg.senderId != me.userId -> null
                    otherUid in msg.readBy -> LocalDeliveryState.READ
                    otherUid in msg.deliveredBy -> LocalDeliveryState.DELIVERED
                    else -> LocalDeliveryState.SENT
                }

                ChatBubble(
                    msg = msg,
                    onOpenPost = onOpenPost,
                    onOpenStory = onOpenStory,
                    storyRepo = viewModel.storyV2Repo,
                    liveSharedPost = accessiblePosts[msg.sharedPost?.postId]?.takeIf { it.authorId == msg.sharedPost?.authorId },
                    sharedPostLoading = livePosts is UiState.Loading,
                    isMine = msg.senderId == me.userId,
                    deliveryState = deliveryState,
                    theme = theme,
                    onReply = {
                        editingMessage = null
                        replyingTo = msg
                    },
                    onEdit = {
                        replyingTo = null
                        editingMessage = msg
                        input = msg.text
                    },
                    onDelete = {
                        scope.launch {
                            viewModel.chatRepo.deleteMessage(chatId, msg.id)
                                .onFailure { viewModel.showToast("Could not delete message.") }
                        }
                    },
                    onAcceptGame = {
                        scope.launch {
                            viewModel.gameRepo.respondToInvite(msg.gameSessionId, true)
                            viewModel.chatRepo.updateGameInviteStatus(chatId, msg.id, "active")
                            onOpenGameSession(msg.gameSessionId)
                        }
                    },
                    onDeclineGame = {
                        scope.launch {
                            viewModel.gameRepo.respondToInvite(msg.gameSessionId, false)
                            viewModel.chatRepo.updateGameInviteStatus(chatId, msg.id, "declined")
                        }
                    },
                    onOpenGame = {
                        if (msg.gameSessionId.isNotBlank()) onOpenGameSession(msg.gameSessionId)
                    },
                    onReact = { emoji ->
                        scope.launch {
                            viewModel.chatRepo.reactToMessage(chatId, msg.id, emoji)
                                .onFailure { viewModel.showToast("Could not react to message.") }
                        }
                    },
                    onOpenLocation = { lat, lng ->
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lng?q=$lat,$lng"))
                        try { context.startActivity(intent) }
                        catch (_: ActivityNotFoundException) { viewModel.showToast("No maps app installed.") }
                    }
                )
            }

            // Optimistic pending / failed messages
            items(pendingMessages, key = { "opt_${it.clientMessageId}" }) { pending ->
                OptimisticBubble(
                    pending = pending,
                    theme = theme,
                    onRetry = {
                        dispatchOptimisticMessage(
                            type = pending.type,
                            text = pending.text,
                            mediaUrl = pending.mediaUrl,
                            existingClientId = pending.clientMessageId
                        )
                    }
                )
            }
        }

        // Quick emoji bar
        if (showEmojiBar) {
            val emojis = listOf("❤️", "😊", "😂", "🥺", "✨", "🥰", "😍", "🙏", "🎉", "🌸", "💕", "🔥")
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(emojis) { _, emoji ->
                    Text(
                        text = emoji,
                        fontSize = 24.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { input += emoji }
                            .padding(6.dp)
                    )
                }
            }
        }

        // Bottom composer — EXACT PLACEMENT: LEFT (+) | CENTER input | RIGHT Emoji + Send
        Surface(color = if (isDark) Color(0xFF281C2C) else Color.White, shadowElevation = 4.dp) {
            Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                val bannerTarget = editingMessage ?: replyingTo
                if (bannerTarget != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SoftLoveLightPink.copy(alpha = if (isDark) 0.25f else 0.55f))
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (editingMessage != null) {
                                "Editing message"
                            } else {
                                "Replying to: ${bannerTarget.text.take(60)}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDark) Color.White else SoftLoveDarkText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftLoveDeepPink,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                if (editingMessage != null) input = ""
                                editingMessage = null
                                replyingTo = null
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { showAttachSheet = true },
                        modifier = Modifier.testTag("chat_plus_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(SoftLoveLightPink),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Attachments", tint = SoftLoveDeepPink)
                        }
                    }

                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text(if (isOtherBlocked) "Blocked user" else "Type a message...") },
                        enabled = !isOtherBlocked,
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SoftLoveDeepPink,
                            unfocusedBorderColor = SoftLoveBorder,
                            focusedContainerColor = if (isDark) Color(0xFF392B3E) else Color(0xFFFFF8FA),
                            unfocusedContainerColor = if (isDark) Color(0xFF392B3E) else Color(0xFFFFF8FA),
                            focusedTextColor = if (isDark) Color.White else SoftLoveDarkText,
                            unfocusedTextColor = if (isDark) Color.White else SoftLoveDarkText
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )

                    IconButton(onClick = { showEmojiBar = !showEmojiBar }) {
                        Icon(
                            Icons.Filled.EmojiEmotions,
                            contentDescription = "Emoji",
                            tint = if (showEmojiBar) SoftLoveDeepPink else SoftLoveSecondaryText
                        )
                    }

                    if (input.isNotBlank()) {
                        IconButton(
                            onClick = {
                                val txt = input.trim()
                                val editTarget = editingMessage
                                val replyTarget = replyingTo
                                input = ""
                                editingMessage = null
                                replyingTo = null
                                showEmojiBar = false
                                viewModel.setTyping(null)
                                if (editTarget != null) {
                                    scope.launch {
                                        viewModel.chatRepo.editMessage(chatId, editTarget.id, txt)
                                            .onFailure { viewModel.showToast("Could not edit message.") }
                                    }
                                } else {
                                    dispatchOptimisticMessage(
                                        type = "text",
                                        text = txt,
                                        replyMsgId = replyTarget?.id.orEmpty(),
                                        replyMsgText = replyTarget?.text.orEmpty().take(120)
                                    )
                                }
                            },
                            modifier = Modifier.testTag("chat_send_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = SoftLoveDeepPink)
                        }
                    }
                }
            }
        }
    }

    // Chat Plus (+) Attachment Bottom Sheet
    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            containerColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Share in Chat", style = MaterialTheme.typography.headlineMedium, color = SoftLoveDarkText)
                Spacer(modifier = Modifier.height(6.dp))
                AttachOptionRow(Icons.Filled.PhotoLibrary, "Photo / Video", "Pick image from gallery (videos need Storage)") {
                    showAttachSheet = false
                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                }
                AttachOptionRow(Icons.Filled.CameraAlt, "Camera", "Take a photo right now") {
                    showAttachSheet = false
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        val uri = MediaUtils.createCameraImageUri(context)
                        pendingCameraUri = uri
                        cameraLauncher.launch(uri)
                    } else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                }
                AttachOptionRow(Icons.Filled.Gif, "GIF Link", "Send an HTTPS GIF URL") {
                    showAttachSheet = false
                    showGifDialog = true
                }
                AttachOptionRow(Icons.Filled.SportsEsports, "Games", "Play Tic-Tac-Toe, Ludo, RPS or Connect Four") {
                    showAttachSheet = false
                    onOpenGamesPicker(chatId, otherUid, other?.fullName ?: "Friend")
                }
                AttachOptionRow(Icons.Filled.Mood, "Indian Memes", "Browse categories & custom stickers") {
                    showAttachSheet = false
                    showMemesSheet = true
                }
                if (chat?.status == "active" && !isOtherBlocked) {
                    AttachOptionRow(Icons.Filled.LocationOn, "Live location", "Share only while this chat stays open") {
                        showAttachSheet = false
                        showLiveLocationPrompt = true
                    }
                }
                AttachOptionRow(Icons.Filled.LocationOn, "Location", "Share current location once") {
                    showAttachSheet = false
                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                    if (granted) fetchCurrentLocation()
                    else locationPermLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            }
        }
    }

    if (showGifDialog) {
        AlertDialog(
            onDismissRequest = { showGifDialog = false },
            containerColor = Color.White,
            title = { Text("Send GIF URL", color = SoftLoveDarkText) },
            text = {
                OutlinedTextField(
                    value = gifUrlInput,
                    onValueChange = { gifUrlInput = it },
                    placeholder = { Text("https://...gif") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = gifUrlInput.trim()
                        if (clean.startsWith("https://")) {
                            showGifDialog = false
                            gifUrlInput = ""
                            dispatchOptimisticMessage("gif", "GIF", clean)
                        } else {
                            viewModel.showToast("Please enter a valid https:// GIF URL.")
                        }
                    }
                ) { Text("Send", color = SoftLoveDeepPink) }
            },
            dismissButton = { TextButton(onClick = { showGifDialog = false }) { Text("Cancel") } }
        )
    }

    // Chat Theme Selector
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            containerColor = Color.White,
            title = { Text("Choose Chat Theme", color = SoftLoveDarkText) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChatThemeOption.entries.forEach { option ->
                        val selected = option == theme
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !themeSaving) {
                                    themeSaving = true
                                    scope.launch {
                                        try {
                                            viewModel.chatRepo.updateChatTheme(chatId, option.label)
                                                .onSuccess { showThemeDialog = false; viewModel.showToast("Theme changed to ${option.label}") }
                                                .onFailure { viewModel.showToast(ChatSyncPolicy.failure(it, "Chat theme")) }
                                        } finally { themeSaving = false }
                                    }
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = option.bgColor,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) SoftLoveDeepPink else SoftLoveBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(option.outgoingColor))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(option.label, color = option.incomingTextColor, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showThemeDialog = false }) { Text("Done", color = SoftLoveDeepPink) } }
        )
    }

    if (confirmHideChat) {
        AlertDialog(onDismissRequest = { confirmHideChat = false }, title = { Text("Hide this chat?") },
            text = { Text("This only hides it from your inbox until a new message. No chat or messages are deleted.") },
            confirmButton = { TextButton(onClick = {
                confirmHideChat = false
                scope.launch {
                    try {
                        viewModel.inboxRepo.preference(me.userId, chatId, mapOf(
                            "hiddenAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(), "markedUnread" to false))
                        onBack()
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { viewModel.showToast(ChatSyncPolicy.preferenceFailure(e)) }
                }
            }) { Text("Hide") } }, dismissButton = { TextButton(onClick = { confirmHideChat = false }) { Text("Cancel") } })
    }

    if (locationLoading) {
        AlertDialog(onDismissRequest = {}, title = { Text("Finding approximate location…") },
            text = { Text("No location is sent until you confirm.") }, confirmButton = {})
    }

    // Confirm location share
    confirmLocation?.let { (lat, lng) ->
        AlertDialog(
            onDismissRequest = { if (!locationSending) confirmLocation = null },
            containerColor = Color.White,
            title = { Text("Share Current Location?") },
            text = { Text("Send approximate coordinates (${LocationSharePolicy.label(lat, lng)}) to this chat once? The recipient may retain the message. No continuous tracking.") },
            confirmButton = {
                TextButton(
                    enabled = !locationSending,
                    onClick = {
                        locationSending = true
                        scope.launch {
                            try {
                                viewModel.chatRepo.sendMessage(
                                    chatId = chatId, otherUid = otherUid, type = "location",
                                    text = "Approximate location", clientMessageId = locationMessageId,
                                    lat = lat, lng = lng, locationLabel = LocationSharePolicy.label(lat, lng)
                                ).onSuccess { confirmLocation = null }
                                    .onFailure { viewModel.showToast(ChatSyncPolicy.failure(it, "Location message")) }
                            } finally { locationSending = false }
                        }
                    }
                ) { Text(if (locationSending) "Sending…" else "Send Once", color = SoftLoveDeepPink) }
            },
            dismissButton = { TextButton(enabled = !locationSending, onClick = { confirmLocation = null }) { Text("Cancel") } }
        )
    }


    val showIncomingCall = incomingForChat != null && activeCallId == null && !isStartingCall
    val showCallScreen = activeCallId != null || isStartingCall || showIncomingCall
    if (showCallScreen) {
        Dialog(
            onDismissRequest = { if (activeCallId != null) endAudioCall() },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            val isIncoming = showIncomingCall
            val displayName = other?.fullName?.takeIf { it.isNotBlank() } ?: "For You contact"
            val statusText = when {
                isIncoming -> "Incoming voice call"
                isStartingCall -> if (pendingIncomingCall != null) "Answering call…" else "Calling…"
                callStatus == "ringing" -> "Ringing…"
                callStatus == "accepted" || callStatus == "connecting" -> "Connecting…"
                connectedAtMillis > 0L && callStatus == "reconnecting" -> "Reconnecting…  %02d:%02d".format(connectedSeconds / 60, connectedSeconds % 60)
                connectedAtMillis > 0L -> "%02d:%02d".format(connectedSeconds / 60, connectedSeconds % 60)
                callStatus == "reconnecting" -> "Reconnecting…"
                callStatus == "failed" -> callError ?: "Connection failed"
                else -> "Voice call"
            }
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFF17121F)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 42.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("FOR YOU", color = Color.White.copy(alpha = .7f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(58.dp))
                        Box(
                            modifier = Modifier.size(132.dp).clip(CircleShape).background(SoftLoveDeepPink),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(displayName.firstOrNull()?.uppercase() ?: "F", color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(24.dp))
                        Text(displayName, color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(10.dp))
                        Text(statusText, color = Color.White.copy(alpha = .78f), fontSize = 16.sp)
                        if (callError != null && !isIncoming) {
                            Spacer(Modifier.height(12.dp))
                            Text(callError!!, color = Color(0xFFFF9EAA), fontSize = 13.sp)
                        }
                        if (!isIncoming && callStatus != "connected" && callStatus != "failed") {
                            Spacer(Modifier.height(24.dp))
                            CircularProgressIndicator(color = SoftLoveLightPink, modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                        }
                    }
                    if (isIncoming) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.FilledTonalButton(
                                onClick = {
                                    val call = incomingForChat
                                    if (call != null) {
                                        // Silence the call alert before waiting for Firestore.
                                        (context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
                                            .cancel(("call_${call.id}").hashCode())
                                        scope.launch {
                                            runCatching { viewModel.callRepo.updateStatus(call.id, "rejected") }
                                                .onFailure { callError = it.localizedMessage ?: "Could not reject call." }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFFB3261E), contentColor = Color.White)
                            ) { Icon(Icons.Filled.CallEnd, contentDescription = null); Text(" Reject") }
                            androidx.compose.material3.Button(
                                onClick = { incomingForChat?.let { requestAudioCall(it) } },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168A55), contentColor = Color.White)
                            ) { Icon(Icons.Filled.Call, contentDescription = null); Text(" Accept") }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.FilledTonalButton(
                                onClick = { muted = !muted; callSession?.setMuted(muted) },
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF393341), contentColor = Color.White)
                            ) {
                                Icon(if (muted) Icons.Filled.MicOff else Icons.Filled.Mic, contentDescription = null)
                                Text(if (muted) " Unmute" else " Mute")
                            }
                            androidx.compose.material3.Button(
                                onClick = { endAudioCall() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB3261E), contentColor = Color.White)
                            ) { Icon(Icons.Filled.CallEnd, contentDescription = null); Text(" End call") }
                        }
                    }
                }
            }
        }
    }

    // Capture the specific session. Changing the call ID must not dispose
    // the *new* microphone/peer connection through a mutable state reference.
    val sessionForCleanup = callSession
    DisposableEffect(sessionForCleanup) {
        onDispose { sessionForCleanup?.close() }
    }
    DisposableEffect(chatId) {
        onDispose { WebRtcCallClient.releaseCallAudioFocus(context) }
    }

    if (showMemesSheet) {
        IndianMemesSheet(
            viewModel = viewModel,
            onDismiss = { showMemesSheet = false },
            onSendSticker = { title, mediaDataUri ->
                showMemesSheet = false
                dispatchOptimisticMessage("meme", title, mediaDataUri)
            }
        )
    }
}

@Composable
private fun AttachOptionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = SoftLoveLightPink.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, SoftLoveBorder)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(42.dp).clip(CircleShape).background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = SoftLoveDeepPink)
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = SoftLoveDarkText)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
            }
        }
    }
}

@Composable
private fun OptimisticBubble(
    pending: PendingChatMessage,
    theme: ChatThemeOption,
    onRetry: () -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Surface(
            modifier = Modifier.widthIn(max = 280.dp),
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp),
            color = if (pending.failed) Color(0xFFB3261E) else theme.outgoingColor.copy(alpha = 0.78f),
            shadowElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (pending.mediaUrl.isNotBlank() && pending.type in listOf("photo", "meme", "gif")) {
                    MediaImage(
                        mediaUrl = pending.mediaUrl,
                        contentDescription = pending.text,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                Text(pending.text, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    if (pending.failed) {
                        Icon(Icons.Filled.ErrorOutline, contentDescription = "Failed", tint = Color.White, modifier = Modifier.size(13.dp))
                        Text(
                            text = "Failed • Tap to retry",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable(onClick = onRetry)
                        )
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Retry",
                            tint = Color.White,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable(onClick = onRetry)
                        )
                    } else {
                        Icon(Icons.Filled.Schedule, contentDescription = "Sending", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(12.dp))
                        Text("Sending...", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    msg: ChatMessage,
    isMine: Boolean,
    deliveryState: LocalDeliveryState?,
    theme: ChatThemeOption,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAcceptGame: () -> Unit,
    onDeclineGame: () -> Unit,
    onOpenGame: () -> Unit,
    onReact: (String?) -> Unit,
    onOpenLocation: (Double, Double) -> Unit,
    onOpenPost: (String) -> Unit,
    onOpenStory: (String) -> Unit = {},
    storyRepo: com.example.data.repository.StoryV2Repository? = null,
    liveSharedPost: Post? = null,
    sharedPostLoading: Boolean = false
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showReactionPicker by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Box {
            Surface(
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .pointerInput(msg.id, msg.deleted, msg.sharedPost, msg.storyShare) {
                        detectTapGestures(
                            onTap = { if (!msg.deleted) {
                                val postId = msg.sharedPost?.postId
                                val storyId = msg.storyShare?.storyId
                                if (msg.type == "shared_post" && postId != null && com.example.core.PostLinks.validId(postId)) onOpenPost(postId)
                                else if (msg.type in listOf("story_share","story_reply") && storyId != null && com.example.core.PostLinks.validId(storyId)) onOpenStory(storyId)
                                else menuExpanded = true
                            } },
                            onLongPress = { if (!msg.deleted) showReactionPicker = true }
                        )
                    },
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (isMine) 18.dp else 4.dp,
                    bottomEnd = if (isMine) 4.dp else 18.dp
                ),
                color = if (isMine) theme.outgoingColor else theme.incomingColor,
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val txtColor = if (isMine) theme.outgoingTextColor else theme.incomingTextColor

                    if (!msg.deleted && msg.replyToText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = if (isMine) 0.16f else 0.06f)
                        ) {
                            Text(
                                text = msg.replyToText,
                                color = txtColor.copy(alpha = 0.88f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (msg.deleted) {
                        Text(
                            text = "This message was deleted",
                            color = txtColor.copy(alpha = 0.72f),
                            fontStyle = FontStyle.Italic,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else when (msg.type) {
                        "story_share", "story_reply" -> {
                            val shared = msg.storyShare
                            if(shared != null && storyRepo != null) com.example.ui.screens.stories.StoryChatCard(shared,storyRepo,onOpenStory,txtColor)
                            else Text("Story unavailable",color=txtColor)
                            if(msg.text.isNotBlank()) Text(msg.text,color=txtColor)
                        }
                        "shared_post" -> {
                            val shared = msg.sharedPost
                            val post = liveSharedPost
                            if (sharedPostLoading) Text("Loading post…", color = txtColor)
                            else if (shared == null || post == null) {
                                Text("Post unavailable", color = txtColor)
                                if(shared != null && shared.postId.isNotBlank()) Text("Check post again", color = txtColor,
                                    modifier = Modifier.clickable { onOpenPost(shared.postId) }, style = MaterialTheme.typography.labelMedium)
                                if(msg.text.isNotBlank()) Text(msg.text,color=txtColor)
                            }
                            else {
                                Column(Modifier.fillMaxWidth().clickable { onOpenPost(post.id) }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        UserAvatar(post.authorName, post.authorPhotoUrl, size = 28.dp)
                                        Text("@${post.authorUsername}", fontWeight = FontWeight.Bold, color = txtColor)
                                    }
                                    if(post.mediaType=="carousel")Text("Carousel · ${post.mediaUrls.size} media",color=txtColor)
                                    if(com.example.core.CarouselMediaPolicy.kindAt(post,0)=="video"){
                                        if(post.mediaType=="carousel")ProfileVideoThumbnail(post,Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(10.dp)))
                                        else Text("▶ Video",color=txtColor)
                                    }else if(post.mediaUrls.isNotEmpty())PostSlotImage(post,0,"Post preview",Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(10.dp)))
                                    if (post.caption.isNotBlank()) Text(post.caption, maxLines = 2, overflow = TextOverflow.Ellipsis, color = txtColor)
                                    Text("Open post", color = txtColor, style = MaterialTheme.typography.labelMedium)
                                }
                                if (msg.text.isNotBlank()) Text(msg.text, color = txtColor)
                            }
                        }
                        "photo", "meme", "gif" -> {
                            if (msg.mediaUrl.isNotBlank()) {
                                MediaImage(
                                    mediaUrl = msg.mediaUrl,
                                    contentDescription = msg.text,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        
                                )
                            }
                            if (msg.text.isNotBlank()) {
                                Text(msg.text, color = txtColor, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        "location" -> {
                            Row(
                                modifier = Modifier.clickable {
                                    if (msg.lat != null && msg.lng != null) onOpenLocation(msg.lat, msg.lng)
                                },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = txtColor)
                                Column {
                                    Text("Shared Location", color = txtColor, fontWeight = FontWeight.Bold)
                                    Text(msg.locationLabel.ifBlank { "Tap to open map" }, color = txtColor.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        "game_invite" -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Filled.SportsEsports, contentDescription = null, tint = txtColor)
                                    Text(msg.text, color = txtColor, fontWeight = FontWeight.Bold)
                                }
                                when {
                                    msg.gameStatus == "declined" -> Text("Invite declined", color = txtColor.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall)
                                    msg.gameStatus == "active" || isMine -> {
                                        Button(
                                            onClick = onOpenGame,
                                            colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Open Game", color = SoftLoveDeepPink, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    else -> {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Button(
                                                onClick = onAcceptGame,
                                                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                                shape = RoundedCornerShape(10.dp)
                                            ) { Text("Accept", color = SoftLoveDeepPink) }
                                            OutlinedButton(onClick = onDeclineGame, shape = RoundedCornerShape(10.dp)) {
                                                Text("Decline", color = txtColor)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> Text(msg.text, color = txtColor, style = MaterialTheme.typography.bodyMedium)
                    }

                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (msg.edited && !msg.deleted) {
                            Text(
                                text = "edited",
                                color = txtColor.copy(alpha = 0.65f),
                                fontSize = 10.sp,
                                fontStyle = FontStyle.Italic
                            )
                        }
                        Text(
                            text = MediaUtils.formatClockTime(msg.createdAt?.toDate()?.time ?: 0L),
                            color = txtColor.copy(alpha = 0.72f),
                            fontSize = 10.sp
                        )
                        if (deliveryState != null) {
                            when (deliveryState) {
                                LocalDeliveryState.READ -> Icon(
                                    Icons.Filled.DoneAll,
                                    contentDescription = "Read",
                                    tint = if (isMine && theme == ChatThemeOption.SOFT_LOVE) Color(0xFF9DF0FF) else SoftLovePrimaryPink,
                                    modifier = Modifier.size(13.dp)
                                )
                                LocalDeliveryState.DELIVERED -> Icon(
                                    Icons.Filled.DoneAll,
                                    contentDescription = "Delivered",
                                    tint = txtColor.copy(alpha = 0.78f),
                                    modifier = Modifier.size(13.dp)
                                )
                                LocalDeliveryState.SENT -> Icon(
                                    Icons.Filled.Done,
                                    contentDescription = "Sent",
                                    tint = txtColor.copy(alpha = 0.72f),
                                    modifier = Modifier.size(12.dp)
                                )
                                else -> Unit
                            }
                        }
                    }
                    if (msg.reactions.isNotEmpty()) {
                        Text(
                            text = msg.reactions.values.joinToString("  "),
                            color = txtColor,
                            fontSize = 13.sp,
                            modifier = Modifier.align(Alignment.End)
                        )
                    }
                }
            }

            if (showReactionPicker) {
                Surface(
                    modifier = Modifier.align(if (isMine) Alignment.CenterEnd else Alignment.CenterStart)
                        .padding(top = 6.dp),
                    color = Color.White,
                    shape = RoundedCornerShape(999.dp),
                    shadowElevation = 6.dp,
                    border = BorderStroke(1.dp, Color(0xFFF0DCE5))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("❤️", "😍", "😂", "🥹", "🔥", "👍", "😘", "💋").forEach { emoji ->
                            Text(
                                text = emoji,
                                fontSize = 21.sp,
                                modifier = Modifier.clickable {
                                    showReactionPicker = false
                                    onReact(emoji)
                                }
                            )
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = Color.White
            ) {
                DropdownMenuItem(
                    text = { Text("Reply") },
                    onClick = { menuExpanded = false; onReply() }
                )
                if (msg.reactions.isNotEmpty()) {
                    DropdownMenuItem(
                        text = { Text("Remove my reaction") },
                        onClick = { menuExpanded = false; onReact(null) }
                    )
                }
                if (isMine && msg.type == "text") {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        onClick = { menuExpanded = false; onEdit() }
                    )
                }
                if (isMine) {
                    DropdownMenuItem(
                        text = { Text("Delete", color = SoftLoveDeepPink) },
                        onClick = { menuExpanded = false; onDelete() }
                    )
                }
            }
        }
    }
}

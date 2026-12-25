package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.VoiceGreetingManager
import com.example.data.model.AppNotification
import com.example.data.model.BlockedUser
import com.example.data.model.ChatThread
import com.example.data.model.DirectoryEntry
import com.example.data.model.FavoriteMeme
import com.example.data.model.FriendRequest
import com.example.data.model.Friendship
import com.example.data.model.Post
import com.example.data.model.Story
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.AiCompanionRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.CallSignalingRepository
import com.example.data.repository.CallSession
import com.example.data.repository.GameRepository
import com.example.data.repository.SocialRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    val currentUserId: String,
    val socialRepo: SocialRepository,
    val chatRepo: ChatRepository,
    val callRepo: CallSignalingRepository,
    val gameRepo: GameRepository,
    val aiRepo: AiCompanionRepository,
    val voiceManager: VoiceGreetingManager
) : ViewModel() {
    val storyV2Repo = com.example.data.repository.StoryV2Repository(socialRepo.firestoreDb)

    private fun <T> Flow<T>.toSafeUiState(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fsErr = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsErr == null && error is CancellationException) throw error
                val root = fsErr ?: error
                Log.w("MainVM", "Error in $tag", root)
                emit(UiState.Error(root.localizedMessage ?: "Failed to load $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private fun <T> Flow<T>.toSafeStateFlow(tag: String, initialValue: T): StateFlow<T> =
        this.catch { error ->
            val fsErr = generateSequence<Throwable>(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.w("MainVM", "$tag error", fsErr ?: error)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), initialValue)

    val profileState: StateFlow<UiState<UserProfile?>> =
        socialRepo.observeProfile(currentUserId).toSafeUiState("profile")

    val directoryState: StateFlow<List<DirectoryEntry>> =
        socialRepo.observeDirectory().toSafeStateFlow("Directory", emptyList())

    private val refreshGeneration = MutableStateFlow(0)
    val feedRefreshGeneration = refreshGeneration.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing = _refreshing.asStateFlow()

    fun refreshHome() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            try {
                socialRepo.refreshHome(currentUserId)
                (profileState.value as? UiState.Success)?.data?.let(::ensureDailyBotShayari)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { showToast("Could not refresh: check your connection.") }
            finally {
                refreshGeneration.value += 1
                _refreshing.value = false
            }
        }
    }

    val friendRequestsState: StateFlow<List<FriendRequest>> =
        refreshGeneration.flatMapLatest {
            socialRepo.observeFriendRequests(currentUserId).catch { Log.w("MainVM", "Requests listener", it) }
        }.toSafeStateFlow("Requests", emptyList())

    val friendshipsState: StateFlow<List<Friendship>> =
        refreshGeneration.flatMapLatest {
            socialRepo.observeFriendships(currentUserId).catch { Log.w("MainVM", "Friendships listener", it) }
        }.toSafeStateFlow("Friendships", emptyList())

    val feedPostsState: StateFlow<UiState<List<Post>>> =
        refreshGeneration.flatMapLatest {
            combine(socialRepo.observePublicAndFriendsPosts(), socialRepo.observeMyPosts(currentUserId)) { shared, mine ->
                (shared + mine).distinctBy { it.id }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }.map<List<Post>, UiState<List<Post>>> { UiState.Success(it) }
                .catch { emit(UiState.Error(it.localizedMessage ?: "Could not load posts")) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val myPostsState: StateFlow<List<Post>> =
        socialRepo.observeMyPosts(currentUserId).toSafeStateFlow("MyPosts", emptyList())

    private val _storyError = MutableStateFlow<String?>(null)
    val storyError = _storyError.asStateFlow()
    val storiesState: StateFlow<List<Story>> =
        refreshGeneration.flatMapLatest {
            socialRepo.observeActiveStories().map { stories -> _storyError.value = null; stories }
                .retryWhen { error, attempt ->
                    if (error is CancellationException) throw error
                    _storyError.value = "Could not load stories. Retrying…"
                    Log.w("MainVM", "Stories listener retry", error)
                    delay((1_000L * (attempt + 1)).coerceAtMost(30_000L))
                    true
                }
        }.toSafeStateFlow("Stories", emptyList())

    val savedPostIdsState: StateFlow<Set<String>> =
        refreshGeneration.flatMapLatest { socialRepo.observeSavedPostIds(currentUserId) }.toSafeStateFlow("SavedPosts", emptySet())

    val likedPostIdsState: StateFlow<Set<String>> =
        combine(feedPostsState, friendshipsState) { state, friends ->
            val uids = friendUidsFrom(friends)
            (state as? UiState.Success)?.data.orEmpty().filter {
                it.authorId == currentUserId || it.audience == "public" || (it.audience == "friends" && it.authorId in uids)
            }.map { it.id }.toSet()
        }.distinctUntilChanged().flatMapLatest { ids ->
            socialRepo.observeLikedPostIds(currentUserId, ids)
        }.toSafeStateFlow("LikedPosts", emptySet())

    val hiddenPostIdsState: StateFlow<Set<String>> =
        refreshGeneration.flatMapLatest { socialRepo.observeHiddenPostIds(currentUserId) }.toSafeStateFlow("HiddenPosts", emptySet())

    val notificationsState: StateFlow<List<AppNotification>> =
        socialRepo.observeNotifications(currentUserId).toSafeStateFlow("Notifications", emptyList())

    val chatsState: StateFlow<List<ChatThread>> =
        chatRepo.observeChats(currentUserId).toSafeStateFlow("Chats", emptyList())

    val incomingCallsState: StateFlow<List<CallSession>> =
        callRepo.observeIncomingCalls(currentUserId).toSafeStateFlow("IncomingCalls", emptyList())

    val blockedUsersState: StateFlow<List<BlockedUser>> =
        socialRepo.observeBlockedUsers(currentUserId).toSafeStateFlow("BlockedUsers", emptyList())

    val favoriteMemesState: StateFlow<List<FavoriteMeme>> =
        socialRepo.observeFavoriteMemes(currentUserId).toSafeStateFlow("FavoriteMemes", emptyList())

    data class AiReplyState(val sending:Boolean=false,val partial:String="",val error:String?=null)
    private val _aiReplyStates = MutableStateFlow<Map<String,AiReplyState>>(emptyMap())
    val aiReplyStates = _aiReplyStates.asStateFlow()

    fun sendAiReply(profile:UserProfile, botId:String, history:List<com.example.data.model.AiMessage>, text:String) {
        if (_aiReplyStates.value[botId]?.sending == true || text.isBlank()) return
        fun set(state:AiReplyState) { _aiReplyStates.value = _aiReplyStates.value + (botId to state) }
        set(AiReplyState(sending=true))
        viewModelScope.launch {
            try {
                val result=aiRepo.sendMessageAndStreamReply(profile.userId,botId,profile.fullName,history,text) { partial ->
                    set(AiReplyState(sending=true,partial=partial))
                }
                set(AiReplyState(error=result.exceptionOrNull()?.localizedMessage))
            } catch(e:CancellationException) { throw e }
            catch(e:Exception) { Log.e("AiReply","AI reply failed: "+e.javaClass.simpleName);set(AiReplyState(error="AI reply unavailable. Retry.")) }
        }
    }

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun setOnline(online: Boolean) {
        val me = (profileState.value as? UiState.Success)?.data
        viewModelScope.launch {
            socialRepo.setOnlinePresence(
                online = online,
                showOnline = me?.showOnline ?: true,
                showLastSeen = me?.showLastSeen ?: true
            )
        }
    }

    fun setTyping(chatId: String?) {
        viewModelScope.launch { socialRepo.setTypingState(chatId) }
    }

    fun playAppOpenGreeting(profile: UserProfile) {
        voiceManager.playAppOpenGreetingIfNeeded(
            name = profile.fullName,
            gender = profile.gender,
            enabled = profile.voiceOpenEnabled && !profile.voiceMuted
        )
    }

    fun playPostTapGreeting(profile: UserProfile) {
        voiceManager.playPostTapGreeting(
            viewerName = profile.fullName,
            viewerGender = profile.gender,
            enabled = profile.voicePostTapEnabled && !profile.voiceMuted
        )
    }

    private var dailyBotJob: Job? = null
    private var dailyBotDate: String? = null
    fun ensureDailyBotShayari(profile: UserProfile) {
        val today = AiCompanionRepository.todayIstDateKey()
        if (dailyBotJob?.isActive == true || dailyBotDate == today) return
        dailyBotJob = viewModelScope.launch {
            if (aiRepo.ensureDailyBotShayariPosts(profile)) dailyBotDate = today
        }
    }

    fun checkAndPlayScheduledGreeting(profile: UserProfile) {
        viewModelScope.launch {
            val played = voiceManager.playScheduledGreetingIfUnplayed(
                db = socialRepo.firestoreDb,
                uid = profile.userId,
                gender = profile.gender,
                scheduleEnabled = profile.voiceScheduleEnabled,
                muted = profile.voiceMuted
            )
            if (!played.isNullOrBlank()) {
                showToast(played)
            }
        }
    }

    fun friendUidsFrom(friendships: List<Friendship>): Set<String> =
        friendships.flatMap { it.participantUids }.filterNot { it == currentUserId }.toSet()

    fun directoryById(directory: List<DirectoryEntry>, uid: String): DirectoryEntry? =
        directory.firstOrNull { it.userId == uid }

    override fun onCleared() {
        super.onCleared()
        voiceManager.resetSessionFlag()
    }
}

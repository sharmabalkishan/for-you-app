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

    private val refreshGeneration = MutableStateFlow(0)
    val directoryState: StateFlow<List<DirectoryEntry>> =
        refreshGeneration.flatMapLatest { socialRepo.observeDirectory() }.toSafeStateFlow("Directory", emptyList())
    val feedRefreshGeneration = refreshGeneration.asStateFlow()
    private val _refreshing = MutableStateFlow(false)
    val refreshing = _refreshing.asStateFlow()

    fun refreshHome() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            try {
                socialRepo.refreshHome(currentUserId, feedFriendIdsState.value)
                (profileState.value as? UiState.Success)?.data?.let(::ensureDailyBotShayari)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { showToast("Could not refresh: check your connection.") }
            finally {
                refreshGeneration.value += 1
                _refreshing.value = false
            }
        }
    }

    /** Discovery refresh never invokes the bot's daily-post hook. */
    fun refreshDiscovery() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            try {
                socialRepo.refreshDiscovery(currentUserId, feedFriendIdsState.value)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { showToast("Could not refresh discovery: check your connection.") }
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

    val blockedUsersState: StateFlow<List<BlockedUser>> =
        refreshGeneration.flatMapLatest { socialRepo.observeBlockedUsers(currentUserId) }.toSafeStateFlow("BlockedUsers", emptyList())

    val feedFriendIdsState: StateFlow<Set<String>> =
        combine(friendshipsState, friendRequestsState, blockedUsersState) { edges, requests, blocked ->
            com.example.core.FeedAccessPolicy.verifiedFriends(currentUserId,edges,requests,blocked.map{it.blockedUid}.toSet())
        }.distinctUntilChanged().toSafeStateFlow("FeedFriends", emptySet())

    val myPostsState: StateFlow<List<Post>> =
        refreshGeneration.flatMapLatest { socialRepo.observeMyPosts(currentUserId) }.toSafeStateFlow("MyPosts", emptyList())

    val feedPostsState: StateFlow<UiState<List<Post>>> =
        refreshGeneration.flatMapLatest {
            combine(socialRepo.observePublicPosts(), feedFriendIdsState.flatMapLatest { socialRepo.observeFriendsPosts(it) }, myPostsState) { publicPosts, friends, mine ->
                (publicPosts + friends + mine).distinctBy { it.id }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }.map<List<Post>, UiState<List<Post>>> { UiState.Success(it) }
                .catch { emit(UiState.Error(it.localizedMessage ?: "Could not load posts")) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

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

    val profileRepo = com.example.data.repository.ProfileRepository(socialRepo.firestoreDb)
    val followRepo = com.example.data.repository.FollowRepository(socialRepo.firestoreDb)
    val pinnedPostsState: StateFlow<List<String>?> = refreshGeneration.flatMapLatest {
        profileRepo.observePins(currentUserId)
    }.toSafeStateFlow("Profile pins", null)
    val repostIdsState: StateFlow<Set<String>?> = refreshGeneration.flatMapLatest {
        profileRepo.repostIds(currentUserId)
    }.toSafeStateFlow("Reposts", null)
    val followingIdsState: StateFlow<Set<String>?> = refreshGeneration.flatMapLatest {
        followRepo.ids(currentUserId, "following")
    }.toSafeStateFlow("Following", null)
    val followerIdsState:StateFlow<Set<String>?> = refreshGeneration.flatMapLatest {
        followRepo.ids(currentUserId,"followers")
    }.toSafeStateFlow("Followers",null)
    // One shared relationship listener per distinct author, released when not displayed.
    private val followStates = mutableMapOf<String, StateFlow<String?>>()
    fun followRelationshipState(target: String): StateFlow<String?> = followStates.getOrPut(target) {
        refreshGeneration.flatMapLatest { followRepo.relationship(currentUserId, target) }
            .toSafeStateFlow("Follow relationship", null)
    }

    val likedPostIdsState: StateFlow<Set<String>> =
        combine(feedPostsState, feedFriendIdsState) { state, uids ->
            (state as? UiState.Success)?.data.orEmpty().filter {
                it.authorId == currentUserId || it.audience == "public" || (it.audience == "friends" && it.authorId in uids)
            }.map { it.id }.toSet()
        }.distinctUntilChanged().flatMapLatest { ids ->
            socialRepo.observeLikedPostIds(currentUserId, ids)
        }.toSafeStateFlow("LikedPosts", emptySet())

    val hiddenPostIdsState: StateFlow<Set<String>> =
        refreshGeneration.flatMapLatest { socialRepo.observeHiddenPostIds(currentUserId) }.toSafeStateFlow("HiddenPosts", emptySet())

    private val notificationGeneration = MutableStateFlow(0)
    private val _notificationError = MutableStateFlow<String?>(null)
    val notificationError = _notificationError.asStateFlow()
    private val _notificationLoading = MutableStateFlow(true)
    val notificationLoading = _notificationLoading.asStateFlow()
    private val _notificationRefreshing = MutableStateFlow(false)
    val notificationRefreshing = _notificationRefreshing.asStateFlow()

    private val rawNotifications = notificationGeneration.flatMapLatest {
        socialRepo.observeNotifications(currentUserId).map { items ->
            _notificationLoading.value = false
            _notificationError.value = null
            items
        }.catch { e ->
            if (e is CancellationException) throw e
            _notificationLoading.value = false
            _notificationError.value = "Couldn't load activity. Check your connection and retry."
            Log.w("MainVM", "Activity listener", e)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notificationsState: StateFlow<List<AppNotification>> =
        combine(rawNotifications, blockedUsersState) { items, blocked ->
            com.example.core.ActivityPolicy.visible(items, currentUserId, blocked.map { it.blockedUid }.toSet())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val activityReadsInFlight = mutableSetOf<String>()
    fun markActivityRead(id: String) {
        if (!activityReadsInFlight.add(id)) return
        viewModelScope.launch {
            try {
                socialRepo.markNotificationRead(id).onFailure { showToast("Couldn't mark activity read. Please retry.") }
            } finally { activityReadsInFlight.remove(id) }
        }
    }

    fun refreshNotifications() {
        if (_notificationRefreshing.value) return
        _notificationRefreshing.value = true
        viewModelScope.launch {
            try { socialRepo.refreshNotifications(currentUserId) }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { _notificationError.value = "Couldn't refresh activity. Check your connection."; showToast("Couldn't refresh activity.") }
            finally { notificationGeneration.value += 1; _notificationRefreshing.value = false }
        }
    }

    val inboxRepo=com.example.data.repository.InboxRepository(socialRepo.firestoreDb)
    private val inboxGeneration=MutableStateFlow(0)
    val inboxRefreshGeneration=inboxGeneration.asStateFlow()
    private val _inboxRefreshing=MutableStateFlow(false)
    val inboxRefreshing=_inboxRefreshing.asStateFlow()
    private val _inboxChatError=MutableStateFlow<String?>(null)
    private val _inboxPrefError=MutableStateFlow<String?>(null)
    val inboxError:StateFlow<String?> = combine(_inboxChatError,_inboxPrefError){chat,pref->chat?:pref}
        .stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000L),null)
    val chatsState: StateFlow<List<ChatThread>> =
        inboxGeneration.flatMapLatest{
            chatRepo.observeChats(currentUserId).map{_inboxChatError.value=null;it}
                .catch{e->if(e is CancellationException)throw e;Log.w("MainVM","Inbox listener",e);_inboxChatError.value="Could not sync messages. Retry."}
        }.toSafeStateFlow("Chats",emptyList())
    private val inboxConfirmed=inboxGeneration.flatMapLatest{
        inboxRepo.preferences(currentUserId).map{_inboxPrefError.value=null;it}
            .catch{e->if(e is CancellationException)throw e;Log.w("MainVM","Inbox preference listener",e);_inboxPrefError.value="Could not sync inbox settings. Retry."}
    }.toSafeStateFlow("Inbox preferences",emptyMap())
    private val inboxPending=MutableStateFlow<Map<String,com.example.data.model.InboxPreference>>(emptyMap())
    val inboxPendingState=inboxPending.asStateFlow()
    val inboxPreferencesState=combine(inboxConfirmed,inboxPending){confirmed,pending->confirmed+pending}
        .stateIn(viewModelScope,SharingStarted.WhileSubscribed(5000L),emptyMap())

    /** UI and home badge consume the same optimistic state; the write survives screen navigation. */
    fun changeInboxPreference(chatId:String,next:com.example.data.model.InboxPreference,fields:Map<String,Any>,onFailure:(()->Unit)?=null){
        if(chatId in inboxPending.value)return
        inboxPending.value=inboxPending.value+(chatId to next)
        viewModelScope.launch{
            try{inboxRepo.preference(currentUserId,chatId,fields)}
            catch(e:CancellationException){throw e}
            catch(e:Exception){Log.w("MainVM","Inbox preference update",e);showToast("Inbox change failed. Retry.");onFailure?.invoke()}
            finally{inboxPending.value=inboxPending.value-chatId}
        }
    }
    fun clearManualUnread(chatId:String){
        val pref=inboxPreferencesState.value[chatId]?:return
        if(pref.markedUnread)changeInboxPreference(chatId,pref.copy(markedUnread=false),mapOf("markedUnread" to false))
    }
    fun refreshInbox(){
        if(_inboxRefreshing.value)return
        _inboxRefreshing.value=true
        viewModelScope.launch{
            try{chatRepo.refreshInbox(currentUserId);inboxRepo.refresh(currentUserId)}
            catch(e:CancellationException){throw e}
            catch(e:Exception){showToast("Could not refresh inbox. Check your connection.")}
            finally{inboxGeneration.value+=1;_inboxRefreshing.value=false}
        }
    }

    val incomingCallsState: StateFlow<List<CallSession>> =
        callRepo.observeIncomingCalls(currentUserId).toSafeStateFlow("IncomingCalls", emptyList())

    val favoriteMemesState: StateFlow<List<FavoriteMeme>> =
        socialRepo.observeFavoriteMemes(currentUserId).toSafeStateFlow("FavoriteMemes", emptyList())

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun setOnline(online: Boolean) {
        viewModelScope.launch { socialRepo.setOnlinePresence(online) }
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

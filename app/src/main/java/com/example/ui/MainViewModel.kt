package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.VoiceGreetingManager
import com.example.core.FollowRead
import com.example.core.FollowAction
import com.example.core.FollowPhase
import com.example.core.FollowControlPolicy
import com.example.core.PostLikeRead
import com.example.core.PostLikeAction
import com.example.core.PostLikePhase
import com.example.core.PostLikePolicy
import com.example.core.SavedPostRead
import com.example.core.SavedPostAction
import com.example.core.SavedPostPhase
import com.example.core.SavedPostPolicy
import com.example.core.RepostRead
import com.example.core.RepostAction
import com.example.core.RepostPhase
import com.example.core.RepostPolicy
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
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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
    val storyInteractions=StoryInteractionController(currentUserId,storyV2Repo,viewModelScope,::showToast)
    val storyDelivery=StoryDeliveryController(currentUserId,chatRepo,storyV2Repo,viewModelScope)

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

    private val profileGeneration = MutableStateFlow(0)
    val profileState: StateFlow<UiState<UserProfile?>> =
        profileGeneration.flatMapLatest {
            socialRepo.observeProfile(currentUserId)
                .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
                .catch { e -> if(e is CancellationException)throw e;emit(UiState.Error("Could not load your profile.")) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    // A failed profile listener must be restarted inside flatMapLatest, not force sign-out.
    fun retryProfile() { profileGeneration.value += 1 }

    private val refreshGeneration = MutableStateFlow(0)
    val directoryState: StateFlow<List<DirectoryEntry>> =
        refreshGeneration.flatMapLatest { socialRepo.observeDirectory() }.toSafeStateFlow("Directory", emptyList())
    val feedRefreshGeneration = refreshGeneration.asStateFlow()
    /** Restart social listeners without invoking the hourly/daily bot or restarting Auth. */
    fun retrySocial() { refreshGeneration.value += 1 }
    val followRequestIdsState:StateFlow<Set<String>?> = refreshGeneration.flatMapLatest {
        com.example.data.repository.FollowRepository(socialRepo.firestoreDb).ids(currentUserId,"followRequests")
    }.toSafeStateFlow("Follow requests",null)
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

    // One private bookmark listener for Feed, Clips, post detail, Shayari and Settings.
    private val savedRetryGeneration=MutableStateFlow(0)
    private fun savedGeneration():Long=refreshGeneration.value.toLong()+savedRetryGeneration.value.toLong()
    private val _savedPostActions=MutableStateFlow<Map<String,SavedPostAction>>(emptyMap())
    val savedPostActions=_savedPostActions.asStateFlow()
    private val _savedRetrying=MutableStateFlow(false)
    val savedRetrying=_savedRetrying.asStateFlow()
    private fun setSavedAction(id:String,action:SavedPostAction?){
        _savedPostActions.value=if(action==null)_savedPostActions.value-id else _savedPostActions.value+(id to action)
    }
    val savedPostReadState:StateFlow<SavedPostRead> =
        combine(refreshGeneration,savedRetryGeneration){home,retry->home.toLong()+retry.toLong()}
            .distinctUntilChanged().flatMapLatest{generation->
                socialRepo.observeConfirmedSavedPostIds(currentUserId).map{SavedPostRead(it,generation)}
                    .onStart{emit(SavedPostRead(null,generation))}
            }.onEach{read->
                if(read.ids!=null&&read.generation==savedGeneration()){
                    _savedPostActions.value=_savedPostActions.value.filterNot{(id,action)->
                        action.phase==SavedPostPhase.RETRY&&SavedPostPolicy.acknowledged(read,id,action)
                    }
                }
            }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5_000L,replayExpirationMillis=0L),SavedPostRead(null,0L))
    // Compatibility projection; actual controls must use the nullable confirmed read.
    val savedPostIdsState:StateFlow<Set<String>> =
        combine(savedPostReadState,savedPostActions){read,actions->SavedPostPolicy.displayIds(read,actions).orEmpty()}
            .stateIn(viewModelScope,SharingStarted.WhileSubscribed(5_000L,replayExpirationMillis=0L),emptySet())

    fun retrySavedPosts(){
        if(_savedRetrying.value)return
        _savedRetrying.value=true
        val generation=savedGeneration()+1L
        // Retry reads only. Never repeat a write with an unknown outcome.
        _savedPostActions.value=_savedPostActions.value.mapValues{(_,action)->
            if(action.phase==SavedPostPhase.RETRY)SavedPostAction(null,generation,SavedPostPhase.RETRY)else action
        }
        savedRetryGeneration.value+=1
        viewModelScope.launch{
            try{
                val confirmed=withTimeoutOrNull(SavedPostPolicy.READ_TIMEOUT_MS){
                    savedPostReadState.filter{it.ids!=null&&it.generation>=generation}.first()
                }
                if(confirmed==null)showToast("Could not sync saved posts. Retry when connected.")
            }finally{_savedRetrying.value=false}
        }
    }

    fun toggleSavedPost(postId:String,viewerId:String){
        if(viewerId!=currentUserId||_savedRetrying.value)return
        val action=_savedPostActions.value[postId]
        if(action!=null){if(action.phase==SavedPostPhase.RETRY)retrySavedPosts();return}
        val read=savedPostReadState.value
        if(read.generation!=savedGeneration()||read.ids==null){retrySavedPosts();return}
        val desired=SavedPostPolicy.desired(read,postId)?:return
        val writing=SavedPostAction(desired,read.generation,SavedPostPhase.WRITING)
        setSavedAction(postId,writing)
        viewModelScope.launch{
            val result=withTimeoutOrNull(SavedPostPolicy.WRITE_TIMEOUT_MS){
                socialRepo.setSavedPost(currentUserId,postId,desired)
            }
            if(result?.isSuccess!=true){
                setSavedAction(postId,SavedPostAction(null,savedGeneration()+1L,SavedPostPhase.RETRY))
                showToast("Could not confirm bookmark. Tap Retry to sync.")
                return@launch
            }
            val confirming=writing.copy(phase=SavedPostPhase.CONFIRMING)
            setSavedAction(postId,confirming)
            val acknowledged=withTimeoutOrNull(SavedPostPolicy.READ_TIMEOUT_MS){
                savedPostReadState.filter{SavedPostPolicy.acknowledged(it,postId,confirming)}.first()
            }
            if(acknowledged!=null){
                setSavedAction(postId,null)
                showToast(if(desired)"Saved!" else "Removed from saved")
            }else{
                setSavedAction(postId,confirming.copy(phase=SavedPostPhase.RETRY))
                showToast("Bookmark update sent. Tap Retry to sync.")
            }
        }
    }

    val profileRepo = com.example.data.repository.ProfileRepository(socialRepo.firestoreDb)
    val followRepo = com.example.data.repository.FollowRepository(socialRepo.firestoreDb)
    val pinnedPostsState: StateFlow<List<String>?> = refreshGeneration.flatMapLatest {
        profileRepo.observePins(currentUserId)
    }.toSafeStateFlow("Profile pins", null)
    // Account-scoped repost markers, shared across Feed, Clips, Share and own Profile.
    private val repostRetryGeneration=MutableStateFlow(0)
    private fun repostGeneration():Long=refreshGeneration.value.toLong()+repostRetryGeneration.value.toLong()
    private val _repostActions=MutableStateFlow<Map<String,RepostAction>>(emptyMap())
    val repostActions=_repostActions.asStateFlow()
    private val _repostRetrying=MutableStateFlow(false)
    val repostRetrying=_repostRetrying.asStateFlow()
    private fun setRepostAction(id:String,action:RepostAction?){
        _repostActions.value=if(action==null)_repostActions.value-id else _repostActions.value+(id to action)
    }
    val repostReadState:StateFlow<RepostRead> =
        combine(refreshGeneration,repostRetryGeneration){home,retry->home.toLong()+retry.toLong()}
            .distinctUntilChanged().flatMapLatest{generation->
                profileRepo.observeConfirmedRepostMarkers(currentUserId).map{RepostRead(it,generation)}
                    .onStart{emit(RepostRead(null,generation))}
            }.onEach{read->
                if(read.markers!=null&&read.generation==repostGeneration()){
                    _repostActions.value=_repostActions.value.filterNot{(id,action)->
                        action.phase==RepostPhase.RETRY&&RepostPolicy.acknowledged(read,id,action)
                    }
                }
            }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5_000L,replayExpirationMillis=0L),RepostRead(null,0L))
    val repostIdsState:StateFlow<Set<String>?> =
        combine(repostReadState,repostActions){read,actions->RepostPolicy.displayIds(read,actions)}
            .stateIn(viewModelScope,SharingStarted.WhileSubscribed(5_000L,replayExpirationMillis=0L),null)

    fun retryReposts(){
        if(_repostRetrying.value)return
        _repostRetrying.value=true
        val generation=repostGeneration()+1L
        // No repeated mutation on an uncertain transaction; only restart the marker listener.
        _repostActions.value=_repostActions.value.mapValues{(_,action)->
            if(action.phase==RepostPhase.RETRY)RepostAction(null,null,generation,RepostPhase.RETRY)else action
        }
        repostRetryGeneration.value+=1
        viewModelScope.launch{
            try{
                val confirmed=withTimeoutOrNull(RepostPolicy.READ_TIMEOUT_MS){
                    repostReadState.filter{it.markers!=null&&it.generation>=generation}.first()
                }
                if(confirmed==null)showToast("Could not sync reposts. Retry when connected.")
            }finally{_repostRetrying.value=false}
        }
    }

    fun togglePostRepost(post:Post,viewerId:String){
        if(viewerId!=currentUserId||post.audience!="public"||_repostRetrying.value)return
        val id=post.id
        val action=_repostActions.value[id]
        if(action!=null){if(action.phase==RepostPhase.RETRY)retryReposts();return}
        val read=repostReadState.value
        if(read.generation!=repostGeneration()||read.markers==null){retryReposts();return}
        val desired=RepostPolicy.desired(read,id)?:return
        val writing=RepostAction(desired,RepostPolicy.optimisticCount(read,id,post.repostCount,desired),read.generation,RepostPhase.WRITING)
        setRepostAction(id,writing)
        viewModelScope.launch{
            val result=withTimeoutOrNull(RepostPolicy.WRITE_TIMEOUT_MS){profileRepo.setRepost(currentUserId,post,desired)}
            if(result?.isSuccess!=true){
                setRepostAction(id,RepostAction(null,null,repostGeneration()+1L,RepostPhase.RETRY))
                showToast("Could not confirm repost. Tap Retry to sync.")
                return@launch
            }
            val confirming=writing.copy(phase=RepostPhase.CONFIRMING)
            setRepostAction(id,confirming)
            val acknowledged=withTimeoutOrNull(RepostPolicy.READ_TIMEOUT_MS){
                repostReadState.filter{RepostPolicy.acknowledged(it,id,confirming)}.first()
            }
            if(acknowledged!=null){
                setRepostAction(id,null)
                showToast(if(desired)"Reposted to profile" else "Repost removed")
            }else{
                setRepostAction(id,confirming.copy(phase=RepostPhase.RETRY))
                showToast("Repost update sent. Tap Retry to sync.")
            }
        }
    }
    private val _followingActivityError = MutableStateFlow<String?>(null)
    private val followingEdgesState: StateFlow<Map<String, com.google.firebase.Timestamp?>?> =
        refreshGeneration.flatMapLatest {
            followRepo.followingEdges(currentUserId).map<Map<String, com.google.firebase.Timestamp?>, Map<String, com.google.firebase.Timestamp?>?> {
                _followingActivityError.value = null
                it
            }.catch { error ->
                if (error is CancellationException) throw error
                _followingActivityError.value = "Couldn't sync following. Retry activity."
                Log.w("MainVM", "Following activity", error)
                emit(null)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)
    val followingIdsState: StateFlow<Set<String>?> = followingEdgesState.map { it?.keys }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)
    private val storyTrayGeneration = MutableStateFlow(0)
    // Reuse one account-scoped story-tray source across Home, Clips, Post Detail and Inbox.
    private val storyTrayAuthors = combine(feedFriendIdsState, followingIdsState, blockedUsersState) { friends, following, blocked ->
        val excluded = blocked.map { it.blockedUid }.toSet()
        (friends - excluded) to (following.orEmpty() - excluded)
    }.distinctUntilChanged()
    val storyTrayV2State: StateFlow<List<com.example.data.model.StoryV2>> =
        combine(storyTrayAuthors, refreshGeneration, storyTrayGeneration) { authors, _, _ -> authors }
            .flatMapLatest { (friends, following) ->
                storyV2Repo.observeTray(currentUserId, friends, following)
                    .catch { e -> if(e is CancellationException)throw e;Log.w("MainVM","Story tray",e);emit(emptyList()) }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val seenStoryCache = mutableMapOf<String, Boolean>()
    private var seenStoryGeneration = (-1 to -1)
    private var seenStoryLastAttempt:String?=null
    private val trayServerSeen = combine(storyTrayV2State.map { stories -> stories.map { it.id }.toSet() }.distinctUntilChanged(),
        refreshGeneration, storyTrayGeneration) { ids, generation, trayGeneration -> ids to (generation to trayGeneration) }.flatMapLatest { (ids, generation) ->
        kotlinx.coroutines.flow.flow {
            if(seenStoryGeneration!=generation){
                // Confirmed existing markers cannot be deleted by clients; refresh unknown/unseen only.
                seenStoryCache.entries.removeAll{!it.value};seenStoryGeneration=generation
            }
            seenStoryCache.keys.retainAll(ids)
            emit(seenStoryCache.filterValues{it}.keys.toSet())
            val deadline=android.os.SystemClock.elapsedRealtime()+7_000L
            val ordered=ids.toList()
            val start=seenStoryLastAttempt?.let{ordered.indexOf(it)+1}?:0
            for(id in ordered.drop(start)+ordered.take(start))if(id !in seenStoryCache&&id !in storyV2Repo.recordedSeenIds.value){
                val remaining=deadline-android.os.SystemClock.elapsedRealtime()
                if(remaining<=0L)break
                seenStoryLastAttempt=id
                val seen=withTimeoutOrNull(remaining.coerceAtMost(2_000L)){storyV2Repo.confirmedSeen(id,currentUserId)}
                if(seen!=null){
                    seenStoryCache[id]=seen
                    if(seen)emit(seenStoryCache.filterValues{it}.keys.toSet())
                }
            }
        }
    }
    val storyTraySeenIdsState = combine(trayServerSeen, storyV2Repo.recordedSeenIds) { server, local -> server + local }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptySet())

    val followerIdsState:StateFlow<Set<String>?> = refreshGeneration.flatMapLatest {
        followRepo.ids(currentUserId,"followers")
    }.toSafeStateFlow("Followers",null)
    // A generation tags server reads so a refresh never acknowledges with a stale cached state.
    private val followReads=mutableMapOf<String,StateFlow<FollowRead>>()
    fun followReadState(target:String):StateFlow<FollowRead> = followReads.getOrPut(target){
        refreshGeneration.flatMapLatest{generation->
            followRepo.relationship(currentUserId,target).map{FollowRead(it,generation)}
                .onStart{emit(FollowRead(null,generation))}
        }.toSafeStateFlow("Follow relationship",FollowRead(null,refreshGeneration.value))
    }
    // Legacy consumers observe the same shared read, not a second Firestore listener.
    private val followStates=mutableMapOf<String,StateFlow<String?>>()
    fun followRelationshipState(target:String):StateFlow<String?> = followStates.getOrPut(target){
        followReadState(target).map{it.relationship}.toSafeStateFlow("Follow relationship projection",null)
    }
    private val _followActions=MutableStateFlow<Map<String,FollowAction>>(emptyMap())
    val followActionsState=_followActions.asStateFlow()
    private fun setFollowAction(target:String,action:FollowAction?){
        _followActions.value=if(action==null)_followActions.value-target else _followActions.value+(target to action)
    }
    fun reconcileFollow(target:String,read:FollowRead){
        val pending=_followActions.value[target]?:return
        if(FollowControlPolicy.canAutoReconcile(read,pending))setFollowAction(target,null)
    }
    fun retryFollow(target:String){
        if(target==currentUserId)return
        if(_followActions.value[target]?.phase in setOf(FollowPhase.WRITING,FollowPhase.CONFIRMING,FollowPhase.REFRESHING))return
        val read=followReadState(target)
        val generation=refreshGeneration.value+1
        val refreshing=FollowAction(null,FollowPhase.REFRESHING,generation)
        setFollowAction(target,refreshing)
        refreshGeneration.value=generation
        viewModelScope.launch{
            val result=withTimeoutOrNull(FollowControlPolicy.READ_TIMEOUT_MS){
                read.filter{FollowControlPolicy.acknowledged(it,refreshing)}.first()
            }
            setFollowAction(target,if(result==null)refreshing.copy(phase=FollowPhase.RETRY)else null)
        }
    }
    fun toggleFollow(target:String,privateHint:Boolean){
        if(target==currentUserId)return
        val pending=_followActions.value[target]
        if(pending!=null){if(pending.phase==FollowPhase.RETRY)retryFollow(target);return}
        val read=followReadState(target)
        val current=read.value
        if(current.generation!=refreshGeneration.value||!FollowControlPolicy.known(current.relationship)){
            retryFollow(target);return
        }
        val predicted=FollowControlPolicy.next(current.relationship,privateHint)?:return
        val writing=FollowAction(predicted,FollowPhase.WRITING,current.generation)
        setFollowAction(target,writing)
        viewModelScope.launch{
            val result=withTimeoutOrNull(FollowControlPolicy.WRITE_TIMEOUT_MS){
                if(predicted=="none")followRepo.remove(currentUserId,target).map{"none"}
                else followRepo.requestFollow(currentUserId,target)
            }
            if(result==null){
                // The transaction may have committed despite a local timeout; never guess the outcome.
                setFollowAction(target,FollowAction(null,FollowPhase.RETRY,refreshGeneration.value+1))
                showToast("Could not confirm follow update. Tap Retry to sync.")
                return@launch
            }
            val committed=result.getOrNull()
            if(committed==null){
                setFollowAction(target,null)
                showToast("Could not update follow. Check your connection or try again.")
                return@launch
            }
            val confirming=FollowAction(committed,FollowPhase.CONFIRMING,current.generation)
            setFollowAction(target,confirming)
            val acknowledged=withTimeoutOrNull(FollowControlPolicy.READ_TIMEOUT_MS){
                read.filter{FollowControlPolicy.acknowledged(it,confirming)}.first()
            }
            if(acknowledged!=null)setFollowAction(target,null)
            else{
                setFollowAction(target,confirming.copy(phase=FollowPhase.RETRY))
                showToast("Follow saved. Tap Retry if the status has not synced.")
            }
        }
    }

    // Feed, clips and deep-linked post detail share one confirmed read and action per post.
    private val feedLikeReads=mutableMapOf<String,StateFlow<PostLikeRead>>()
    fun feedLikeRead(postId:String):StateFlow<PostLikeRead> = feedLikeReads.getOrPut(postId){
        refreshGeneration.flatMapLatest{generation->
            socialRepo.observeConfirmedPostLikes(postId).map{PostLikeRead(it,generation)}
                .onStart{emit(PostLikeRead(null,generation))}
        }.stateIn(viewModelScope,SharingStarted.WhileSubscribed(5_000L,replayExpirationMillis=0L),PostLikeRead(null,refreshGeneration.value))
    }
    private val _feedLikeActions=MutableStateFlow<Map<String,PostLikeAction>>(emptyMap())
    val feedLikeActions=_feedLikeActions.asStateFlow()
    private fun setLikeAction(id:String,action:PostLikeAction?){
        _feedLikeActions.value=if(action==null)_feedLikeActions.value-id else _feedLikeActions.value+(id to action)
    }
    fun reconcilePostLike(id:String,read:PostLikeRead){
        val action=_feedLikeActions.value[id]?:return
        if(action.phase==PostLikePhase.RETRY&&PostLikePolicy.acknowledged(read,action,currentUserId))setLikeAction(id,null)
    }
    fun retryPostLikes(id:String){
        val phase=_feedLikeActions.value[id]?.phase
        if(phase==PostLikePhase.WRITING||phase==PostLikePhase.CONFIRMING||phase==PostLikePhase.REFRESHING)return
        val read=feedLikeRead(id)
        val generation=refreshGeneration.value+1
        val refreshing=PostLikeAction(null,null,generation,PostLikePhase.REFRESHING)
        setLikeAction(id,refreshing);refreshGeneration.value=generation
        viewModelScope.launch{
            val result=withTimeoutOrNull(PostLikePolicy.READ_TIMEOUT_MS){read.filter{PostLikePolicy.acknowledged(it,refreshing,currentUserId)}.first()}
            setLikeAction(id,if(result==null)refreshing.copy(phase=PostLikePhase.RETRY)else null)
        }
    }
    fun togglePostLike(post:Post,me:UserProfile,onlyLike:Boolean=false){
        if(me.userId!=currentUserId)return
        val id=post.id
        val pending=_feedLikeActions.value[id]
        if(pending!=null){if(pending.phase==PostLikePhase.RETRY&&!onlyLike)retryPostLikes(id);return}
        val read=feedLikeRead(id)
        val current=read.value
        if(current.generation!=refreshGeneration.value||current.ids==null){
            if(!onlyLike)retryPostLikes(id)
            return
        }
        val desired=PostLikePolicy.desired(current,currentUserId,onlyLike)?:return
        val writing=PostLikeAction(desired,PostLikePolicy.optimisticCount(post.likesCount,desired),current.generation,PostLikePhase.WRITING)
        setLikeAction(id,writing)
        viewModelScope.launch{
            val result=withTimeoutOrNull(PostLikePolicy.WRITE_TIMEOUT_MS){socialRepo.toggleLike(post,me,!desired)}
            if(result==null){
                setLikeAction(id,PostLikeAction(null,null,refreshGeneration.value+1,PostLikePhase.RETRY))
                showToast("Could not confirm like. Tap Retry likes to sync.")
                return@launch
            }
            val committed=result.getOrNull()
            if(committed==null){
                setLikeAction(id,null);showToast("Could not update like. Try again.")
                return@launch
            }
            val confirming=writing.copy(desired=committed,phase=PostLikePhase.CONFIRMING)
            setLikeAction(id,confirming)
            val acknowledged=withTimeoutOrNull(PostLikePolicy.READ_TIMEOUT_MS){read.filter{PostLikePolicy.acknowledged(it,confirming,currentUserId)}.first()}
            if(acknowledged!=null)setLikeAction(id,null)
            else{
                setLikeAction(id,confirming.copy(phase=PostLikePhase.RETRY))
                showToast("Like saved. Tap Retry likes if the count has not synced.")
            }
        }
    }

    val likedPostIdsState: StateFlow<Set<String>> =
        combine(feedPostsState, feedFriendIdsState, blockedUsersState) { state, uids, blocked ->
            val blockedIds = blocked.map { it.blockedUid }.toSet()
            (state as? UiState.Success)?.data.orEmpty().filter {
                com.example.core.PostAccessPolicy.accessible(it,currentUserId,uids,blockedIds)
            }.map { it.id }.toSet()
        }.distinctUntilChanged().flatMapLatest { ids ->
            socialRepo.observeLikedPostIds(currentUserId, ids)
        }.toSafeStateFlow("LikedPosts", emptySet())

    val hiddenPostIdsState: StateFlow<Set<String>> =
        refreshGeneration.flatMapLatest { socialRepo.observeHiddenPostIds(currentUserId) }.toSafeStateFlow("HiddenPosts", emptySet())

    private val notificationGeneration = MutableStateFlow(0)
    private val _notificationError = MutableStateFlow<String?>(null)
    private val _notificationLoading = MutableStateFlow(true)
    private val _notificationRefreshing = MutableStateFlow(false)
    val notificationRefreshing = _notificationRefreshing.asStateFlow()

    private val followedActivityRepo = com.example.data.repository.FollowedPostActivityRepository(socialRepo.firestoreDb)
    private val _markerError = MutableStateFlow<String?>(null)
    private val _markerLoading = MutableStateFlow(true)
    private val followedActivityEnabled = profileState.map { (it as? UiState.Success)?.data?.newPostActivityEnabled == true }
        .distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    private val activityMarkers: StateFlow<Map<String,String>?> = combine(notificationGeneration, followedActivityEnabled) { gen, enabled -> gen to enabled }
        .flatMapLatest { (_, enabled) ->
            if (!enabled) {
                _markerLoading.value = false
                _markerError.value = null
                flowOf<Map<String,String>?>(null)
            } else followedActivityRepo.observe(currentUserId).map<Map<String,String>,Map<String,String>?> {
                _markerError.value = null
                _markerLoading.value = false
                it
            }.catch { e ->
                if (e is CancellationException) throw e
                Log.w("MainVM", "Followed post activity read state", e)
                _markerError.value = "Couldn't sync new-post activity. Retry."
                _markerLoading.value = false
                emit(null)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    // Successful writes remain locally acknowledged until this account's ViewModel is disposed;
    // a confirmed dismissal always outranks a pending or acknowledged read.
    private val acknowledgedMarkers = MutableStateFlow<Map<String,String>>(emptyMap())
    private val pendingMarkerActions = MutableStateFlow<Map<Long,Map<String,String>>>(emptyMap())
    private var nextMarkerAction = 0L
    private fun strongestMarkers(vararg sources: Map<String,String>): Map<String,String> {
        val result = mutableMapOf<String,String>()
        sources.forEach { source -> source.forEach { (id, value) ->
            if (result[id] != com.example.core.FollowedPostActivity.DISMISSED) result[id] = value
        } }
        return result
    }
    private val effectiveMarkers = combine(activityMarkers, acknowledgedMarkers, pendingMarkerActions) { confirmed, acknowledged, pending ->
        confirmed?.let { strongestMarkers(it, acknowledged, *pending.values.toTypedArray()) }
    }
    private data class FollowedActivityContext(
        val following: Map<String,com.google.firebase.Timestamp?>?,
        val friends: Set<String>, val blocked: Set<String>, val hidden: Set<String>, val enabled: Boolean
    )
    private val activityContext = combine(followingEdgesState, feedFriendIdsState, blockedUsersState,
        hiddenPostIdsState, followedActivityEnabled) { following, friends, blocked, hidden, enabled ->
        FollowedActivityContext(following, friends, blocked.map { it.blockedUid }.toSet(), hidden, enabled)
    }
    private val activityClock = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000L)
        }
    }
    private val projectedActivity = combine(feedPostsState, activityContext, effectiveMarkers, activityClock) { feed, ctx, markers, now ->
        val posts = (feed as? UiState.Success)?.data
        if (!ctx.enabled || ctx.following == null || markers == null || posts == null) emptyList()
        else com.example.core.FollowedPostActivity.build(currentUserId, posts, ctx.following,
            ctx.friends, ctx.blocked, ctx.hidden, markers, now)
    }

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

    val notificationError: StateFlow<String?> = combine(_notificationError, _markerError, _followingActivityError,
        feedPostsState, followedActivityEnabled) { raw, marker, following, feed, enabled ->
        raw ?: if (enabled) marker ?: following ?: if (feed is UiState.Error) "Couldn't sync new posts. Retry." else null else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)
    val notificationLoading = combine(_notificationLoading, _markerLoading, followedActivityEnabled) { raw, marker, enabled ->
        raw || (marker && enabled)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val notificationsState: StateFlow<List<AppNotification>> =
        combine(rawNotifications, blockedUsersState, projectedActivity) { items, blocked, projected ->
            val visible = com.example.core.ActivityPolicy.visible(items, currentUserId, blocked.map { it.blockedUid }.toSet())
            com.example.core.FollowedPostActivity.merge(visible, projected)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val activityReadsInFlight = mutableSetOf<String>()
    private val _activityBulkBusy = MutableStateFlow(false)
    val activityBulkBusy = _activityBulkBusy.asStateFlow()

    private suspend fun saveFollowedActivity(items: List<AppNotification>, dismiss: Boolean) {
        if (items.isEmpty()) return
        val state = if (dismiss) com.example.core.FollowedPostActivity.DISMISSED else com.example.core.FollowedPostActivity.READ
        val changes = items.associate { it.targetId to state }
        val token = ++nextMarkerAction
        pendingMarkerActions.value = pendingMarkerActions.value + (token to changes)
        try {
            followedActivityRepo.mark(currentUserId, items, dismiss)
            acknowledgedMarkers.value = strongestMarkers(acknowledgedMarkers.value, changes)
        } finally { pendingMarkerActions.value = pendingMarkerActions.value - token }
    }

    fun markActivityRead(item: AppNotification) {
        if (item.read || item.recipientId != currentUserId || !activityReadsInFlight.add(item.id)) return
        viewModelScope.launch {
            try {
                if (com.example.core.FollowedPostActivity.isDerived(item,currentUserId)) saveFollowedActivity(listOf(item), false)
                else socialRepo.markNotificationRead(item.id).getOrThrow()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { Log.w("MainVM","Activity read",e); showToast("Couldn't mark activity read. Please retry.") }
            finally { activityReadsInFlight.remove(item.id) }
        }
    }
    fun updateAllActivity(clear: Boolean) {
        if (_activityBulkBusy.value) return
        val selected = notificationsState.value.filter { clear || !it.read }
        if (selected.isEmpty()) return
        val (projected, persisted) = selected.partition { com.example.core.FollowedPostActivity.isDerived(it, currentUserId) }
        _activityBulkBusy.value = true
        viewModelScope.launch {
            var failed = false
            try {
                try { saveFollowedActivity(projected, clear) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { failed = true; Log.w("MainVM","New post activity bulk update",e) }
                if (persisted.isNotEmpty()) {
                    val result = if (clear) socialRepo.clearAllNotifications(persisted) else socialRepo.markAllNotificationsRead(persisted)
                    if (result.isFailure) failed = true
                }
                if (failed) showToast("Some activity couldn't be updated. Please retry.")
            } finally { _activityBulkBusy.value = false }
        }
    }

    fun refreshNotifications() {
        if (_notificationRefreshing.value) return
        _notificationRefreshing.value = true
        viewModelScope.launch {
            try {
                socialRepo.refreshNotifications(currentUserId)
                if (followedActivityEnabled.value) {
                    followedActivityRepo.refresh(currentUserId)
                    socialRepo.refreshFollowedActivity(currentUserId, feedFriendIdsState.value)
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { _notificationError.value = "Couldn't refresh activity. Check your connection."; showToast("Couldn't refresh activity.") }
            finally {
                notificationGeneration.value += 1
                if (followedActivityEnabled.value) refreshGeneration.value += 1
                _notificationRefreshing.value = false
            }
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
            try{chatRepo.refreshInbox(currentUserId)
                try{inboxRepo.refresh(currentUserId)}catch(e:CancellationException){throw e}catch(e:Exception){Log.w("MainVM","Inbox preferences refresh unavailable",e)}
            }
            catch(e:CancellationException){throw e}
            catch(e:Exception){showToast("Could not refresh inbox. Check your connection.")}
            finally{inboxGeneration.value+=1;storyTrayGeneration.value+=1;_inboxRefreshing.value=false}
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

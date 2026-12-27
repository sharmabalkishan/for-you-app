package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.core.ChatSyncPolicy
import com.example.data.repository.InboxRepository
import com.example.ui.MainViewModel
import com.example.ui.components.UserAvatar
import com.example.ui.screens.inbox.*
import com.example.ui.theme.InboxTheme as T
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatInboxScreen(
    viewModel:MainViewModel, me:UserProfile, onBack:()->Unit,
    onOpenAiChat:(String)->Unit,onOpenDirectChat:(String,String)->Unit,onOpenSettings:()->Unit,
    onOpenStory:(List<StoryV2>,Int)->Unit={_,_->},onOpenLegacyStory:(List<Story>,Int)->Unit={_,_->},
    onOpenProfile:(String)->Unit={},onNavigate:(String)->Unit={}
){
    BackHandler{onBack()}
    val scope=rememberCoroutineScope()
    val repo=viewModel.inboxRepo
    val chats by viewModel.chatsState.collectAsStateWithLifecycle()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val friends by viewModel.feedFriendIdsState.collectAsStateWithLifecycle()
    val legacyStories by viewModel.storiesState.collectAsStateWithLifecycle()
    val following by viewModel.followingIdsState.collectAsStateWithLifecycle()
    val followers by viewModel.followerIdsState.collectAsStateWithLifecycle()
    val mutual=following.orEmpty().intersect(followers.orEmpty())
    val blockedIds=remember(blocked){blocked.map{it.blockedUid}.toSet()}
    val peers=remember(directory){directory.associateBy{it.userId}}
    val preferences by viewModel.inboxPreferencesState.collectAsStateWithLifecycle()
    val pendingPrefs by viewModel.inboxPendingState.collectAsStateWithLifecycle()
    val inboxError by viewModel.inboxError.collectAsStateWithLifecycle()
    val refreshing by viewModel.inboxRefreshing.collectAsStateWithLifecycle()
    val generation by viewModel.inboxRefreshGeneration.collectAsStateWithLifecycle()
    val eligibleNotePeers=(friends+mutual)-blockedIds
    val notePeers=remember(eligibleNotePeers,chats,me.userId){
        val recent=chats.mapNotNull{InboxPolicy.other(it,me.userId)}.filter{it in eligibleNotePeers}
        (recent+eligibleNotePeers.sorted()).distinct().take(24).toSet()
    }
    val noteFlow=remember(repo,me.userId,notePeers,generation){repo.notes(me.userId,notePeers)}
    val peerNotes by noteFlow.collectAsStateWithLifecycle(initialValue=emptyList())
    var noteRetry by remember(me.userId) { mutableIntStateOf(0) }
    val ownNoteFlow = remember(repo, me.userId, generation, noteRetry) { repo.ownNote(me.userId) }
    val ownNoteState by ownNoteFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)
    val ownNote = (ownNoteState as? UiState.Success)?.data
    val notes = listOfNotNull(ownNote) + peerNotes
    val stories by viewModel.storyTrayV2State.collectAsStateWithLifecycle()
    val closeFlow=remember(viewModel,me.userId){viewModel.storyV2Repo.closeFriends(me.userId).catch{e->if(e is CancellationException)throw e;emit(emptySet())}}
    val closeFriends by closeFlow.collectAsStateWithLifecycle(initialValue=emptySet())
    var clock by remember{mutableLongStateOf(System.currentTimeMillis())}
    LaunchedEffect(Unit){while(true){delay(15_000);clock=System.currentTimeMillis()}}
    var seen by rememberSaveable(me.userId){mutableStateOf(arrayListOf<String>())}
    val liveStories=stories.filter{it.isActive(clock)&&it.authorId !in blockedIds}.distinctBy{it.id}.sortedBy{it.createdAt?.toDate()?.time?:0}.groupBy{it.authorId}.values.flatten()
    val oldStories=legacyStories.filter{it.expiresAtMillis>clock&&it.authorId !in blockedIds&&(it.authorId==me.userId||it.audience=="public"||(it.audience=="friends"&&it.authorId in friends))}.sortedBy{it.createdAt?.toDate()?.time?:0}.groupBy{it.authorId}.values.flatten()
    val activeAuthors=(liveStories.map{it.authorId}+oldStories.map{it.authorId}).toSet()
    val serverSeen by viewModel.storyTraySeenIdsState.collectAsStateWithLifecycle()
    val allSeen=seen.toSet()+serverSeen
    val seenAuthors=activeAuthors.filter{author-> (liveStories.filter{it.authorId==author}.map{it.id}+oldStories.filter{it.authorId==author}.map{it.id}).all{it in allSeen}}.toSet()
    var folder by rememberSaveable{mutableStateOf("Primary")}
    var filter by rememberSaveable{mutableStateOf("All")}
    var query by rememberSaveable{mutableStateOf("")}
    var noteEdit by remember{mutableStateOf(false)}
    var replyNote by remember{mutableStateOf<InboxNote?>(null)}
    var map by remember{mutableStateOf(false)}
    var compose by rememberSaveable{mutableStateOf(false)}
    var composeQuery by rememberSaveable{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    var replyClientId by remember{mutableStateOf("")}
    var pendingRemove by remember{mutableStateOf<ChatThread?>(null)}
    var requestPreviewId by rememberSaveable{mutableStateOf<String?>(null)}
    var showDeclined by rememberSaveable{mutableStateOf(false)}
    val busy=remember{mutableStateMapOf<String,Boolean>()}
    var noteBusy by remember{mutableStateOf(false)}
    var connecting by remember{mutableStateOf(false)}
    fun pref(chat:ChatThread)=preferences[chat.id]?:InboxPreference(id=chat.id)
    fun isBusy(chat:ChatThread)=busy[chat.id]==true||chat.id in pendingPrefs
    fun update(chat:ChatThread,next:InboxPreference,field:Map<String,Any>){
        if(isBusy(chat))return
        viewModel.changeInboxPreference(chat.id,next,field)
    }
    fun other(chat:ChatThread)=InboxPolicy.other(chat,me.userId).orEmpty()
    fun open(chat:ChatThread){
        if(InboxPolicy.incoming(chat,me.userId)){requestPreviewId=chat.id;return}
        onOpenDirectChat(chat.id,other(chat))
    }
    fun accept(chat:ChatThread){
        if(isBusy(chat))return
        busy[chat.id]=true
        scope.launch{try{
            viewModel.chatRepo.acceptMessageRequest(chat.id).onSuccess{
                requestPreviewId=null;folder="Primary";showDeclined=false;filter="All";viewModel.showToast("Request accepted")
                onOpenDirectChat(chat.id,other(chat))
            }.onFailure{viewModel.showToast("Could not accept request. Retry.")}
        }finally{busy.remove(chat.id)}}
    }
    fun block(chat:ChatThread){
        if(isBusy(chat))return
        busy[chat.id]=true
        val uid=other(chat)
        scope.launch{try{viewModel.socialRepo.blockUser(uid,peers[uid]?.fullName.orEmpty())
            .onSuccess{requestPreviewId=null;viewModel.showToast("User blocked")}
            .onFailure{viewModel.showToast("Block failed")}}finally{busy.remove(chat.id)}}
    }
    fun avatar(uid:String,fallback:()->Unit){
        val now=System.currentTimeMillis()
        val live=liveStories.filter{it.isActive(now)}
        val unseen=live.indexOfFirst{it.authorId==uid&&it.id !in allSeen}
        val i=if(uid!=me.userId&&unseen>=0)unseen else live.indexOfFirst{it.authorId==uid}
        if(i>=0){onOpenStory(live,i)}
        else{
            val old=oldStories.filter{it.expiresAtMillis>now};val idx=old.indexOfFirst{it.authorId==uid}
            if(idx>=0){seen=ArrayList((seen+old[idx].id).distinct());onOpenLegacyStory(old,idx)}else fallback()
        }
    }
    fun connect(uid:String, noteReply:String=""){
        if(uid==me.userId){onOpenProfile(uid);return}
        if(uid in blockedIds||uid.isBlank()||connecting)return
        if(noteReply.isNotBlank()){
            val previous=replyNote
            val latest=notes.firstOrNull{it.id==uid&&it.createdAt==previous?.createdAt&&it.active(System.currentTimeMillis())}
            if(latest==null|| (latest.audience=="friends"&&uid !in friends)||(latest.audience=="mutual_followers"&&uid !in mutual)){
                viewModel.showToast("This note is no longer available.");replyNote=null;return
            }
        }
        connecting=true
        scope.launch{
            try{viewModel.chatRepo.ensureChat(uid,uid in friends).onSuccess{id->
                if(noteReply.isNotBlank()){
                    viewModel.chatRepo.sendMessage(id,uid,"text",noteReply,clientMessageId=replyClientId).onSuccess{replyNote=null;message="";replyClientId="";viewModel.showToast("Reply sent")}.onFailure{viewModel.showToast("Reply failed. Retry.")}
                }else{compose=false;val existing=chats.firstOrNull{it.id==id}
                    if(existing!=null&&InboxPolicy.incoming(existing,me.userId))requestPreviewId=id else onOpenDirectChat(id,uid)}
            }.onFailure{viewModel.showToast(it.message?:"Could not open chat")}}finally{connecting=false}
        }
    }
    val allowed=chats.filter{InboxPolicy.allowed(it,me.userId,pref(it),blockedIds)}
    val declined=allowed.filter{InboxPolicy.declined(it,me.userId,pref(it))}
    val requests=allowed.filter{InboxPolicy.incoming(it,me.userId)&&!InboxPolicy.declined(it,me.userId,pref(it))}
    val active=allowed.filter{InboxPolicy.active(it,me.userId)}
    val primary=active.filter{!pref(it).general}
    val counts=InboxPolicy.counts(chats,me.userId,preferences,blockedIds)
    val selected=(when(folder){"Requests"->if(showDeclined)declined else requests;"General"->active.filter{pref(it).general};else->primary}).filter{chat->
        val user=peers[other(chat)]
        InboxPolicy.matches(chat,user,query)&&
        when(filter){"Unread"->InboxPolicy.unread(chat,me.userId,pref(chat))>0;"Pinned"->pref(chat).pinned;"Close friends"->other(chat) in closeFriends;"Media"->InboxPolicy.hasMedia(chat);else->true}
    }.sortedWith(compareByDescending<ChatThread>{pref(it).pinned}.thenByDescending{it.updatedAt?.toDate()?.time?:0})
    val preview=allowed.firstOrNull{it.id==requestPreviewId&&InboxPolicy.incoming(it,me.userId)}
    if(preview!=null){
        InboxRequestPreview(preview,peers[other(preview)],me.userId,viewModel.chatRepo,pref(preview).declinedRequest,isBusy(preview),
            onBack={requestPreviewId=null},onAccept={accept(preview)},onDecline={pendingRemove=preview},onRestore={update(preview,pref(preview).copy(declinedRequest=false),mapOf("declinedRequest" to false));requestPreviewId=null;showDeclined=false},
            onBlock={block(preview)})
    }else if(compose){
        InboxComposeScreen(directory.filter{it.userId!=me.userId&&it.userId !in blockedIds},composeQuery,{composeQuery=it},connecting,{compose=false},{connect(it)})
    }else Column(Modifier.fillMaxSize().background(T.Background).windowInsetsPadding(WindowInsets.safeDrawing)){
        InboxHeader(me.username,onBack,{composeQuery="";compose=true},onOpenSettings)
        InboxSearchBar(query){query=it}
        NotesAndMapTray(me,notes.filter{it.active(clock)&&it.id !in blockedIds&&(it.id==me.userId||(it.audience=="friends"&&it.id in friends)||(it.audience=="mutual_followers"&&it.id in mutual))},peers,activeAuthors,seenAuthors,{noteEdit=true},{replyNote=it;message="";replyClientId="note_"+java.util.UUID.randomUUID().toString()},{uid->avatar(uid){if(uid==me.userId)onOpenProfile(uid) else connect(uid)}},{map=true})
        InboxFilterChips(folder,filter,counts.primary,counts.requests,{folder=it;filter="All";showDeclined=false},{filter=it})
        if(inboxError!=null)Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
            Text(inboxError.orEmpty(),Modifier.weight(1f),color=T.Secondary);TextButton(onClick=viewModel::refreshInbox,enabled=!refreshing){Text("Retry")}
        }
        if(folder=="Requests")Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
            FilterChip(selected=!showDeclined,onClick={showDeclined=false},label={Text("Pending (${requests.size})")})
            FilterChip(selected=showDeclined,onClick={showDeclined=true},label={Text("Declined (${declined.size})")})
        }
        PullToRefreshBox(isRefreshing=refreshing,onRefresh=viewModel::refreshInbox,modifier=Modifier.weight(1f).fillMaxWidth()){
        LazyColumn(Modifier.fillMaxSize()){
            if(folder=="Primary"&&filter=="All"){
                items(AiCompanions.ALL.filter{query.isBlank()||it.name.contains(query,true)},key={"ai_"+it.id}){bot->
                    Row(Modifier.fillMaxWidth().clickable{onOpenAiChat(bot.id)}.padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        UserAvatar(bot.name,drawableRes=bot.avatarRes,size=56.dp)
                        Column{Text(bot.name,color=T.Primary);Text("AI companion · Private chat",color=T.Secondary,style=MaterialTheme.typography.bodySmall)}
                    }
                }
            }
            if(selected.isEmpty())item{Text(if(folder=="Requests")if(showDeclined)"No declined requests" else "No pending requests" else "No matching conversations",Modifier.padding(24.dp),color=T.Secondary)}
            items(selected,key={it.id}){chat->
                val uid=other(chat);val user=peers[uid]
                if(folder=="Requests"){
                    Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp)){
                        Row(Modifier.fillMaxWidth().clickable{requestPreviewId=chat.id},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            StoryAvatar(user?.fullName?:"User",user?.photoUrl.orEmpty(),uid in activeAuthors,uid in seenAuthors,onClick={avatar(uid){onOpenProfile(uid)}})
                            Column(Modifier.weight(1f)){Text(user?.fullName?:"User",color=T.Primary);Text(chat.lastMessage,color=T.Secondary,maxLines=2)}
                            Text("View",color=T.Accent)
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            TextButton(enabled=!isBusy(chat),onClick={accept(chat)}){Text("Accept",color=T.Accent)}
                            if(showDeclined)TextButton(enabled=!isBusy(chat),onClick={update(chat,pref(chat).copy(declinedRequest=false),mapOf("declinedRequest" to false))}){Text("Restore",color=T.Secondary)}
                            else TextButton(enabled=!isBusy(chat),onClick={pendingRemove=chat}){Text("Decline",color=T.Secondary)}
                            TextButton(enabled=!isBusy(chat),onClick={block(chat)}){Text("Block",color=T.Secondary)}
                        }
                    }
                }else ConversationRow(chat,user,me.userId,pref(chat),uid in activeAuthors,uid in seenAuthors,{open(chat)},{avatar(uid){open(chat)}}){action->
                    val p=pref(chat)
                    when(action){
                        "Pin","Unpin"->update(chat,p.copy(pinned=!p.pinned),mapOf("pinned" to !p.pinned))
                        "Mark unread"->update(chat,p.copy(markedUnread=true),mapOf("markedUnread" to true))
                        "Mark read"->{viewModel.clearManualUnread(chat.id);scope.launch{viewModel.chatRepo.markChatRead(chat,false).onFailure{viewModel.showToast("Could not mark read")}}}
                        "Move to Primary","Move to General"->update(chat,p.copy(general=!p.general),mapOf("general" to !p.general))
                        "Mute","Unmute"->if(!isBusy(chat)){busy[chat.id]=true;scope.launch{try{viewModel.chatRepo.toggleMuteChat(chat).onFailure{viewModel.showToast("Mute update failed")}}finally{busy.remove(chat.id)}}}
                        "Remove from inbox"->pendingRemove=chat
                    }
                }
            }
        }
        }
        InboxBottomNav(counts.total.toLong(),me,onNavigate)
    }
    if (noteEdit) {
        when (val state = ownNoteState) {
            UiState.Loading -> AlertDialog(onDismissRequest = { noteEdit = false },
                title = { Text("Your note") },
                text = { Text("Checking your existing note…") },
                confirmButton = { TextButton(onClick = { noteRetry++ }) { Text("Retry") } },
                dismissButton = { TextButton(onClick = { noteEdit = false }) { Text("Close") } })
            is UiState.Error -> AlertDialog(onDismissRequest = { noteEdit = false },
                title = { Text("Your note is unavailable") },
                text = { Text(state.message + " Your existing note has not been changed.") },
                confirmButton = { TextButton(onClick = { noteRetry++ }) { Text("Retry") } },
                dismissButton = { TextButton(onClick = { noteEdit = false }) { Text("Close") } })
            is UiState.Success -> {
                val existing = state.data?.takeIf { it.active(clock) || it.state == "draft" }
                var text by remember { mutableStateOf(existing?.text.orEmpty()) }
                var track by remember { mutableStateOf(existing?.track.orEmpty()) }
                var artist by remember { mutableStateOf(existing?.artist.orEmpty()) }
                var audience by remember { mutableStateOf(existing?.audience ?: "friends") }
                var noteError by remember { mutableStateOf<String?>(null) }
                AlertDialog(onDismissRequest = { if (!noteBusy) noteEdit = false },
                    title = { Text(if (existing?.active(clock) == true) "Edit your note" else "Leave a note") },
                    text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        UserAvatar(name = me.fullName, photoUrl = me.photoUrl, size = 64.dp)
                        OutlinedTextField(text, { text = it.take(60) }, label = { Text("What's on your mind?") },
                            enabled = !noteBusy, supportingText = { Text("${text.length}/60") }, modifier = Modifier.fillMaxWidth().testTag("note_text"))
                        OutlinedTextField(track, { track = it.take(100) }, label = { Text("Track title (text tag only)") }, enabled = !noteBusy)
                        OutlinedTextField(artist, { artist = it.take(100) }, label = { Text("Artist (optional)") }, enabled = !noteBusy)
                        Text("Share with", color = T.Primary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("friends" to "Friends", "mutual_followers" to "Mutual follows").forEach { (key, label) ->
                                FilterChip(selected = audience == key, onClick = { audience = key }, label = { Text(label) }, enabled = !noteBusy)
                            }
                        }
                        Text("Disappears after 24 hours. Only your selected audience can see it; replies are private. Music tags do not play audio.", color = T.Secondary)
                        if (existing?.state == "draft") Text("A previous post was interrupted. You can finish it or remove the draft.", color = T.Secondary)
                        noteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        if (existing != null) TextButton(enabled = !noteBusy, onClick = {
                            noteBusy = true; noteError = null
                            scope.launch {
                                try { repo.removeNote(me.userId); noteEdit = false }
                                catch (e: CancellationException) { throw e }
                                catch (e: Exception) { noteError = ChatSyncPolicy.failure(e, "Note removal") }
                                finally { noteBusy = false }
                            }
                        }) { Text("Delete note") }
                    } },
                    confirmButton = { TextButton(enabled = !noteBusy && (text.isNotBlank() || track.isNotBlank()), onClick = {
                        noteBusy = true; noteError = null
                        scope.launch {
                            try { repo.publish(me.userId, text, track, artist, audience); noteEdit = false }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { noteError = ChatSyncPolicy.failure(e, "Note publishing") }
                            finally { noteBusy = false }
                        }
                    }, modifier = Modifier.testTag("note_share")) {
                        Text(if (noteBusy) "Sharing…" else if (existing?.active(clock) == true) "Share updated note" else "Share")
                    } },
                    dismissButton = { TextButton(onClick = { noteEdit = false }, enabled = !noteBusy) { Text("Cancel") } })
            }
        }
    }
    replyNote?.let{note->AlertDialog(onDismissRequest={if(!connecting)replyNote=null},title={Text("Reply to "+(peers[note.id]?.fullName?:"note"))},text={Column{Text(note.text);OutlinedTextField(message,{message=it.take(1000)},label={Text("Private reply")})}},confirmButton={TextButton(enabled=message.isNotBlank()&&!connecting&&note.active(clock),onClick={connect(note.id,"Reply to note: "+message)}){Text("Send")}},dismissButton={TextButton(enabled=!connecting,onClick={replyNote=null}){Text("Cancel")}})}
    if(map)AlertDialog(onDismissRequest={map=false},title={Text("Friends map · Location off")},text={Text("To view an explicitly shared live location, open your accepted chat with that contact. To share your own approximate location, open a chat and tap + → Live location. No public friend map or background location tracking.")},confirmButton={TextButton(onClick={map=false}){Text("Close")}})
    pendingRemove?.let{chat->
        val request=InboxPolicy.incoming(chat,me.userId)
        AlertDialog(onDismissRequest={pendingRemove=null},title={Text(if(request)"Decline message request?" else "Remove from your inbox?")},
            text={Text(if(request)"The messages stay saved privately. This sender cannot send more pending messages unless you restore or accept the request." else "The conversation will be hidden from your inbox, not deleted from either account. A new message may make it visible again.")},
            confirmButton={TextButton(onClick={
                pendingRemove=null
                if(request){update(chat,pref(chat).copy(declinedRequest=true,markedUnread=false),mapOf("declinedRequest" to true,"markedUnread" to false));requestPreviewId=null;showDeclined=false}
                else{val stamp=Timestamp.now();update(chat,pref(chat).copy(hiddenAt=stamp,markedUnread=false),mapOf("hiddenAt" to FieldValue.serverTimestamp(),"markedUnread" to false))}
            },enabled=!isBusy(chat)){Text(if(request)"Decline" else "Remove")}},dismissButton={TextButton(onClick={pendingRemove=null}){Text("Cancel")}})
    }
}

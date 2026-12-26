package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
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

@Composable
fun ChatInboxScreen(
    viewModel:MainViewModel, me:UserProfile, onBack:()->Unit,
    onOpenAiChat:(String)->Unit,onOpenDirectChat:(String,String)->Unit,onOpenSettings:()->Unit,
    onOpenStory:(List<StoryV2>,Int)->Unit={_,_->},onOpenLegacyStory:(List<Story>,Int)->Unit={_,_->},
    onOpenProfile:(String)->Unit={},onNavigate:(String)->Unit={}
){
    BackHandler{onBack()}
    val scope=rememberCoroutineScope()
    val repo=remember(viewModel){InboxRepository(viewModel.socialRepo.firestoreDb)}
    val chats by viewModel.chatsState.collectAsStateWithLifecycle()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val legacyStories by viewModel.storiesState.collectAsStateWithLifecycle()
    val following by viewModel.followingIdsState.collectAsStateWithLifecycle()
    val followers by viewModel.followerIdsState.collectAsStateWithLifecycle()
    val mutual=following.orEmpty().intersect(followers.orEmpty())
    val friends=remember(friendships,me.userId){viewModel.friendUidsFrom(friendships)}
    val blockedIds=remember(blocked){blocked.map{it.blockedUid}.toSet()}
    val peers=remember(directory){directory.associateBy{it.userId}}
    val prefFlow=remember(repo,me.userId){repo.preferences(me.userId).catch{e->if(e is CancellationException)throw e;viewModel.showToast("Inbox preferences unavailable. Existing chats are safe.");emit(emptyMap())}}
    val preferences by prefFlow.collectAsStateWithLifecycle(initialValue=emptyMap())
    val notePeers=(friends+mutual)-blockedIds
    val noteFlow=remember(repo,me.userId,notePeers){repo.notes(me.userId,notePeers)}
    val notes by noteFlow.collectAsStateWithLifecycle(initialValue=emptyList())
    val storyFlow=remember(viewModel,me.userId,friends,following){viewModel.storyV2Repo.observeTray(me.userId,friends,following.orEmpty())}
    val stories by storyFlow.collectAsStateWithLifecycle(initialValue=emptyList())
    val closeFlow=remember(viewModel,me.userId){viewModel.storyV2Repo.closeFriends(me.userId).catch{e->if(e is CancellationException)throw e;emit(emptySet())}}
    val closeFriends by closeFlow.collectAsStateWithLifecycle(initialValue=emptySet())
    var clock by remember{mutableLongStateOf(System.currentTimeMillis())}
    LaunchedEffect(Unit){while(true){delay(15_000);clock=System.currentTimeMillis()}}
    var seen by rememberSaveable(me.userId){mutableStateOf(arrayListOf<String>())}
    val liveStories=stories.filter{it.isActive(clock)&&it.authorId !in blockedIds}.distinctBy{it.id}.sortedBy{it.createdAt?.toDate()?.time?:0}.groupBy{it.authorId}.values.flatten()
    val oldStories=legacyStories.filter{it.expiresAtMillis>clock&&it.authorId !in blockedIds&&(it.authorId==me.userId||it.audience=="public"||(it.audience=="friends"&&it.authorId in friends))}.sortedBy{it.createdAt?.toDate()?.time?:0}.groupBy{it.authorId}.values.flatten()
    val activeAuthors=(liveStories.map{it.authorId}+oldStories.map{it.authorId}).toSet()
    var serverSeen by remember(me.userId){mutableStateOf(emptySet<String>())}
    val recordedSeen by viewModel.storyV2Repo.recordedSeenIds.collectAsStateWithLifecycle()
    LaunchedEffect(liveStories.map{it.id},me.userId){
        serverSeen=liveStories.filter{viewModel.storyV2Repo.seen(it.id,me.userId)}.map{it.id}.toSet()
    }
    val allSeen=seen.toSet()+serverSeen+recordedSeen
    val seenAuthors=activeAuthors.filter{author-> (liveStories.filter{it.authorId==author}.map{it.id}+oldStories.filter{it.authorId==author}.map{it.id}).all{it in allSeen}}.toSet()
    var folder by rememberSaveable{mutableStateOf("Primary")}
    var filter by rememberSaveable{mutableStateOf("All")}
    var query by rememberSaveable{mutableStateOf("")}
    var noteEdit by remember{mutableStateOf(false)}
    var replyNote by remember{mutableStateOf<InboxNote?>(null)}
    var map by remember{mutableStateOf(false)}
    var compose by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    var pendingRemove by remember{mutableStateOf<ChatThread?>(null)}
    val optimistic=remember{mutableStateMapOf<String,InboxPreference>()}
    val busy=remember{mutableStateMapOf<String,Boolean>()}
    var noteBusy by remember{mutableStateOf(false)}
    var connecting by remember{mutableStateOf(false)}
    LaunchedEffect(preferences){
        optimistic.keys.toList().forEach{id->if(preferences[id]==optimistic[id])optimistic.remove(id)}
    }
    fun pref(chat:ChatThread)=optimistic[chat.id]?:preferences[chat.id]?:InboxPreference(id=chat.id)
    fun update(chat:ChatThread,next:InboxPreference,field:Map<String,Any>){
        if(busy[chat.id]==true)return
        optimistic[chat.id]=next;busy[chat.id]=true
        scope.launch{
            try{repo.preference(me.userId,chat.id,field);delay(1400);if(optimistic[chat.id]==next)optimistic.remove(chat.id)}
            catch(e:CancellationException){throw e}
            catch(e:Exception){optimistic.remove(chat.id);viewModel.showToast("Inbox update failed. Retry.")}
            finally{busy.remove(chat.id)}
        }
    }
    fun other(chat:ChatThread)=chat.participantUids.firstOrNull{it!=me.userId}.orEmpty()
    fun open(chat:ChatThread){
        if(pref(chat).markedUnread)update(chat,pref(chat).copy(markedUnread=false),mapOf("markedUnread" to false))
        onOpenDirectChat(chat.id,other(chat))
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
        if(connecting)return
        connecting=true
        scope.launch{
            try{viewModel.chatRepo.ensureChat(uid,uid in friends).onSuccess{id->
                if(noteReply.isNotBlank()){
                    viewModel.chatRepo.sendMessage(id,uid,"text",noteReply).onSuccess{replyNote=null;message="";viewModel.showToast("Reply sent")}.onFailure{viewModel.showToast("Reply failed. Retry.")}
                }else{compose=false;onOpenDirectChat(id,uid)}
            }.onFailure{viewModel.showToast(it.message?:"Could not open chat")}}finally{connecting=false}
        }
    }
    val allowed=chats.filter{other(it).isNotBlank()&&other(it) !in blockedIds&&InboxPolicy.visible(it,pref(it))}
    val requests=allowed.filter{it.status=="request"&&it.requestedBy!=me.userId}
    val active=allowed.filter{it.status=="active"||(it.status=="request"&&it.requestedBy==me.userId)}
    val primary=active.filter{!pref(it).general}
    val unread=primary.sumOf{InboxPolicy.unread(it,me.userId,pref(it))}
    val selected=(when(folder){"Requests"->requests;"General"->active.filter{pref(it).general};else->primary}).filter{chat->
        val user=peers[other(chat)]
        (query.isBlank()||user?.fullName?.contains(query,true)==true||user?.username?.contains(query,true)==true||chat.lastMessage.contains(query,true))&&
        when(filter){"Unread"->InboxPolicy.unread(chat,me.userId,pref(chat))>0;"Pinned"->pref(chat).pinned;"Close friends"->other(chat) in closeFriends;"Media"->listOf("photo","video","GIF","post","story","reel","meme").any{chat.lastMessage.contains(it,true)};else->true}
    }.sortedWith(compareByDescending<ChatThread>{pref(it).pinned}.thenByDescending{it.updatedAt?.toDate()?.time?:0})
    Column(Modifier.fillMaxSize().background(T.Background).windowInsetsPadding(WindowInsets.safeDrawing)){
        InboxHeader(me.username,onBack,{compose=true},onOpenSettings)
        InboxSearchBar(query){query=it}
        NotesAndMapTray(me,notes.filter{it.active(clock)&&it.id !in blockedIds&&(it.id==me.userId||(it.audience=="friends"&&it.id in friends)||(it.audience=="mutual_followers"&&it.id in mutual))},peers,activeAuthors,seenAuthors,{noteEdit=true},{replyNote=it;message=""},{uid->avatar(uid){if(uid==me.userId)onOpenProfile(uid) else connect(uid)}},{map=true})
        InboxFilterChips(folder,filter,unread,requests.size,{folder=it;filter="All"},{filter=it})
        LazyColumn(Modifier.weight(1f).fillMaxWidth()){
            if(folder=="Primary"&&filter=="All"){
                items(AiCompanions.ALL.filter{query.isBlank()||it.name.contains(query,true)},key={"ai_"+it.id}){bot->
                    Row(Modifier.fillMaxWidth().clickable{onOpenAiChat(bot.id)}.padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                        UserAvatar(bot.name,drawableRes=bot.avatarRes,size=56.dp)
                        Column{Text(bot.name,color=T.Primary);Text("AI companion · Private chat",color=T.Secondary,style=MaterialTheme.typography.bodySmall)}
                    }
                }
            }
            if(selected.isEmpty())item{Text(if(folder=="Requests")"No pending requests" else "No matching conversations",Modifier.padding(24.dp),color=T.Secondary)}
            items(selected,key={it.id}){chat->
                val uid=other(chat);val user=peers[uid]
                if(folder=="Requests"){
                    Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp)){
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                            StoryAvatar(user?.fullName?:"User",user?.photoUrl.orEmpty(),uid in activeAuthors,uid in seenAuthors,onClick={avatar(uid){onOpenProfile(uid)}})
                            Column(Modifier.weight(1f)){Text(user?.fullName?:"User",color=T.Primary);Text(chat.lastMessage,color=T.Secondary,maxLines=2)}
                        }
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            TextButton(enabled=busy[chat.id]!=true,onClick={busy[chat.id]=true;scope.launch{try{viewModel.chatRepo.acceptMessageRequest(chat.id).onSuccess{viewModel.showToast("Request accepted")}.onFailure{viewModel.showToast("Could not accept request")}}finally{busy.remove(chat.id)}}}){Text("Accept",color=T.Accent)}
                            TextButton(onClick={pendingRemove=chat}){Text("Decline",color=T.Secondary)}
                            TextButton(onClick={scope.launch{viewModel.socialRepo.blockUser(uid,user?.fullName.orEmpty()).onSuccess{viewModel.showToast("User blocked")}.onFailure{viewModel.showToast("Block failed")}}}){Text("Block",color=T.Secondary)}
                        }
                    }
                }else ConversationRow(chat,user,me.userId,pref(chat),uid in activeAuthors,uid in seenAuthors,{open(chat)},{avatar(uid){open(chat)}}){action->
                    val p=pref(chat)
                    when(action){
                        "Pin","Unpin"->update(chat,p.copy(pinned=!p.pinned),mapOf("pinned" to !p.pinned))
                        "Mark unread"->update(chat,p.copy(markedUnread=true),mapOf("markedUnread" to true))
                        "Move to Primary","Move to General"->update(chat,p.copy(general=!p.general),mapOf("general" to !p.general))
                        "Mute","Unmute"->scope.launch{viewModel.chatRepo.toggleMuteChat(chat).onFailure{viewModel.showToast("Mute update failed")}}
                        "Remove from inbox"->pendingRemove=chat
                    }
                }
            }
        }
        InboxBottomNav(active.sumOf{InboxPolicy.unread(it,me.userId,pref(it))},me,onNavigate)
    }
    if(noteEdit){
        val existing=notes.firstOrNull{it.id==me.userId&&it.active(clock)}
        var text by remember{mutableStateOf(existing?.text.orEmpty())};var track by remember{mutableStateOf(existing?.track.orEmpty())};var artist by remember{mutableStateOf(existing?.artist.orEmpty())};var audience by remember{mutableStateOf(existing?.audience?:"friends")}
        AlertDialog(onDismissRequest={if(!noteBusy)noteEdit=false},title={Text("Your 24-hour note")},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(text,{text=it.take(60)},label={Text("Note · 60 characters")})
                OutlinedTextField(track,{track=it.take(100)},label={Text("Track title (optional)")})
                OutlinedTextField(artist,{artist=it.take(100)},label={Text("Artist (optional)")})
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("friends" to "Friends","mutual_followers" to "Mutual follows").forEach{(key,label)->FilterChip(selected=audience==key,onClick={audience=key},label={Text(label)},enabled=!noteBusy)}}
                Text("Visible to the selected audience for 24 hours. Music is a text tag; no audio is uploaded.",color=T.Secondary)
                if(existing!=null)TextButton(enabled=!noteBusy,onClick={noteBusy=true;scope.launch{try{repo.removeNote(me.userId);noteEdit=false}catch(e:CancellationException){throw e}catch(_:Exception){viewModel.showToast("Could not remove note")}finally{noteBusy=false}}}){Text("Remove note")}
            }},
            confirmButton={TextButton(enabled=!noteBusy&&(text.isNotBlank()||track.isNotBlank()),onClick={noteBusy=true;scope.launch{try{repo.publish(me.userId,text,track,artist,audience);noteEdit=false}catch(e:CancellationException){throw e}catch(_:Exception){viewModel.showToast("Note could not be posted. Retry.")}finally{noteBusy=false}}}){Text(if(noteBusy)"Posting…" else "Post note")}},
            dismissButton={TextButton(onClick={noteEdit=false},enabled=!noteBusy){Text("Cancel")}})
    }
    replyNote?.let{note->AlertDialog(onDismissRequest={if(!connecting)replyNote=null},title={Text("Reply to "+(peers[note.id]?.fullName?:"note"))},text={Column{Text(note.text);OutlinedTextField(message,{message=it.take(1000)},label={Text("Private reply")})}},confirmButton={TextButton(enabled=message.isNotBlank()&&!connecting&&note.active(clock),onClick={connect(note.id,"Reply to note: "+message)}){Text("Send")}},dismissButton={TextButton(enabled=!connecting,onClick={replyNote=null}){Text("Cancel")}})}
    if(map)AlertDialog(onDismissRequest={map=false},title={Text("Friends map · Location off")},text={Text("For You does not collect or share your location in the inbox. Live friend locations are not enabled in this build.")},confirmButton={TextButton(onClick={map=false}){Text("Close")}})
    if(compose)AlertDialog(onDismissRequest={compose=false},title={Text("New message")},text={LazyColumn(Modifier.heightIn(max=340.dp)){items(directory.filter{it.userId!=me.userId&&it.userId !in blockedIds}.filter{query.isBlank()||it.fullName.contains(query,true)||it.username.contains(query,true)}.take(60),key={it.userId}){u->Row(Modifier.fillMaxWidth().clickable{connect(u.userId)}.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){UserAvatar(u.fullName,u.photoUrl,size=44.dp);Text(u.fullName)}}}},confirmButton={TextButton(onClick={compose=false}){Text("Close")}})
    pendingRemove?.let{chat->AlertDialog(onDismissRequest={pendingRemove=null},title={Text(if(chat.status=="request")"Decline request?" else "Remove from your inbox?")},text={Text("The conversation will be hidden from your inbox, not deleted from either account. A new message may make it visible again.")},confirmButton={TextButton(onClick={pendingRemove=null;val stamp=Timestamp.now();update(chat,pref(chat).copy(hiddenAt=stamp),mapOf("hiddenAt" to FieldValue.serverTimestamp()))}){Text("Remove")}},dismissButton={TextButton(onClick={pendingRemove=null}){Text("Cancel")}})}
}

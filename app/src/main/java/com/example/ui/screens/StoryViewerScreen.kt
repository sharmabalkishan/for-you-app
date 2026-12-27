package com.example.ui.screens

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.MediaUtils
import com.example.core.StoryGesture
import com.example.core.StoryViewerPolicy
import com.example.data.model.Story
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.screens.stories.StoryGestureLayer
import com.example.ui.screens.stories.StorySegments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import com.example.data.model.UiState

/** Compatibility viewer for pre-V2 photo/text stories. New stories use StoryViewerV2Screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewerScreen(stories:List<Story>,initialIndex:Int,me:UserProfile,viewModel:MainViewModel,onClose:()->Unit,onOpenProfile:(String)->Unit={}) {
    if(stories.isEmpty()){LaunchedEffect(Unit){onClose()};return}
    val order=remember(stories){StoryViewerPolicy.groupedOrder(stories.size,stories.map{it.authorId})}
    val ordered=remember(stories,order){order.map{stories[it]}}
    val authors=remember(ordered){ordered.map{it.authorId}}
    var index by rememberSaveable(stories.map{it.id}){mutableIntStateOf(order.indexOf(initialIndex.coerceIn(0,stories.lastIndex)).coerceAtLeast(0))}
    val reference=ordered[index.coerceIn(0,ordered.lastIndex)]
    var retry by remember(reference.id){mutableIntStateOf(0)}
    val liveFlow=remember(reference.id,retry){
        viewModel.socialRepo.observeLegacyStory(reference.id,serverConfirmedOnly=true).map<Story?,UiState<Story?>> { UiState.Success(it) }
            .catch { e -> if(e is CancellationException)throw e;emit(UiState.Error("Could not load story")) }
    }
    val liveState=key(reference.id,retry){
        val state by liveFlow.collectAsStateWithLifecycle(initialValue=UiState.Loading)
        state
    }
    val current=(liveState as? UiState.Success)?.data
    val story=current ?: reference
    val scope=rememberCoroutineScope()
    val focus=LocalFocusManager.current
    var progress by rememberSaveable(story.id){mutableFloatStateOf(0f)}
    var held by remember(story.id){mutableStateOf(false)}
    var focused by remember(story.id){mutableStateOf(false)}
    var menu by remember(story.id){mutableStateOf(false)}
    var reactions by remember(story.id){mutableStateOf(false)}
    var deleteConfirm by remember(story.id){mutableStateOf(false)}
    var sending by remember(story.id){mutableStateOf(false)}
    var reply by rememberSaveable(story.id){mutableStateOf("")}
    var notice by remember(story.id){mutableStateOf("")}
    var clock by remember{mutableLongStateOf(System.currentTimeMillis())}
    val owner=LocalLifecycleOwner.current
    var foreground by remember(owner){mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    DisposableEffect(owner){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_PAUSE||event==Lifecycle.Event.ON_STOP)foreground=false else if(event==Lifecycle.Event.ON_RESUME)foreground=true}
        owner.lifecycle.addObserver(observer);onDispose{owner.lifecycle.removeObserver(observer)}
    }
    val friends by viewModel.feedFriendIdsState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    var metadataTimedOut by remember(reference.id,retry){mutableStateOf(false)}
    LaunchedEffect(reference.id,retry,liveState is UiState.Loading,foreground){
        if(liveState is UiState.Loading&&foreground){
            delay(StoryViewerPolicy.LOAD_TIMEOUT_MS)
            metadataTimedOut=true
        }
    }
    val active=current!=null && current.id==reference.id && current.authorId==reference.authorId &&
        story.expiresAtMillis>clock && story.authorId !in blocked.map{it.blockedUid} &&
        (story.authorId==me.userId||story.audience=="public"||(story.audience=="friends"&&story.authorId in friends))
    val reactionFlow=remember(story.id,me.userId){viewModel.socialRepo.observeLegacyStoryReaction(story.id,me.userId)}
    val serverReaction by reactionFlow.collectAsStateWithLifecycle(initialValue=null)
    var pendingReaction by remember(story.id){mutableStateOf<String?>(null)}
    val liked=(pendingReaction?:serverReaction)=="❤️"
    LaunchedEffect(serverReaction,sending){if(!sending&&serverReaction==pendingReaction)pendingReaction=null}
    val renderedIndex=index
    var leaving by remember(reference.id){mutableStateOf(false)}
    var restart by remember(reference.id){mutableIntStateOf(0)}
    fun move(delta:Int){
        if(!StoryViewerPolicy.isCurrent(renderedIndex,index,leaving))return
        val next=index+delta
        if(next<0){progress=0f;restart++}else if(next>=ordered.size){leaving=true;onClose()}else index=next
    }
    fun moveAuthor(delta:Int){
        if(!StoryViewerPolicy.isCurrent(renderedIndex,index,leaving))return
        val next=StoryViewerPolicy.authorTarget(authors,ordered.size,index,delta)
        if(next!=null)index=next else if(delta>0){leaving=true;onClose()}else {progress=0f;restart++}
    }
    BackHandler{when{reactions->reactions=false;menu->menu=false;else->onClose()}}
    LaunchedEffect(Unit){while(true){delay(1000);clock=System.currentTimeMillis()}}
    var mediaReady by remember(story.id,retry,story.mediaUrl){mutableStateOf(story.mediaUrl.isBlank())}
    var mediaFailed by remember(story.id,retry,story.mediaUrl){mutableStateOf(false)}
    LaunchedEffect(story.id,retry,story.mediaUrl,active,foreground,mediaReady){
        if(active&&foreground&&!mediaReady){
            delay(StoryViewerPolicy.LOAD_TIMEOUT_MS)
            if(!mediaReady)mediaFailed=true
        }
    }
    val paused=held||focused||menu||reactions||deleteConfirm||sending||reply.isNotBlank()||!foreground||!active
    val pausedNow by rememberUpdatedState(paused)
    LaunchedEffect(story.id,retry,paused,mediaReady,mediaFailed,restart){
        if(StoryViewerPolicy.canAdvance(mediaReady,paused,mediaFailed)){
            var last=SystemClock.elapsedRealtime()
            while(progress<1f){
                delay(50)
                if(!StoryViewerPolicy.canAdvance(mediaReady,pausedNow||held||!foreground,mediaFailed))return@LaunchedEffect
                val now=SystemClock.elapsedRealtime()
                progress=StoryViewerPolicy.photoProgress(progress,now-last,5)
                last=now
            }
            if(StoryViewerPolicy.canAdvance(mediaReady,pausedNow||held||!foreground,mediaFailed))move(1)
        }
    }
    fun react(emoji:String){
        if(sending||!active||story.authorId==me.userId)return
        reactions=false;sending=true;pendingReaction=emoji
        scope.launch{
            val result=if(emoji.isBlank())viewModel.socialRepo.removeLegacyStoryReaction(story.id)else viewModel.socialRepo.reactToStory(story,me,emoji)
            result.onFailure{pendingReaction=null;notice="Reaction could not be saved"}
            sending=false;delay(2000);if(pendingReaction==emoji)pendingReaction=null
        }
    }
    fun send(){
        if(sending||reply.isBlank()||!active)return
        val message=reply.trim();sending=true
        scope.launch{try{
            val chatId=viewModel.chatRepo.ensureChat(story.authorId,story.authorId in friends).getOrThrow()
            viewModel.chatRepo.sendMessage(chatId=chatId,otherUid=story.authorId,type="text",text="Replied to your story: $message").getOrThrow()
            reply="";focus.clearFocus();notice="Reply sent"
        }catch(e:CancellationException){throw e}catch(_:Exception){notice="Reply failed. Try again."}finally{sending=false}}
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF131017))){
        if(!active)Column(Modifier.align(Alignment.Center).padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally){
            if(liveState is UiState.Loading&&!metadataTimedOut)CircularProgressIndicator(color=Color.White)
            else {
                Text(if(liveState is UiState.Loading)"Story is taking too long. Check your connection." else "Story expired or unavailable",color=Color.White)
                TextButton(onClick={retry++}){Text("Retry")}
                TextButton(onClick={scope.launch{notice=if(viewModel.socialRepo.submitReport("story",reference.id,"Could not load story").isSuccess)"Report submitted" else "Could not submit report"}}){Text("Report a problem")}
                if(notice.isNotBlank())Text(notice,color=Color.White)
            }
            TextButton(onClick={onOpenProfile(reference.authorId)}){Text("Open profile")}
            TextButton(onClick={move(1)}){Text("Next")};TextButton(onClick=onClose){Text("Close")}
        }else Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()){
            Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.Black)){
                if(story.mediaUrl.isNotBlank())key(story.id,retry,story.mediaUrl){
                    MediaImage(story.mediaUrl,story.caption,Modifier.fillMaxSize(),contentScale=ContentScale.Fit,
                        onImageDimensions={_,_->if(!mediaFailed)mediaReady=true})
                }
                else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF462638),Color(0xFFB33970)))))
                StoryGestureLayer(story.id,Modifier.matchParentSize(),onHold={held=it},onGesture={gesture->
                    when(gesture){StoryGesture.PREVIOUS->move(-1);StoryGesture.NEXT->move(1);
                        StoryGesture.PREVIOUS_AUTHOR->moveAuthor(-1);StoryGesture.NEXT_AUTHOR->moveAuthor(1);
                        StoryGesture.CLOSE->onClose();else->Unit}
                })
                if(!mediaReady&&!mediaFailed)CircularProgressIndicator(Modifier.align(Alignment.Center),color=Color.White)
                if(mediaFailed)Column(Modifier.align(Alignment.Center).background(Color.Black.copy(alpha=.8f),RoundedCornerShape(12.dp)).padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text("Photo could not be loaded. Retry.",color=Color.White)
                    TextButton(onClick={retry++}){Text("Retry")}
                    TextButton(onClick={scope.launch{notice=if(viewModel.socialRepo.submitReport("story",story.id,"Could not load story media").isSuccess)"Report submitted" else "Could not submit report"}}){Text("Report a problem")}
                }
                if(story.caption.isNotBlank())Text(story.caption,color=Color.White,style=MaterialTheme.typography.titleLarge,
                    modifier=Modifier.align(if(story.mediaUrl.isBlank())Alignment.Center else Alignment.BottomCenter).padding(16.dp).background(Color.Black.copy(alpha=.36f),RoundedCornerShape(10.dp)).padding(12.dp))
                Column(Modifier.align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha=.7f),Color.Transparent))).padding(12.dp)){
                    StorySegments(authors,ordered.size,index,progress)
                    Row(Modifier.padding(top=6.dp),verticalAlignment=Alignment.CenterVertically){
                        UserAvatar(story.authorName,story.authorPhotoUrl,size=38.dp,modifier=Modifier.clickable{onOpenProfile(story.authorId)})
                        Column(Modifier.weight(1f).padding(start=8.dp).clickable{onOpenProfile(story.authorId)}){
                            Text(story.authorUsername.ifBlank{story.authorName},color=Color.White,fontWeight=FontWeight.SemiBold)
                            Text(MediaUtils.formatRelativeTime(story.createdAt?.toDate()?.time?:0L),color=Color.LightGray,fontSize=12.sp)
                        }
                        Box{IconButton(onClick={menu=true}){Icon(Icons.Filled.MoreVert,"Story options",tint=Color.White)}
                            DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                                if(story.authorId==me.userId)DropdownMenuItem(text={Text("Delete story")},onClick={menu=false;deleteConfirm=true})
                                else DropdownMenuItem(text={Text("Report story")},onClick={menu=false;scope.launch{notice=if(viewModel.socialRepo.submitReport("story",story.id,"Reported from story viewer").isSuccess)"Report submitted" else "Could not submit report"}})
                            }
                        }
                        IconButton(onClick=onClose){Icon(Icons.Filled.Close,"Close story",tint=Color.White)}
                    }
                }
            }
            if(story.authorId!=me.userId)Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                OutlinedTextField(reply,{reply=it.take(1000)},placeholder={Text("Send message",color=Color.LightGray)},modifier=Modifier.weight(1f).onFocusChanged{focused=it.isFocused},singleLine=true,shape=RoundedCornerShape(22.dp),
                    colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=Color(0xFFFF6AA2),unfocusedBorderColor=Color.White.copy(alpha=.4f)),
                    trailingIcon={if(reply.isNotBlank())IconButton(onClick={send()},enabled=!sending){Icon(Icons.AutoMirrored.Filled.Send,"Send private reply",tint=Color(0xFFFF6AA2))}})
                Box(Modifier.size(48.dp).combinedClickable(enabled=!sending&&serverReaction!=null,onClick={react(if(liked)"" else "❤️")},onLongClick={reactions=true}),contentAlignment=Alignment.Center){
                    Icon(if(liked)Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,if(liked)"Unlike story" else "Like story",tint=if(liked)Color(0xFFFF6AA2)else Color.White)
                }
            }
            if(notice.isNotBlank())Text(notice,color=Color.White,modifier=Modifier.padding(12.dp))
        }
        if(reactions)ModalBottomSheet(onDismissRequest={reactions=false}){
            Text("React to story",Modifier.padding(16.dp),style=MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth().padding(bottom=20.dp),horizontalArrangement=Arrangement.SpaceEvenly){
                listOf("❤️","😍","😂","🔥","👏").forEach{emoji->TextButton(onClick={react(emoji)}){Text(emoji,fontSize=22.sp)}}
            }
        }
        if(deleteConfirm)AlertDialog(onDismissRequest={deleteConfirm=false},title={Text("Delete story?")},confirmButton={TextButton(onClick={deleteConfirm=false;scope.launch{viewModel.socialRepo.deleteStory(story.id).onSuccess{onClose()}.onFailure{notice="Could not delete story"}}}){Text("Delete")}},dismissButton={TextButton(onClick={deleteConfirm=false}){Text("Cancel")}})
    }
}

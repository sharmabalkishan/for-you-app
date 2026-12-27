package com.example.ui.screens.stories

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.content.ContentValues
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.compose.foundation.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.flowOf
import java.util.UUID
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import com.example.core.*
import com.example.data.model.*
import com.example.data.repository.StoryV2Repository
import com.example.ui.MainViewModel
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import java.net.URL

private fun storyLink(id:String)=SocialLinks.url(SocialLinkKind.STORY,id)

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun StoryViewerV2Screen(ids: List<String>, initialIndex:Int, me:UserProfile, vm:MainViewModel, repo:StoryV2Repository,
    onClose:()->Unit,onOpen:(String)->Unit,onRepost:(String)->Unit,authors:List<String> = emptyList(),onOpenProfile:(String)->Unit = {},initialShare:Boolean=false) {
    if(ids.isEmpty()){LaunchedEffect(Unit){onClose()};return}
    val order=remember(ids,authors){StoryViewerPolicy.groupedOrder(ids.size,authors)}
    val orderedIds=remember(ids,order){order.map{ids[it]}}
    val orderedAuthors=remember(authors,order){if(authors.size==ids.size)order.map{authors[it]}else emptyList()}
    var index by rememberSaveable(ids,authors){mutableIntStateOf(order.indexOf(initialIndex.coerceIn(0,ids.lastIndex)).coerceAtLeast(0))}
    val id=orderedIds[index.coerceIn(0,orderedIds.lastIndex)]
    val context=LocalContext.current;val scope=rememberCoroutineScope();val clipboard=LocalClipboardManager.current
    var retry by remember(id){mutableIntStateOf(0)}
    var resolved by remember(id,retry){mutableStateOf(false)}
    var metadataTimedOut by remember(id,retry){mutableStateOf(false)}
    var current by remember(id,retry){mutableStateOf<StoryV2?>(null)}
    var url by remember(id,retry){mutableStateOf("")}
    var error by remember(id,retry){mutableStateOf("")}
    var clock by remember{mutableLongStateOf(System.currentTimeMillis())};var progress by rememberSaveable(id){mutableFloatStateOf(0f)}
    var pressed by remember(id){mutableStateOf(false)};var muted by rememberSaveable{mutableStateOf(true)}
    var shareSheet by remember(id){mutableStateOf(initialShare && index==order.indexOf(initialIndex.coerceIn(0,ids.lastIndex)))}
    var highlightPicker by remember(id){mutableStateOf(false)};var highlightName by rememberSaveable(id){mutableStateOf("Highlights")}
    var insights by remember(id){mutableStateOf(false)};var menu by remember(id){mutableStateOf(false)};var confirmDelete by remember(id){mutableStateOf(false)}
    var commentsSheet by remember(id){mutableStateOf(false)}
    var stickerSheet by remember(id){mutableStateOf(false)}
    var reactionsSheet by remember(id){mutableStateOf(false)}
    var replyFocused by remember(id){mutableStateOf(false)}
    var restart by remember(id){mutableIntStateOf(0)}
    val focusManager=LocalFocusManager.current
    var burst by remember(id){mutableStateOf("")}
    LaunchedEffect(burst){if(burst.isNotBlank()){delay(850);burst=""}}
    var reply by rememberSaveable(id){mutableStateOf("")};var notice by remember(id){mutableStateOf("")};var sending by remember(id){mutableStateOf(false)}
    val deliveryJobs by vm.storyDelivery.jobs.collectAsStateWithLifecycle()
    val replyKey=StoryDeliveryKey(id,StoryDeliveryKind.REPLY)
    val reactionKey=StoryDeliveryKey(id,StoryDeliveryKind.REACTION)
    val replyJob=deliveryJobs[replyKey]
    val reactionJob=deliveryJobs[reactionKey]
    val deliveryBusy=replyJob?.phase==StoryDeliveryPhase.RUNNING||reactionJob?.phase==StoryDeliveryPhase.RUNNING
    val deliveryRetry=replyJob?.phase==StoryDeliveryPhase.RETRY||reactionJob?.phase==StoryDeliveryPhase.RETRY
    LaunchedEffect(id,replyJob?.phase){
        if(replyJob?.phase==StoryDeliveryPhase.COMPLETE){
            if(reply.trim()==replyJob.note)reply=""
            focusManager.clearFocus();notice="Reply sent";vm.storyDelivery.dismiss(replyKey)
        }
    }
    LaunchedEffect(id,reactionJob?.phase){
        if(reactionJob?.phase==StoryDeliveryPhase.COMPLETE){
            burst=reactionJob.note
            notice=if(reactionJob.targets.isEmpty())"Reaction saved" else "Reaction sent"
            vm.storyDelivery.dismiss(reactionKey)
        }
    }
    var playingReady by remember(id,retry){mutableStateOf(false)}
    var buffering by remember(id,retry){mutableStateOf(false)}
    val owner=LocalLifecycleOwner.current
    var foreground by remember(owner){mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    DisposableEffect(owner){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_PAUSE||event==Lifecycle.Event.ON_STOP)foreground=false else if(event==Lifecycle.Event.ON_RESUME)foreground=true}
        owner.lifecycle.addObserver(observer);onDispose{owner.lifecycle.removeObserver(observer)}
    }
    val renderedIndex=index
    var leaving by remember(id){mutableStateOf(false)}
    fun move(delta:Int){
        if(!StoryViewerPolicy.isCurrent(renderedIndex,index,leaving))return
        val target=index+delta
        if(target<0){progress=0f;restart++}
        else if(target>orderedIds.lastIndex){leaving=true;onClose()}else index=target
    }
    fun moveUser(delta:Int){
        if(!StoryViewerPolicy.isCurrent(renderedIndex,index,leaving))return
        val target=StoryViewerPolicy.authorTarget(orderedAuthors,orderedIds.size,index,delta)
        if(target!=null)index=target else if(delta>0){leaving=true;onClose()}else {progress=0f;restart++}
    }
    androidx.activity.compose.BackHandler{when{shareSheet->shareSheet=false;commentsSheet->commentsSheet=false;stickerSheet->stickerSheet=false;reactionsSheet->reactionsSheet=false;insights->insights=false;else->onClose()}}
    LaunchedEffect(id,retry){
        repo.observeViewerStory(id).collect{snapshot->current=snapshot;metadataTimedOut=false;resolved=true}
    }
    LaunchedEffect(id,retry,resolved,foreground){
        if(!resolved&&foreground){
            delay(StoryViewerPolicy.LOAD_TIMEOUT_MS)
            if(!resolved){metadataTimedOut=true;resolved=true}
        }
    }
    LaunchedEffect(Unit){while(true){delay(1000);clock=System.currentTimeMillis()}}
    val blocked by vm.blockedUsersState.collectAsStateWithLifecycle()
    val s=current?.takeIf{it.id==id&&it.isActive(clock)&&blocked.none{b->b.blockedUid==it.authorId}}
    LaunchedEffect(s?.id,retry){
        url="";error="";playingReady=false;buffering=false
        if(s!=null){
            try{
                val loaded=StoryMediaClient.url(s.id)
                if(error.isBlank()){
                    if(loaded.isBlank())error="Media unavailable. Retry." else url=loaded
                }
            }catch(e:CancellationException){throw e}catch(e:Exception){if(error.isBlank())error="Could not load media. Tap retry."}
        }
    }
    // Also covers the token/URL request and stuck video buffering; a late URL cannot
    // resume a failed attempt. Retry creates fresh state and obtains a new URL.
    val waitingForMedia=s!=null && (!playingReady||buffering) && foreground && error.isBlank()
    LaunchedEffect(id,retry,waitingForMedia){
        if(waitingForMedia){
            delay(StoryViewerPolicy.LOAD_TIMEOUT_MS)
            if((!playingReady||buffering)&&error.isBlank()){error="Media is taking too long. Retry.";playingReady=false}
        }
    }
    val player=remember(id,url,s?.mediaType,retry) { if(s?.mediaType=="video"&&url.isNotBlank()) ExoPlayer.Builder(context).build().apply{setMediaItem(MediaItem.fromUri(url));prepare()}else null }
    DisposableEffect(player){
        val listener=object:Player.Listener{
            override fun onPlayerError(failure:PlaybackException){error="Video could not be loaded. Retry.";playingReady=false;buffering=false}
            override fun onRenderedFirstFrame(){if(error.isBlank())playingReady=true}
            override fun onPlaybackStateChanged(state:Int){buffering=state==Player.STATE_BUFFERING}
        }
        player?.addListener(listener)
        onDispose{player?.removeListener(listener);player?.release()}
    }
    val paused=pressed||shareSheet||commentsSheet||stickerSheet||reactionsSheet||insights||highlightPicker||menu||confirmDelete||replyFocused||reply.isNotBlank()||!foreground||sending||deliveryBusy||deliveryRetry||error.isNotBlank()||s==null
    val pausedNow by rememberUpdatedState(paused)
    LaunchedEffect(player,paused,muted){player?.volume=if(muted)0f else 1f;player?.playWhenReady=!paused}
    LaunchedEffect(restart){if(restart>0)player?.seekTo(0L)}
    LaunchedEffect(player){
        val resume=progress;var restored=false
        if(player!=null)while(true){
            delay(70)
            val state=player.playbackState
            buffering=state==Player.STATE_BUFFERING
            if(state==Player.STATE_READY&&!restored){
                restored=true
                if(resume>0f&&player.duration>0)player.seekTo((player.duration*resume.coerceIn(0f,.99f)).toLong())
            }
            val advance=StoryViewerPolicy.canAdvance(playingReady,pausedNow||buffering||pressed||!foreground,error.isNotBlank())
            if(restored&&advance)progress=StoryViewerPolicy.videoProgress(player.currentPosition,player.duration)
            if(state==Player.STATE_ENDED&&advance){move(1);break}
            if(player.playerError!=null){error="Video playback failed. Retry.";playingReady=false;break}
        }
    }
    LaunchedEffect(id,playingReady,s?.mediaType,paused,restart){
        if(s!=null&&s.mediaType!="video"&&StoryViewerPolicy.canAdvance(playingReady,paused,error.isNotBlank())){
            var last=SystemClock.elapsedRealtime()
            while(progress<1f){
                delay(50)
                if(!StoryViewerPolicy.canAdvance(playingReady,pausedNow||pressed||!foreground,error.isNotBlank()))return@LaunchedEffect
                val now=SystemClock.elapsedRealtime()
                progress=StoryViewerPolicy.photoProgress(progress,now-last,s.durationSec)
                last=now
            }
            if(StoryViewerPolicy.canAdvance(playingReady,pausedNow||pressed||!foreground,error.isNotBlank()))move(1)
        }
    }
    LaunchedEffect(s?.id,playingReady,foreground,error){
        if(s!=null&&playingReady&&foreground&&error.isBlank())vm.storyInteractions.markViewed(s,me)
    }
    val friendIds by vm.feedFriendIdsState.collectAsStateWithLifecycle()
    val likedFlow=remember(id,me.userId,s?.authorId){
        if(s==null||s.authorId==me.userId)flowOf(StoryHeartRead(null,0L))else vm.storyInteractions.read(id)
    }
    val heartRead=key(id,s?.authorId){
        val read by likedFlow.collectAsStateWithLifecycle(initialValue=StoryHeartRead(null,0L))
        read
    }
    val heartActions by vm.storyInteractions.actions.collectAsStateWithLifecycle()
    val heart=StoryInteractionPolicy.control(heartRead,heartActions[id],playingReady&&error.isBlank()&&!sending&&!deliveryBusy)
    fun toggleLike(){
        val item=s?:return
        if(!heart.enabled||item.authorId==me.userId)return
        if(heart.retry)vm.storyInteractions.retry(id)
        else if(vm.storyInteractions.toggle(item,me)==true)burst="♥"
    }
    fun sendReply(note:String){
        val item=s?:return
        if(note.isBlank()||sending||deliveryBusy||replyJob!=null||!item.allowReplies||!playingReady||error.isNotBlank())return
        if(!vm.storyDelivery.start(item,me,StoryDeliveryKind.REPLY,note,setOf(item.authorId),friendIds))notice="Reply unavailable."
    }
    fun react(emoji:String){
        val item=s?:return
        if(sending||deliveryBusy||reactionJob!=null||!playingReady||error.isNotBlank())return
        reactionsSheet=false
        if(!vm.storyDelivery.start(item,me,StoryDeliveryKind.REACTION,emoji,
                if(item.allowReplies)setOf(item.authorId)else emptySet(),friendIds))notice="Reaction unavailable."
    }
    fun external(copy:Boolean) {
        val item=s?:return
        if(item.audience!="public"||!item.allowShare){notice="This story cannot be shared outside its audience.";return}
        val link=storyLink(item.id)
        if(copy){clipboard.setText(AnnotatedString(link));notice="Link copied"}else context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,link),"Share story"))
        scope.launch{try{repo.recordShare(item,me.userId)}catch(e:CancellationException){throw e}catch(_:Exception){}}
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF131017))){
        if(!resolved){CircularProgressIndicator(Modifier.align(Alignment.Center),color=Color.White)}
        else if(s==null){Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){
            Text(if(metadataTimedOut)"Story is taking too long. Check your connection." else "Story expired or unavailable",color=Color.White)
            Button(onClick={retry++}){Text("Retry")}
            orderedAuthors.getOrNull(index)?.takeIf{it.isNotBlank()}?.let{author->TextButton(onClick={onOpenProfile(author)}){Text("Open profile")}}
            TextButton(onClick={scope.launch{notice=if(vm.socialRepo.submitReport("story",id,"Could not load story").isSuccess)"Report submitted" else "Could not submit report"}}){Text("Report a problem")}
            if(notice.isNotBlank())Text(notice,color=Color.White)
            TextButton(onClick={move(1)}){Text("Next")};TextButton(onClick=onClose){Text("Close")}
        }}
        else {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()){
                Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.Black)){
                    if(url.isNotBlank()){
                        if(player!=null)AndroidView(factory={ctx->PlayerView(ctx).apply{
                            useController=false;isClickable=false;isFocusable=false
                            resizeMode=if(s.fitMode=="cover")androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM else androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }},update={it.player=player},modifier=Modifier.fillMaxSize())
                        else key(id,retry) { AsyncImage(model=ImageRequest.Builder(context).data(url).diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build(),contentDescription="Story media",
                            contentScale=if(s.fitMode=="cover")ContentScale.Crop else ContentScale.Fit,onSuccess={if(error.isBlank())playingReady=true},onError={error="Photo could not be loaded";playingReady=false},modifier=Modifier.fillMaxSize()) }
                    }
                    StoryGestureLayer(id,Modifier.matchParentSize(),onHold={pressed=it},onGesture={gesture->
                        when(gesture){
                            StoryGesture.PREVIOUS->move(-1);StoryGesture.NEXT->move(1)
                            StoryGesture.PREVIOUS_AUTHOR->moveUser(-1);StoryGesture.NEXT_AUTHOR->moveUser(1)
                            StoryGesture.CLOSE->onClose()
                            StoryGesture.INSIGHTS->if(s.authorId==me.userId)insights=true
                            StoryGesture.HOLD->Unit
                        }
                    })
                    if(burst.isNotBlank())Text(burst,color=Color(0xFFFF6AA2),style=MaterialTheme.typography.displayLarge,modifier=Modifier.align(Alignment.Center))
                    if((!playingReady||buffering)&&error.isBlank())CircularProgressIndicator(Modifier.align(Alignment.Center),color=Color.White)
                    if(error.isNotBlank())Column(Modifier.align(Alignment.Center).background(Color.Black.copy(alpha=.8f),RoundedCornerShape(12.dp)).padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally){
                        Text(error,color=Color.White);Button(onClick={retry++}){Text("Retry")}
                        TextButton(onClick={scope.launch{notice=if(vm.socialRepo.submitReport("story",id,"Could not load story media").isSuccess)"Report submitted" else "Could not submit report"}}){Text("Report a problem")}
                    }
                    Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha=.68f),Color.Transparent))).padding(horizontal=12.dp,vertical=10.dp)){
                        StorySegments(orderedAuthors,orderedIds.size,index,progress)
                        Row(Modifier.padding(top=6.dp),verticalAlignment=Alignment.CenterVertically){
                            UserAvatar(s.authorName,s.authorAvatar,size=38.dp,modifier=Modifier.clickable{onOpenProfile(s.authorId)})
                            Column(Modifier.weight(1f).padding(start=8.dp).clickable{onOpenProfile(s.authorId)}){
                                Text(s.authorUsername.ifBlank{s.authorName},color=Color.White,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text(MediaUtils.formatRelativeTime(s.createdAt?.toDate()?.time?:0L)+(if(s.audience=="close_friends")" · Close friends" else ""),color=Color.White.copy(alpha=.8f),style=MaterialTheme.typography.labelSmall)
                            }
                            if(s.mediaType=="video")IconButton(onClick={muted=!muted}){Icon(if(muted)Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,if(muted)"Unmute" else "Mute",tint=Color.White)}
                            Box{IconButton(onClick={menu=true}){Icon(Icons.Filled.MoreVert,"Story options",tint=Color.White)};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                        if(s.authorId==me.userId){
                            DropdownMenuItem(text={Text("Delete story")},onClick={menu=false;confirmDelete=true})
                            DropdownMenuItem(text={Text("Save to private archive")},onClick={menu=false;scope.launch{try{repo.saveArchive(s.id);notice="Saved privately for 30 days"}catch(e:CancellationException){throw e}catch(_:Exception){notice="Could not save archive. Check capacity and retry."}}})
                            DropdownMenuItem(text={Text("Add to highlights")},onClick={menu=false;highlightPicker=true})
                            DropdownMenuItem(text={Text("Save to device")},onClick={menu=false;scope.launch{
                                try{check(Build.VERSION.SDK_INT>=29){"Save requires Android 10 or newer"};withContext(Dispatchers.IO){
                                    val fresh=StoryMediaClient.url(s.id)
                                    val isVideo=s.mediaType=="video";val collection=if(isVideo)MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                                    val values=ContentValues().apply{put(MediaStore.MediaColumns.DISPLAY_NAME,"ForYou_story_${s.id}."+if(isVideo)"mp4" else "jpg");put(MediaStore.MediaColumns.MIME_TYPE,if(isVideo)"video/mp4" else "image/jpeg");put(MediaStore.MediaColumns.IS_PENDING,1)}
                                    val target=context.contentResolver.insert(collection,values)?:error("Save failed")
                                    try{URL(fresh).openStream().use{input->context.contentResolver.openOutputStream(target)?.use{out->input.copyTo(out)}?:error("Save failed")};values.clear();values.put(MediaStore.MediaColumns.IS_PENDING,0);context.contentResolver.update(target,values,null,null)}
                                    catch(e:Exception){context.contentResolver.delete(target,null,null);throw e}
                                };notice="Story saved"}catch(e:CancellationException){throw e}catch(e:Exception){notice=e.message?:"Save failed"}
                            }})
                        }else DropdownMenuItem(text={Text("Mute stories from this user")},onClick={menu=false;scope.launch{try{repo.mute(me.userId,s.authorId,true);onClose()}catch(e:CancellationException){throw e}catch(_:Exception){notice="Could not mute"}}})
                        if(s.authorId!=me.userId)DropdownMenuItem(text={Text("Report story")},onClick={menu=false;scope.launch{notice=if(vm.socialRepo.submitReport("story",s.id,"Reported from story viewer").isSuccess)"Report submitted" else "Could not submit report"}})
                        if(s.allowShare&&s.audience=="public")DropdownMenuItem(text={Text("Copy link")},onClick={menu=false;external(true)})
                        if(s.authorId!=me.userId&&(s.allowReshare||me.userId in s.mentionedUserIds))DropdownMenuItem(text={Text("Add to your story")},onClick={menu=false;onRepost(s.id)})
                    }}
                            IconButton(onClick=onClose){Icon(Icons.Filled.Close,"Close story",tint=Color.White)}
                        }
                    }
                    s.interactiveSticker?.takeIf{StoryStickerPolicy.valid(it)}?.let{sticker->
                        StoryStickerCard(sticker,clock,Modifier.align(Alignment.BottomCenter).padding(horizontal=20.dp,vertical=if(s.repostStoryId.isNotBlank())56.dp else 26.dp),onClick={stickerSheet=true})
                    }
                    if(s.repostStoryId.isNotBlank())TextButton(onClick={onOpen(s.repostStoryId)},modifier=Modifier.align(Alignment.BottomStart).padding(8.dp)){Text("Open original story",color=Color.White)}
                }
                Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(2.dp)){
                    if(s.authorId==me.userId){
                        TextButton(onClick={insights=true},modifier=Modifier.weight(1f)){Text("${s.viewCount} viewers · ${s.shareCount} shares",color=Color.White)}
                    }else{
                        if(s.allowReplies||replyJob!=null)OutlinedTextField(replyJob?.note?:reply,{reply=it.take(1000)},enabled=replyJob==null&&!deliveryBusy,placeholder={Text("Send message",color=Color.White.copy(alpha=.65f),maxLines=1)},
                            modifier=Modifier.weight(1f).onFocusChanged{replyFocused=it.isFocused},singleLine=true,shape=RoundedCornerShape(22.dp),
                            colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White,focusedBorderColor=Color(0xFFFF6AA2),unfocusedBorderColor=Color.White.copy(alpha=.4f)),
                            trailingIcon={if(replyJob==null&&reply.isNotBlank())IconButton(onClick={sendReply(reply)},enabled=!sending&&!deliveryBusy&&playingReady&&error.isBlank()){Icon(Icons.AutoMirrored.Filled.Send,"Send private reply",tint=Color(0xFFFF6AA2))}})
                        else Text("Replies off",color=Color.LightGray,modifier=Modifier.weight(1f),fontSize=12.sp)
                        if(heart.retry){
                            IconButton(onClick={toggleLike()},enabled=heart.enabled,modifier=Modifier.size(44.dp)){
                                Icon(Icons.Filled.Refresh,"Retry story like sync",tint=Color.White)
                            }
                        }else Box(Modifier.size(44.dp).combinedClickable(enabled=heart.enabled,onClick={toggleLike()},onLongClick={if(reactionJob==null)reactionsSheet=true}),contentAlignment=Alignment.Center){
                            Icon(if(heart.liked)Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                if(heart.busy)"Updating story like" else if(heart.liked)"Unlike story" else "Like story",
                                tint=if(heart.liked)Color(0xFFFF6AA2)else Color.White,modifier=Modifier.size(27.dp))
                        }
                    }
                    if(s.allowReplies)IconButton(onClick={focusManager.clearFocus();commentsSheet=true},modifier=Modifier.size(44.dp)){Icon(Icons.Filled.ChatBubbleOutline,"Story comments",tint=Color.White,modifier=Modifier.size(25.dp))}
                    if(s.allowShare)IconButton(onClick={focusManager.clearFocus();shareSheet=true},modifier=Modifier.size(44.dp)){Icon(Icons.AutoMirrored.Filled.Send,"Send story",tint=Color.White,modifier=Modifier.size(25.dp))}
                }
                if(deliveryBusy)Text("Confirming delivery…",color=Color.White.copy(alpha=.8f),fontSize=12.sp,modifier=Modifier.padding(horizontal=14.dp))
                if(replyJob?.phase==StoryDeliveryPhase.RETRY){
                    Text("Reply delivery unconfirmed. Retry the same message; dismissing does not unsend it.",color=Color.White,fontSize=12.sp,modifier=Modifier.padding(horizontal=14.dp))
                    Row(Modifier.padding(horizontal=8.dp)){
                        TextButton(onClick={vm.storyDelivery.retry(s,me,StoryDeliveryKind.REPLY,friendIds)},enabled=!deliveryBusy){Text("Retry reply",color=Color.White)}
                        TextButton(onClick={vm.storyDelivery.dismiss(replyKey);reply="";focusManager.clearFocus()},enabled=!deliveryBusy){Text("Dismiss retry",color=Color.LightGray)}
                    }
                }
                if(reactionJob?.phase==StoryDeliveryPhase.RETRY){
                    Text(if(reactionJob.reactionSaved)"Reaction saved; DM delivery unconfirmed." else "Reaction not confirmed.",
                        color=Color.White,fontSize=12.sp,modifier=Modifier.padding(horizontal=14.dp))
                    Row(Modifier.padding(horizontal=8.dp)){
                        TextButton(onClick={vm.storyDelivery.retry(s,me,StoryDeliveryKind.REACTION,friendIds)},enabled=!deliveryBusy){Text("Retry reaction",color=Color.White)}
                        TextButton(onClick={vm.storyDelivery.dismiss(reactionKey)},enabled=!deliveryBusy){Text("Dismiss retry",color=Color.LightGray)}
                    }
                }
                if(notice.isNotBlank())Text(notice,color=Color.White.copy(alpha=.85f),fontSize=12.sp,modifier=Modifier.padding(start=14.dp,end=14.dp,bottom=6.dp))
            }
            if(reactionsSheet)ModalBottomSheet(onDismissRequest={reactionsSheet=false}){
                Text("React to story",style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(16.dp))
                Row(Modifier.fillMaxWidth().padding(bottom=20.dp),horizontalArrangement=Arrangement.SpaceEvenly){
                    listOf("❤️","🔥","😍","😂","👏","😮","😢").forEach{emoji->TextButton(onClick={react(emoji)},enabled=!sending&&!deliveryBusy&&reactionJob==null){Text(emoji,fontSize=22.sp)}}
                }
            }
            if(stickerSheet && s.interactiveSticker!=null)StoryStickerInteractionSheet(s,me,vm,repo,onDismiss={stickerSheet=false})
            if(commentsSheet)StoryCommentsSheet(s,me,vm,repo,onDismiss={commentsSheet=false},onProfile=onOpenProfile)
            if(highlightPicker)AlertDialog(onDismissRequest={highlightPicker=false},title={Text("Save to highlight album")},text={Column{Text("The story keeps its original audience.");OutlinedTextField(highlightName,{highlightName=it.take(40)},label={Text("Album name")})}},
                confirmButton={TextButton(enabled=highlightName.isNotBlank(),onClick={highlightPicker=false;sending=true;scope.launch{try{repo.saveHighlight(s,highlightName);notice="Saved to profile highlights"}catch(e:CancellationException){throw e}catch(_:Exception){notice="Could not save highlight. Retry."}finally{sending=false}}}){Text("Save")}},dismissButton={TextButton(onClick={highlightPicker=false}){Text("Cancel")}})
            if(confirmDelete) AlertDialog(onDismissRequest={confirmDelete=false},title={Text("Delete story?")},text={Text("This story and its shared previews will become unavailable. Any saved archive or highlight copy is managed separately.")},confirmButton={TextButton(onClick={confirmDelete=false;scope.launch{try{try{StoryMediaClient.delete(s.id)}catch(e:CancellationException){throw e}catch(_:Exception){};repo.delete(s.id);onClose()}catch(e:CancellationException){throw e}catch(_:Exception){notice="Delete failed"}}}){Text("Delete")}},dismissButton={TextButton(onClick={confirmDelete=false}){Text("Cancel")}})
            if(shareSheet)StoryShareSheet(s,me,vm,onDismiss={shareSheet=false},onExternal={external(false)},onCopy={external(true)})
            if(insights)StoryInsights(s,repo){insights=false}
        }
    }
}

@Composable
@kotlin.OptIn(ExperimentalMaterial3Api::class)
private fun StoryCommentsSheet(story:StoryV2,me:UserProfile,vm:MainViewModel,repo:StoryV2Repository,onDismiss:()->Unit,onProfile:(String)->Unit){
    val scope=rememberCoroutineScope()
    val directory by vm.directoryState.collectAsStateWithLifecycle()
    val blocked by vm.blockedUsersState.collectAsStateWithLifecycle()
    val hidden=blocked.map{it.blockedUid}.toSet()
    var comments by remember(story.id){mutableStateOf<List<StoryV2Comment>?>(null)}
    var loadError by remember(story.id){mutableStateOf(false)}
    var retry by remember(story.id){mutableIntStateOf(0)}
    var draft by rememberSaveable(story.id){mutableStateOf("")}
    var commentId by rememberSaveable(story.id){mutableStateOf(UUID.randomUUID().toString())}
    var busy by remember(story.id){mutableStateOf(false)}
    var message by remember(story.id){mutableStateOf("")}
    LaunchedEffect(story.id,retry){
        comments=null;loadError=false
        try{repo.observeComments(story.id).collect{comments=it}}
        catch(e:CancellationException){throw e}catch(_:Exception){comments=null;loadError=true}
    }
    ModalBottomSheet(onDismissRequest={if(!busy)onDismiss()}){
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp).imePadding().padding(bottom=14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Story comments",style=MaterialTheme.typography.titleLarge)
            Text("Visible to people who can view this story. For a private reply, use Send message.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            when{
                loadError->{Text("Comments unavailable. Check your connection.");TextButton(onClick={retry++}){Text("Retry")}}
                comments==null->CircularProgressIndicator(Modifier.size(28.dp))
                comments.orEmpty().none{it.authorId !in hidden}->Text("No comments yet",Modifier.padding(vertical=20.dp))
                else->LazyColumn(Modifier.fillMaxWidth().heightIn(max=300.dp)){
                    items(comments.orEmpty().filter{it.authorId !in hidden},key={it.id}){comment->
                        val entry=directory.firstOrNull{it.userId==comment.authorId}
                        val name=if(comment.authorId==me.userId)me.fullName else entry?.fullName?.ifBlank{entry?.username.orEmpty()}?:"For You user"
                        Row(Modifier.fillMaxWidth().padding(vertical=9.dp),verticalAlignment=Alignment.Top){
                            UserAvatar(name,if(comment.authorId==me.userId)me.photoUrl else entry?.photoUrl.orEmpty(),size=34.dp,modifier=Modifier.clickable{onProfile(comment.authorId)})
                            Column(Modifier.weight(1f).padding(start=9.dp)){
                                Text(name,fontWeight=FontWeight.SemiBold,modifier=Modifier.clickable{onProfile(comment.authorId)})
                                Text(comment.text)
                                Text(MediaUtils.formatRelativeTime(comment.createdAt?.toDate()?.time?:0L),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if(comment.authorId==me.userId||story.authorId==me.userId)IconButton(onClick={
                                busy=true;scope.launch{try{repo.deleteComment(story.id,comment.id)}catch(e:CancellationException){throw e}catch(_:Exception){message="Could not delete comment"}finally{busy=false}}
                            },enabled=!busy){Icon(Icons.Filled.DeleteOutline,"Delete comment")}
                        }
                    }
                }
            }
            if(message.isNotBlank())Text(message,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            OutlinedTextField(draft,{draft=it.take(500);commentId=UUID.randomUUID().toString()},enabled=!busy,
                placeholder={Text("Add a comment…")},modifier=Modifier.fillMaxWidth(),maxLines=3,
                trailingIcon={IconButton(onClick={
                    busy=true;message=""
                    scope.launch{try{repo.addComment(story,me,draft,commentId);draft="";commentId=UUID.randomUUID().toString()}
                        catch(e:CancellationException){throw e}catch(_:Exception){message="Comment could not be sent. Try again."}finally{busy=false}}
                },enabled=!busy&&draft.isNotBlank()&&!loadError&&comments!=null&&story.isActive()){Icon(Icons.AutoMirrored.Filled.Send,"Post comment")}})
        }
    }
}

@Composable
@kotlin.OptIn(ExperimentalMaterial3Api::class)
private fun StoryInsights(story:StoryV2,repo:StoryV2Repository,onDismiss:()->Unit){
    val flow=remember(story.id){repo.observeViews(story.id)}
    val views by flow.collectAsStateWithLifecycle(initialValue=emptyList())
    ModalBottomSheet(onDismissRequest=onDismiss){
        Text("${story.viewCount} viewers",style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(16.dp))
        if(views.isEmpty())Text("No views yet",Modifier.padding(16.dp))
        LazyColumn(Modifier.heightIn(max=380.dp)){items(views,key={it.id}){v->Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically){UserAvatar(v.viewerName,v.viewerAvatar,size=38.dp);Column(Modifier.weight(1f).padding(start=8.dp)){Text(v.viewerName);Text(MediaUtils.formatRelativeTime(v.viewedAt?.toDate()?.time?:0L))};Text(listOf(if(v.liked)"♥" else "",v.reaction).filter{it.isNotBlank()}.joinToString(" "))}}}
    }
}

@Composable
@kotlin.OptIn(ExperimentalMaterial3Api::class)
private fun StoryShareSheet(story:StoryV2,me:UserProfile,vm:MainViewModel,onDismiss:()->Unit,onExternal:()->Unit,onCopy:()->Unit){
    val chats by vm.chatsState.collectAsStateWithLifecycle();val directory by vm.directoryState.collectAsStateWithLifecycle()
    val friends by vm.feedFriendIdsState.collectAsStateWithLifecycle()
    val following by vm.followingIdsState.collectAsStateWithLifecycle()
    val followers by vm.followerIdsState.collectAsStateWithLifecycle()
    val recent=chats.flatMap{it.participantUids}.filter{it!=me.userId}.toSet()
    val blocked by vm.blockedUsersState.collectAsStateWithLifecycle();val hidden=blocked.map{it.blockedUid}.toSet()
    val jobs by vm.storyDelivery.jobs.collectAsStateWithLifecycle()
    val key=StoryDeliveryKey(story.id,StoryDeliveryKind.SHARE)
    val job=jobs[key]
    val busy=job?.phase==StoryDeliveryPhase.RUNNING
    var query by remember{mutableStateOf("")}
    var note by rememberSaveable(story.id){mutableStateOf("")}
    var selected by remember(story.id){mutableStateOf(emptySet<String>())}
    var result by remember{mutableStateOf("")}
    val chosen=job?.targets?.map{it.uid}?.toSet()?:selected
    val people=directory.filter{it.userId in (friends+recent+following.orEmpty()+followers.orEmpty())&&it.userId!=me.userId&&it.userId !in hidden&&(it.fullName.contains(query,true)||it.username.contains(query,true))}
    fun toggle(uid:String,checked:Boolean){
        if(job!=null)return
        if(!checked)selected=selected-uid
        else if(selected.size<StoryDeliveryPolicy.MAX_RECIPIENTS)selected=selected+uid
    }
    ModalBottomSheet(onDismissRequest=onDismiss){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Send in chat",style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(query,{query=it},placeholder={Text("Search friends and recent chats")},modifier=Modifier.fillMaxWidth())
            if(job==null)Text("Select up to ${StoryDeliveryPolicy.MAX_RECIPIENTS} people",style=MaterialTheme.typography.bodySmall)
            LazyColumn(Modifier.heightIn(max=260.dp)){
                items(people,key={it.userId}){u->
                    val editable=job==null&&(u.userId in selected||selected.size<StoryDeliveryPolicy.MAX_RECIPIENTS)
                    Row(Modifier.fillMaxWidth().clickable(enabled=editable){toggle(u.userId,u.userId !in chosen)},verticalAlignment=Alignment.CenterVertically){
                        Checkbox(u.userId in chosen,{toggle(u.userId,it)},enabled=editable)
                        UserAvatar(u.fullName,u.photoUrl,size=34.dp)
                        Text(u.fullName,Modifier.weight(1f).padding(start=8.dp))
                        if(u.userId in job?.confirmed.orEmpty())Icon(Icons.Filled.Check,"Sent",tint=MaterialTheme.colorScheme.primary)
                    }
                }
            }
            OutlinedTextField(job?.note?:note,{note=it.take(StoryDeliveryPolicy.MAX_NOTE)},enabled=job==null,placeholder={Text("Optional note")},modifier=Modifier.fillMaxWidth())
            when{
                job==null->Button(onClick={
                    if(!vm.storyDelivery.start(story,me,StoryDeliveryKind.SHARE,note,selected-hidden,friends))result="Story or recipients unavailable."
                    else result=""
                },enabled=(selected-hidden).isNotEmpty()&&story.allowShare&&story.isActive(),modifier=Modifier.fillMaxWidth()){Text("Send to ${(selected-hidden).size}")}
                job.phase==StoryDeliveryPhase.RUNNING->Text("Confirming ${job.confirmed.size} of ${job.targets.size}… You can close this sheet.")
                job.phase==StoryDeliveryPhase.RETRY->{
                    Text("Sent to ${job.confirmed.size} · ${StoryDeliveryPolicy.pending(job).size} unconfirmed or unavailable")
                    Button(onClick={vm.storyDelivery.retry(story,me,StoryDeliveryKind.SHARE,friends)},modifier=Modifier.fillMaxWidth()){
                        Text("Retry ${StoryDeliveryPolicy.pending(job).size}")
                    }
                    TextButton(onClick={vm.storyDelivery.dismiss(key);selected=emptySet();note=""}){Text("Dismiss retry (does not unsend)")}
                }
                else->{
                    Text("Sent to ${job.confirmed.size}")
                    TextButton(onClick={vm.storyDelivery.dismiss(key);selected=emptySet();note=""}){Text("New share")}
                }
            }
            if(story.audience=="public"&&story.allowShare&&!busy){Row{TextButton(onClick=onCopy){Text("Copy link")};TextButton(onClick=onExternal){Text("Share outside")}}}
            if(result.isNotBlank())Text(result)
        }
    }
}

@Composable
fun StoryChatCard(share:StoryShare,repo:StoryV2Repository,onOpen:(String)->Unit,color:Color){
    val ctx=LocalContext.current
    var retry by remember(share.storyId){mutableIntStateOf(0)}
    var story by remember(share.storyId,retry){mutableStateOf<StoryV2?>(null)}
    var resolved by remember(share.storyId,retry){mutableStateOf(false)}
    var clock by remember{mutableLongStateOf(System.currentTimeMillis())}
    var url by remember(share.storyId,retry){mutableStateOf("")}
    LaunchedEffect(Unit){while(true){delay(1000);clock=System.currentTimeMillis()}}
    val expired=(share.storyExpiresAt?.toDate()?.time?:0L)<=clock
    LaunchedEffect(share.storyId,retry,expired){
        if(!expired)repo.observeViewerStory(share.storyId).collect{story=it;resolved=true}
    }
    LaunchedEffect(share.storyId,retry,resolved,expired){
        if(!resolved&&!expired){delay(12_000L);resolved=true}
    }
    val item=story?.takeIf{!expired&&it.isActive(clock)}
    LaunchedEffect(item?.id,retry){url="";if(item!=null)try{url=StoryMediaClient.url(item.id,true)}catch(e:CancellationException){throw e}catch(_:Exception){}}
    if(expired)Text("Story expired",color=color)
    else if(!resolved)Text("Checking story…",color=color)
    else if(item==null)Column{
        Text("Story unavailable",color=color)
        TextButton(onClick={retry++}){Text("Retry",color=color)}
    }
    else Column(Modifier.fillMaxWidth().clickable{onOpen(item.id)},verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){UserAvatar(item.authorName,item.authorAvatar,size=30.dp);Text(item.authorName,Modifier.padding(start=6.dp),color=color)}
        if(url.isNotBlank())AsyncImage(model=ImageRequest.Builder(ctx).data(url).diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build(),contentDescription="Story preview",modifier=Modifier.height(116.dp).fillMaxWidth(),contentScale=ContentScale.Fit)
        Text(if(item.mediaType=="video")"▶ Open video story" else "Open story",color=color)
    }
}

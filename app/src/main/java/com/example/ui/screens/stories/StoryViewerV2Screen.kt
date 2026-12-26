package com.example.ui.screens.stories

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.content.ContentValues
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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

private fun storyLink(id:String)="https://for-you-f6027.web.app/story/"+id

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
fun StoryViewerV2Screen(ids: List<String>, initialIndex:Int, me:UserProfile, vm:MainViewModel, repo:StoryV2Repository,
    onClose:()->Unit,onOpen:(String)->Unit,onRepost:(String)->Unit,authors:List<String> = emptyList(),onOpenProfile:(String)->Unit = {},initialShare:Boolean=false) {
    if(ids.isEmpty()){LaunchedEffect(Unit){onClose()};return}
    var index by rememberSaveable(ids){mutableIntStateOf(initialIndex.coerceIn(0,ids.lastIndex))}
    val id=ids[index]
    val context=LocalContext.current;val scope=rememberCoroutineScope();val clipboard=LocalClipboardManager.current
    val flow=remember(id){repo.observeStory(id)}
    var resolved by remember(id){mutableStateOf(false)};var current by remember(id){mutableStateOf<StoryV2?>(null)}
    var url by remember(id){mutableStateOf("")};var error by remember(id){mutableStateOf("")};var retry by remember(id){mutableIntStateOf(0)}
    var clock by remember{mutableLongStateOf(System.currentTimeMillis())};var progress by rememberSaveable(id){mutableFloatStateOf(0f)}
    var pressed by remember{mutableStateOf(false)};var muted by rememberSaveable{mutableStateOf(true)}
    var shareSheet by remember{mutableStateOf(initialShare)};var insights by remember{mutableStateOf(false)};var menu by remember{mutableStateOf(false)};var confirmDelete by remember{mutableStateOf(false)}
    var burst by remember(id){mutableStateOf("")}
    LaunchedEffect(burst){if(burst.isNotBlank()){delay(850);burst=""}}
    var reply by rememberSaveable(id){mutableStateOf("")};var notice by remember{mutableStateOf("")};var sending by remember{mutableStateOf(false)}
    var playingReady by remember(id){mutableStateOf(false)}
    var foreground by remember{mutableStateOf(true)}
    val owner=LocalLifecycleOwner.current
    DisposableEffect(owner){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP)foreground=false else if(event==Lifecycle.Event.ON_START)foreground=true}
        owner.lifecycle.addObserver(observer);onDispose{owner.lifecycle.removeObserver(observer)}
    }
    fun move(delta:Int){val target=index+delta;if(target<0)progress=0f else if(target>ids.lastIndex)onClose() else index=target}
    fun moveUser(delta:Int){
        if(authors.size!=ids.size){move(delta);return}
        val target=if(delta>0)(index+1..ids.lastIndex).firstOrNull{authors[it]!=authors[index]}
        else (index-1 downTo 0).firstOrNull{authors[it]!=authors[index]}?.let{prev->authors.indexOf(authors[prev])}
        if(target!=null)index=target else if(delta>0)onClose()
    }
    androidx.activity.compose.BackHandler{if(shareSheet)shareSheet=false else if(insights)insights=false else onClose()}
    LaunchedEffect(id,retry){resolved=false;current=repo.getStory(id);resolved=true
        flow.collect{snapshot->current=snapshot}
    }
    LaunchedEffect(Unit){while(true){delay(1000);clock=System.currentTimeMillis()}}
    val s=current?.takeIf{it.id==id&&it.isActive(clock)}
    LaunchedEffect(s?.id,retry){
        url="";error="";playingReady=false
        if(s!=null){try{url=StoryMediaClient.url(s.id)}catch(e:CancellationException){throw e}catch(e:Exception){error="Could not load media. Tap retry."}}
    }
    val player=remember(id,url,s?.mediaType) { if(s?.mediaType=="video"&&url.isNotBlank()) ExoPlayer.Builder(context).build().apply{setMediaItem(MediaItem.fromUri(url));prepare()}else null }
    DisposableEffect(player){
        val listener=object:Player.Listener{
            override fun onPlayerError(failure:PlaybackException){error="Video could not be loaded. Retry.";playingReady=false}
        }
        player?.addListener(listener)
        onDispose{player?.removeListener(listener);player?.release()}
    }
    val paused=pressed||shareSheet||insights||menu||confirmDelete||reply.isNotBlank()||!foreground||sending||error.isNotBlank()
    LaunchedEffect(player,paused,muted){player?.volume=if(muted)0f else 1f;player?.playWhenReady=!paused}
    LaunchedEffect(player){
        val resume=progress;var restored=false
        if(player!=null)while(true){delay(70);if(player.playbackState==Player.STATE_READY){
                if(!restored){restored=true;if(resume>0f&&player.duration>0)player.seekTo((player.duration*resume).toLong())}
                playingReady=true
            }
            if(restored&&player.duration>0)progress=(player.currentPosition.toFloat()/player.duration).coerceIn(0f,1f)
            if(player.playbackState==Player.STATE_ENDED){move(1);break}
            if(player.playerError!=null){error="Video playback failed. Retry.";break}
        }
    }
    LaunchedEffect(id,playingReady,s?.mediaType,paused){
        if(playingReady&&s!=null&&s.mediaType!="video"&&!paused)while(progress<1f){delay(50);progress=(progress+.01f).coerceAtMost(1f)}
        if(playingReady&&s!=null&&s.mediaType!="video"&&progress>=1f)move(1)
    }
    LaunchedEffect(s?.id,playingReady){if(s!=null&&playingReady)try{repo.recordView(s,me)}catch(e:CancellationException){throw e}catch(_:Exception){notice="View will not be counted until connected."}}
    val friendships by vm.friendshipsState.collectAsStateWithLifecycle()
    val friendIds=vm.friendUidsFrom(friendships)
    fun sendReply(note:String) {
        val item=s?:return;if(note.isBlank()||sending||!item.allowReplies)return
        sending=true;scope.launch{try{vm.chatRepo.sendStory(item.authorId,item,note,true,item.authorId in friendIds).getOrThrow();reply="";notice="Reply sent"}catch(e:CancellationException){throw e}catch(_:Exception){notice="Reply could not be sent"}finally{sending=false}}
    }
    fun external(copy:Boolean) {
        val item=s?:return
        if(item.audience!="public"||!item.allowShare){notice="This story cannot be shared outside its audience.";return}
        val link=storyLink(item.id)
        if(copy){clipboard.setText(AnnotatedString(link));notice="Link copied"}else context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,link),"Share story"))
        scope.launch{try{repo.recordShare(item,me.userId)}catch(e:CancellationException){throw e}catch(_:Exception){}}
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF171512))){
        if(!resolved){CircularProgressIndicator(Modifier.align(Alignment.Center),color=Color.White)}
        else if(s==null){Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){
            Text("Story expired or unavailable",color=Color.White)
            Button(onClick={retry++}){Text("Retry")}
            authors.getOrNull(index)?.takeIf{it.isNotBlank()}?.let{author->TextButton(onClick={onOpenProfile(author)}){Text("Open profile")}}
            TextButton(onClick={scope.launch{notice=if(vm.socialRepo.submitReport("story",id,"Could not load story").isSuccess)"Report submitted" else "Could not submit report"}}){Text("Report a problem")}
            if(notice.isNotBlank())Text(notice,color=Color.White)
            TextButton(onClick={move(1)}){Text("Next")};TextButton(onClick=onClose){Text("Close")}
        }}
        else {
            Box(Modifier.fillMaxSize().pointerInput(id){var totalX=0f;var totalY=0f
            detectDragGestures(onDragStart={totalX=0f;totalY=0f;pressed=true},onDragEnd={pressed=false
                if(kotlin.math.abs(totalX)>kotlin.math.abs(totalY)&&kotlin.math.abs(totalX)>80)moveUser(if(totalX<0)1 else -1)
                else if(totalY>90)onClose() else if(totalY< -90&&s.authorId==me.userId)insights=true
            },onDragCancel={pressed=false}){change,drag->change.consume();totalX+=drag.x;totalY+=drag.y}}.pointerInput(id){detectTapGestures(onPress={pressed=true;tryAwaitRelease();pressed=false},onTap={if(it.x<size.width/2)move(-1)else move(1)})}){
                if(url.isNotBlank()){
                    if(player!=null)AndroidView(factory={ctx->PlayerView(ctx).apply{useController=false;resizeMode=androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT}},update={it.player=player},modifier=Modifier.fillMaxSize())
                    else AsyncImage(model=ImageRequest.Builder(context).data(url).diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build(),contentDescription="Story media",contentScale=ContentScale.Fit,onSuccess={playingReady=true},onError={error="Photo could not be loaded"},modifier=Modifier.fillMaxSize())
                }
                if(burst.isNotBlank()) Text(burst,style=MaterialTheme.typography.displayLarge,modifier=Modifier.align(Alignment.Center))
                if(!playingReady&&error.isBlank())CircularProgressIndicator(Modifier.align(Alignment.Center),color=Color.White)
                if(error.isNotBlank())Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){Text(error,color=Color.White);Button(onClick={retry++}){Text("Retry")};TextButton(onClick={scope.launch{notice=if(vm.socialRepo.submitReport("story",id,"Could not load story media").isSuccess)"Report submitted" else "Could not submit report"}}){Text("Report a problem")}}
            }
            Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth().background(Color.Black.copy(alpha=.36f)).padding(10.dp)){
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(3.dp)){ids.forEachIndexed{i,_->if(ids.size<=40)LinearProgressIndicator(progress={if(i<index)1f else if(i==index)progress else 0f},modifier=Modifier.weight(1f).height(3.dp),color=Color.White,trackColor=Color.White.copy(alpha=.3f))}}
                Row(verticalAlignment=Alignment.CenterVertically){
                    UserAvatar(s.authorName,s.authorAvatar,size=36.dp,modifier=Modifier.clickable{onOpenProfile(s.authorId)});Column(Modifier.weight(1f).padding(start=8.dp).clickable{onOpenProfile(s.authorId)}){Text(s.authorName,color=Color.White);Text(MediaUtils.formatRelativeTime(s.createdAt?.toDate()?.time?:0L),color=Color.LightGray,style=MaterialTheme.typography.labelSmall)}
                    if(s.mediaType=="video")TextButton(onClick={muted=!muted}){Text(if(muted)"Sound off" else "Sound on",color=Color.White)}
                    Box{TextButton(onClick={menu=true}){Text("•••",color=Color.White)};DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                        if(s.authorId==me.userId){
                            DropdownMenuItem(text={Text("Delete story")},onClick={menu=false;confirmDelete=true})
                            DropdownMenuItem(text={Text("Add to highlights")},onClick={menu=false;scope.launch{try{repo.saveHighlight(s);notice="Saved to profile highlights"}catch(e:CancellationException){throw e}catch(_:Exception){notice="Could not save highlight. Retry."}}})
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
                    TextButton(onClick=onClose){Text("×",color=Color.White)}
                }
            }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().background(Color.Black.copy(alpha=.5f)).padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                if(s.repostStoryId.isNotBlank())TextButton(onClick={onOpen(s.repostStoryId)}){Text("Open original story",color=Color.White)}
                if(s.authorId==me.userId)Button(onClick={insights=true},modifier=Modifier.fillMaxWidth()){Text("${s.viewCount} viewers · ${s.shareCount} unique sharers")}
                else {
                    if(s.allowReplies) Row(verticalAlignment=Alignment.CenterVertically){OutlinedTextField(reply,{reply=it.take(1000)},placeholder={Text("Reply privately…",color=Color.LightGray)},modifier=Modifier.weight(1f),singleLine=true,colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White,unfocusedTextColor=Color.White));TextButton(onClick={sendReply(reply)},enabled=!sending&&reply.isNotBlank()){Text("Send",color=Color.White)}}
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){listOf("❤️","🔥","😍","😂","👏").forEach{emoji->TextButton(onClick={scope.launch{try{repo.react(s,me,emoji);burst=emoji;notice="Reaction sent";try{if(s.allowReplies)vm.chatRepo.sendStory(s.authorId,s,emoji,true,s.authorId in friendIds)}catch(e:CancellationException){throw e}catch(_:Exception){}}catch(e:CancellationException){throw e}catch(_:Exception){notice="Reaction failed"}}}){Text(emoji)}}}
                }
                if(s.allowShare)OutlinedButton(onClick={shareSheet=true},modifier=Modifier.fillMaxWidth()){Text("Share story",color=Color.White)}
                if(notice.isNotBlank())Text(notice,color=Color.White)
            }
            if(confirmDelete) AlertDialog(onDismissRequest={confirmDelete=false},title={Text("Delete story?")},text={Text("This story and its shared previews will become unavailable.")},confirmButton={TextButton(onClick={confirmDelete=false;scope.launch{try{try{StoryMediaClient.delete(s.id)}catch(e:CancellationException){throw e}catch(_:Exception){};repo.delete(s.id);onClose()}catch(e:CancellationException){throw e}catch(_:Exception){notice="Delete failed"}}}){Text("Delete")}},dismissButton={TextButton(onClick={confirmDelete=false}){Text("Cancel")}})
            if(shareSheet)StoryShareSheet(s,me,vm,repo,onDismiss={shareSheet=false},onExternal={external(false)},onCopy={external(true)})
            if(insights)StoryInsights(s,repo){insights=false}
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
        LazyColumn(Modifier.heightIn(max=380.dp)){items(views,key={it.id}){v->Row(Modifier.fillMaxWidth().padding(12.dp),verticalAlignment=Alignment.CenterVertically){UserAvatar(v.viewerName,v.viewerAvatar,size=38.dp);Column(Modifier.weight(1f).padding(start=8.dp)){Text(v.viewerName);Text(MediaUtils.formatRelativeTime(v.viewedAt?.toDate()?.time?:0L))};Text(v.reaction)}}}
    }
}

@Composable
@kotlin.OptIn(ExperimentalMaterial3Api::class)
private fun StoryShareSheet(story:StoryV2,me:UserProfile,vm:MainViewModel,repo:StoryV2Repository,onDismiss:()->Unit,onExternal:()->Unit,onCopy:()->Unit){
    val chats by vm.chatsState.collectAsStateWithLifecycle();val friendships by vm.friendshipsState.collectAsStateWithLifecycle();val directory by vm.directoryState.collectAsStateWithLifecycle()
    val friends=vm.friendUidsFrom(friendships);val recent=chats.flatMap{it.participantUids}.filter{it!=me.userId}.toSet()
    val blocked by vm.blockedUsersState.collectAsStateWithLifecycle();val hidden=blocked.map{it.blockedUid}.toSet()
    var query by remember{mutableStateOf("")};var note by remember{mutableStateOf("")};var selected by remember{mutableStateOf(emptySet<String>())};var busy by remember{mutableStateOf(false)};var result by remember{mutableStateOf("")};val scope=rememberCoroutineScope()
    val people=directory.filter{it.userId in (friends+recent)&&it.userId !in hidden&&(it.fullName.contains(query,true)||it.username.contains(query,true))}
    ModalBottomSheet(onDismissRequest={if(!busy)onDismiss()}){
        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("Send in chat",style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(query,{query=it},placeholder={Text("Search friends and recent chats")},modifier=Modifier.fillMaxWidth())
            LazyColumn(Modifier.heightIn(max=260.dp)){items(people,key={it.userId}){u->Row(Modifier.fillMaxWidth().clickable(enabled=!busy){selected=if(u.userId in selected)selected-u.userId else selected+u.userId},verticalAlignment=Alignment.CenterVertically){Checkbox(u.userId in selected,{checked->selected=if(checked)selected+u.userId else selected-u.userId},enabled=!busy);UserAvatar(u.fullName,u.photoUrl,size=34.dp);Text(u.fullName,Modifier.padding(start=8.dp))}}}
            OutlinedTextField(note,{note=it.take(2000)},placeholder={Text("Optional note")},modifier=Modifier.fillMaxWidth())
            Button(onClick={busy=true;scope.launch{val failed=mutableSetOf<String>();var sent=0
                try{selected.forEach{uid->if(vm.chatRepo.sendStory(uid,story,note,false,uid in friends).isSuccess)sent++ else failed.add(uid)};if(sent>0)try{repo.recordShare(story,me.userId)}catch(e:CancellationException){throw e}catch(_:Exception){};selected=failed;result="Sent to $sent · ${failed.size} unavailable or not authorized"}finally{busy=false}
            }},enabled=selected.isNotEmpty()&&!busy,modifier=Modifier.fillMaxWidth()){Text(if(busy)"Sending…" else "Send to ${selected.size}")}
            if(story.audience=="public"){Row{TextButton(onClick=onCopy){Text("Copy link")};TextButton(onClick=onExternal){Text("Share outside")}}}
            if(result.isNotBlank())Text(result)
        }
    }
}

@Composable
fun StoryChatCard(share:StoryShare,repo:StoryV2Repository,onOpen:(String)->Unit,color:Color){
    val ctx=LocalContext.current;val flow=remember(share.storyId){repo.observeStory(share.storyId)}
    val story by flow.collectAsStateWithLifecycle(initialValue=null)
    var clock by remember{mutableLongStateOf(System.currentTimeMillis())};var url by remember(share.storyId){mutableStateOf("")}
    LaunchedEffect(Unit){while(true){delay(1000);clock=System.currentTimeMillis()}}
    val item=story?.takeIf{it.isActive(clock)}
    LaunchedEffect(item?.id){url="";if(item!=null)try{url=StoryMediaClient.url(item.id,true)}catch(e:CancellationException){throw e}catch(_:Exception){}}
    if((share.storyExpiresAt?.toDate()?.time?:0L)<=clock)Text("Story expired",color=color)
    else if(item==null)Text("Story unavailable",color=color)
    else Column(Modifier.fillMaxWidth().clickable{onOpen(item.id)},verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){UserAvatar(item.authorName,item.authorAvatar,size=30.dp);Text(item.authorName,Modifier.padding(start=6.dp),color=color)}
        if(url.isNotBlank())AsyncImage(model=ImageRequest.Builder(ctx).data(url).diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build(),contentDescription="Story preview",modifier=Modifier.height(116.dp).fillMaxWidth(),contentScale=ContentScale.Fit)
        Text(if(item.mediaType=="video")"▶ Open video story" else "Open story",color=color)
    }
}

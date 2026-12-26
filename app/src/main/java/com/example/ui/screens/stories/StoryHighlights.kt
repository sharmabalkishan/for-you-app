package com.example.ui.screens.stories

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.compose.BackHandler
import com.example.data.model.StoryArchiveEntry
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.core.StoryMediaClient
import com.example.data.model.StoryHighlight
import com.example.data.repository.StoryV2Repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

@Composable
fun StoryHighlightsRow(repo:StoryV2Repository,uid:String,author:String,isFriend:Boolean,isFollowing:Boolean=false) {
    val flow=remember(uid,author,isFriend,isFollowing){repo.observeHighlights(uid,author,isFriend,isFollowing)}
    val stories by flow.collectAsStateWithLifecycle(initialValue=emptyList())
    var opened by remember(author){mutableStateOf<String?>(null)}
    val albums=stories.groupBy{it.album.ifBlank{"Highlights"}}
    if(stories.isNotEmpty())Column(Modifier.fillMaxWidth().padding(vertical=8.dp)){
        Text("Highlights",style=MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement=Arrangement.spacedBy(12.dp)){items(albums.entries.sortedBy{it.key},key={it.key}){(name,group)->
            val item=group.maxByOrNull{it.createdAt?.seconds?:0} ?: return@items
            var url by remember(item.id){mutableStateOf("")}
            LaunchedEffect(item.id){try{url=StoryMediaClient.highlightUrl(item.id,true)}catch(e:CancellationException){throw e}catch(_:Exception){}}
            Column(Modifier.width(88.dp).clickable{opened=name},horizontalAlignment=Alignment.CenterHorizontally){
                Box(Modifier.size(72.dp).clip(CircleShape).background(Color(0xFFE0DACF)),contentAlignment=Alignment.Center){
                    if(url.isNotBlank())HighlightImage(url,Modifier.fillMaxSize(),ContentScale.Crop)
                    else Text(if(item.mediaType=="video")"Video" else "Story")
                }
                Text(name,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                Text("${group.size} stories",style=MaterialTheme.typography.labelSmall)
            }
        }}
    }
    val activeAlbum=opened
    if(activeAlbum!=null){
        val entries=albums[activeAlbum].orEmpty().sortedBy{it.createdAt?.seconds?:0}
        if(entries.isNotEmpty())HighlightViewer(entries.map{it.id},activeAlbum,uid,repo){opened=null}
        else LaunchedEffect(activeAlbum){opened=null}
    }
}

@Composable private fun HighlightImage(url:String,modifier:Modifier,scale:ContentScale,onReady:()->Unit={},onFailure:()->Unit={}){
    AsyncImage(model=ImageRequest.Builder(LocalContext.current).data(url).diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build(),contentDescription="Story highlight",modifier=modifier,contentScale=scale,onSuccess={onReady()},onError={onFailure()})
}
@Composable private fun PauseSavedStoryOnBackground(player:ExoPlayer?){
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    DisposableEffect(player,lifecycle){
        val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_PAUSE||event==Lifecycle.Event.ON_STOP)player?.pause()}
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer)}
    }
}

@OptIn(UnstableApi::class)
@Composable private fun HighlightViewer(ids:List<String>,album:String,uid:String,repo:StoryV2Repository,onClose:()->Unit){
    var index by remember(album){mutableIntStateOf(0)}
    val id=ids[index.coerceIn(0,ids.lastIndex)]
    var rename by remember(id){mutableStateOf(false)}
    var name by remember(id){mutableStateOf(album)}
    val flow=remember(id){repo.observeHighlight(id)};val highlight by flow.collectAsStateWithLifecycle(initialValue=null)
    val item=highlight?.takeIf{it.state=="active"}
    var url by remember(id){mutableStateOf("")};var error by remember(id){mutableStateOf(false)};var confirm by remember(id){mutableStateOf(false)}
    var ready by remember(id){mutableStateOf(false)};var held by remember(id){mutableStateOf(false)};var mediaRetry by remember(id){mutableIntStateOf(0)}
    var progress by remember(id){mutableFloatStateOf(0f)}
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    LaunchedEffect(item?.id,mediaRetry){url="";error=false;ready=false;progress=0f;if(item!=null)try{url=StoryMediaClient.highlightUrl(item.id)}catch(e:CancellationException){throw e}catch(_:Exception){error=true}}
    val player=remember(url,item?.mediaType){if(url.isNotBlank()&&item?.mediaType=="video")ExoPlayer.Builder(context).build().apply{setMediaItem(MediaItem.fromUri(url));prepare();playWhenReady=true}else null}
    DisposableEffect(player){onDispose{player?.release()}}
    PauseSavedStoryOnBackground(player)
    val foreground by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val advance by rememberUpdatedState<()->Unit>({if(index<ids.lastIndex)index++ else onClose()})
    val blocked=rename||confirm||held||foreground!=Lifecycle.State.RESUMED
    LaunchedEffect(ready,blocked,id,error){
        if(!ready||blocked||error)return@LaunchedEffect
        while(progress<1f){delay(100);progress=(progress+.02f).coerceAtMost(1f)}
        advance()
    }
    LaunchedEffect(player,blocked){if(blocked)player?.pause()}
    DisposableEffect(player){
        val listener=object:Player.Listener{override fun onPlaybackStateChanged(state:Int){if(state==Player.STATE_ENDED)advance()}}
        player?.addListener(listener)
        onDispose{player?.removeListener(listener)}
    }
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Column(Modifier.fillMaxSize().background(Color(0xFF171512)).statusBarsPadding().navigationBarsPadding()){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("$album · ${index.coerceIn(0,ids.lastIndex)+1}/${ids.size}",color=Color.White,modifier=Modifier.weight(1f).padding(12.dp));if(item?.authorId==uid){TextButton(onClick={rename=true}){Text("Move",color=Color.White)};TextButton(onClick={confirm=true}){Text("Remove",color=Color.White)}};TextButton(onClick=onClose){Text("Close",color=Color.White)}}
            if(item?.mediaType!="video")LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth())
            Box(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.Center){
                if(error)TextButton(onClick={mediaRetry++}){Text("Highlight unavailable · Retry",color=Color.White)}
                else if(item==null)CircularProgressIndicator(color=Color.White)
                else if(url.isBlank())CircularProgressIndicator(color=Color.White)
                else if(player!=null)AndroidView(factory={PlayerView(it).apply{useController=true}},update={it.player=player},modifier=Modifier.fillMaxSize())
                else HighlightImage(url,Modifier.fillMaxSize().pointerInput(id){detectTapGestures(onPress={held=true;try{tryAwaitRelease()}finally{held=false}},onTap={offset->if(offset.x<size.width/2f){index=(index-1).coerceAtLeast(0);progress=0f}else advance()})},ContentScale.Fit,onReady={ready=true},onFailure={error=true})
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(onClick={index=(index-1).coerceAtLeast(0)},enabled=index>0){Text("Previous",color=Color.White)}
                TextButton(onClick={if(index<ids.lastIndex)index++ else onClose()}){Text(if(index<ids.lastIndex)"Next" else "Done",color=Color.White)}
            }
        }
        if(rename)AlertDialog(onDismissRequest={rename=false},title={Text("Move story to album")},text={OutlinedTextField(value=name,onValueChange={name=it.take(40)},label={Text("Album name")})},
            confirmButton={TextButton(enabled=name.isNotBlank(),onClick={rename=false;scope.launch{try{repo.renameHighlight(id,name);onClose()}catch(e:CancellationException){throw e}catch(_:Exception){error=true}}}){Text("Save")}},dismissButton={TextButton(onClick={rename=false}){Text("Cancel")}})
        if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Remove highlight?")},text={Text("The original story is not deleted.")},confirmButton={TextButton(onClick={confirm=false;scope.launch{try{repo.deleteHighlight(id);onClose()}catch(e:CancellationException){throw e}catch(_:Exception){error=true}}}){Text("Remove")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
    }
}


@OptIn(UnstableApi::class)
@Composable
fun ColumnScope.StoryArchiveContent(repo:StoryV2Repository,uid:String){
    val scope=rememberCoroutineScope()
    var entries by remember(uid){mutableStateOf<List<StoryArchiveEntry>?>(null)}
    var failure by remember(uid){mutableStateOf("")}
    var retry by remember{mutableIntStateOf(0)}
    var selectedId by remember(uid){mutableStateOf<String?>(null)}
    var busy by remember{mutableStateOf(false)}
    var notice by remember{mutableStateOf("")}
    var confirm by remember{mutableStateOf(false)}
    var album by remember{mutableStateOf("")}
    var name by remember{mutableStateOf("Highlights")}
    LaunchedEffect(uid,retry){
        failure=""
        try{repo.observeArchive(uid).collect{entries=it.sortedByDescending{item->item.originalCreatedAt?.seconds?:0}}}
        catch(e:CancellationException){throw e}catch(_:Exception){failure="Archive could not load. Try again."}
    }
    val item=entries.orEmpty().firstOrNull{it.id==selectedId}
    BackHandler(item!=null){if(!busy)selectedId=null}
    fun runAction(action:suspend ()->Unit){
        if(busy)return
        busy=true;notice=""
        scope.launch{try{action()}catch(e:CancellationException){throw e}catch(_:Exception){notice="Action failed. Retry."}finally{busy=false}}
    }
    if(failure.isNotBlank()){Text(failure,Modifier.padding(12.dp));TextButton(onClick={retry++}){Text("Retry")}}
    if(entries==null){if(failure.isBlank())CircularProgressIndicator(Modifier.padding(20.dp));return}
    if(item!=null){
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
            TextButton(onClick={selectedId=null},enabled=!busy){Text("All archived stories")}
            Spacer(Modifier.weight(1f))
            TextButton(onClick={confirm=true},enabled=!busy){Text("Delete")}
        }
        if(item.available()){
            var url by remember(item.id){mutableStateOf("")}
            var mediaError by remember(item.id){mutableStateOf(false)}
            var mediaRetry by remember(item.id){mutableIntStateOf(0)}
            LaunchedEffect(item.id,mediaRetry){url="";mediaError=false;try{url=StoryMediaClient.archiveUrl(item.id)}catch(e:CancellationException){throw e}catch(_:Exception){mediaError=true}}
            val ctx=LocalContext.current
            val player=remember(url,item.mediaType){if(url.isNotBlank()&&item.mediaType=="video")ExoPlayer.Builder(ctx).build().apply{setMediaItem(MediaItem.fromUri(url));prepare();playWhenReady=true}else null}
            DisposableEffect(player){onDispose{player?.release()}}
            PauseSavedStoryOnBackground(player)
            Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xFF171512)),contentAlignment=Alignment.Center){
                if(mediaError){TextButton(onClick={mediaRetry++}){Text("Media unavailable · Retry",color=Color.White)}}
                else if(url.isBlank())CircularProgressIndicator(color=Color.White)
                else if(player!=null)AndroidView(factory={PlayerView(it).apply{useController=true}},update={it.player=player},modifier=Modifier.fillMaxSize())
                else HighlightImage(url,Modifier.fillMaxSize(),ContentScale.Fit)
            }
            Button(onClick={name="Highlights";album=item.id},enabled=!busy,modifier=Modifier.fillMaxWidth().padding(12.dp)){Text("Add to Highlight album")}
        }else{
            Text(if(item.state=="draft")"Archive copy not finished." else "This archive has expired.",Modifier.padding(16.dp))
            if(item.state=="draft")TextButton(enabled=!busy,onClick={runAction{repo.saveArchive(item.id);notice="Archive saved"}}){Text("Retry saving (story must still be active)")}
        }
        if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Delete archive copy?")},text={Text("The original story and any saved Highlights remain unchanged.")},confirmButton={TextButton(onClick={confirm=false;runAction{repo.deleteArchive(item.id);selectedId=null;notice="Archive removed"}}){Text("Delete")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
        if(album==item.id)AlertDialog(onDismissRequest={album=""},title={Text("Add to highlight album")},text={Column{Text("Your story keeps its original audience.");OutlinedTextField(name,{name=it.take(40)},label={Text("Album name")})}},
            confirmButton={TextButton(enabled=name.isNotBlank(),onClick={album="";runAction{repo.highlightFromArchive(item,name);notice="Added to Highlights"}}){Text("Save")}},dismissButton={TextButton(onClick={album=""}){Text("Cancel")}})
    }else{
        Text("Private copies · Only you can see these. Media is retained for 30 days, subject to storage capacity.",Modifier.padding(12.dp),style=MaterialTheme.typography.bodySmall)
        if(entries.orEmpty().isEmpty())Text("No archive copies yet. Turn on private archive when creating a story, or save an active story from its menu.",Modifier.padding(12.dp))
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            items(entries.orEmpty(),key={it.id}){entry->
                var thumbnail by remember(entry.id){mutableStateOf("")}
                LaunchedEffect(entry.id,entry.state){if(entry.available())try{thumbnail=StoryMediaClient.archiveUrl(entry.id,true)}catch(e:CancellationException){throw e}catch(_:Exception){}}
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(enabled=!busy){selectedId=entry.id;notice=""}.padding(8.dp),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFE0DACF)),contentAlignment=Alignment.Center){if(thumbnail.isNotBlank())HighlightImage(thumbnail,Modifier.fillMaxSize(),ContentScale.Crop) else Text(if(entry.mediaType=="video")"Video" else "Story")}
                    Column(Modifier.weight(1f).padding(horizontal=12.dp)){
                        Text(entry.originalCreatedAt?.toDate()?.let{java.text.DateFormat.getDateTimeInstance().format(it)}?:"Story")
                        Text(if(entry.available())"Archived" else if(entry.state=="draft")"Copy incomplete" else "Expired",style=MaterialTheme.typography.bodySmall)
                    }
                    Text("View",color=MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
    if(notice.isNotBlank())Text(notice,Modifier.padding(12.dp))
}

package com.example.ui.screens.stories

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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

@Composable
fun StoryHighlightsRow(repo:StoryV2Repository,uid:String,author:String,isFriend:Boolean,isFollowing:Boolean=false) {
    val flow=remember(uid,author,isFriend,isFollowing){repo.observeHighlights(uid,author,isFriend,isFollowing)}
    val stories by flow.collectAsStateWithLifecycle(initialValue=emptyList())
    var opened by remember{mutableStateOf<String?>(null)}
    if(stories.isNotEmpty())Column(Modifier.fillMaxWidth().padding(vertical=8.dp)){
        Text("Highlights",style=MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)){items(stories.sortedByDescending{it.createdAt?.seconds?:0},key={it.id}){item->
            var url by remember(item.id){mutableStateOf("")}
            LaunchedEffect(item.id){try{url=StoryMediaClient.highlightUrl(item.id,true)}catch(e:CancellationException){throw e}catch(_:Exception){}}
            Box(Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFFE0DACF)).clickable{opened=item.id},contentAlignment=Alignment.Center){
                if(url.isNotBlank())HighlightImage(url,Modifier.fillMaxSize(),ContentScale.Crop)
                else Text(if(item.mediaType=="video")"Video" else "Story")
            }
        }}
    }
    opened?.let{HighlightViewer(it,uid,repo){opened=null}}
}

@Composable private fun HighlightImage(url:String,modifier:Modifier,scale:ContentScale){
    AsyncImage(model=ImageRequest.Builder(LocalContext.current).data(url).diskCachePolicy(CachePolicy.DISABLED).memoryCachePolicy(CachePolicy.DISABLED).build(),contentDescription="Story highlight",modifier=modifier,contentScale=scale)
}

@OptIn(UnstableApi::class)
@Composable private fun HighlightViewer(id:String,uid:String,repo:StoryV2Repository,onClose:()->Unit){
    val flow=remember(id){repo.observeHighlight(id)};val highlight by flow.collectAsStateWithLifecycle(initialValue=null)
    val item=highlight?.takeIf{it.state=="active"}
    var url by remember(id){mutableStateOf("")};var error by remember(id){mutableStateOf(false)};var confirm by remember{mutableStateOf(false)}
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    LaunchedEffect(item?.id){url="";error=false;if(item!=null)try{url=StoryMediaClient.highlightUrl(item.id)}catch(e:CancellationException){throw e}catch(_:Exception){error=true}}
    val player=remember(url,item?.mediaType){if(url.isNotBlank()&&item?.mediaType=="video")ExoPlayer.Builder(context).build().apply{setMediaItem(MediaItem.fromUri(url));prepare();playWhenReady=true}else null}
    DisposableEffect(player){onDispose{player?.release()}}
    Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Column(Modifier.fillMaxSize().background(Color(0xFF171512)).statusBarsPadding().navigationBarsPadding()){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text(item?.authorName?:"Highlight",color=Color.White,modifier=Modifier.weight(1f).padding(12.dp));if(item?.authorId==uid)TextButton(onClick={confirm=true}){Text("Remove",color=Color.White)};TextButton(onClick=onClose){Text("Close",color=Color.White)}}
            Box(Modifier.fillMaxWidth().weight(1f),contentAlignment=Alignment.Center){
                if(item==null||error)Text("Highlight unavailable",color=Color.White)
                else if(url.isBlank())CircularProgressIndicator(color=Color.White)
                else if(player!=null)AndroidView(factory={PlayerView(it).apply{useController=true}},update={it.player=player},modifier=Modifier.fillMaxSize())
                else HighlightImage(url,Modifier.fillMaxSize(),ContentScale.Fit)
            }
        }
        if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Remove highlight?")},text={Text("The original story is not deleted.")},confirmButton={TextButton(onClick={confirm=false;scope.launch{try{repo.deleteHighlight(id);onClose()}catch(e:CancellationException){throw e}catch(_:Exception){error=true}}}){Text("Remove")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
    }
}

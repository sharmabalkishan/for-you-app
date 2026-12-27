package com.example.ui.screens.stories

import android.graphics.Bitmap
import android.net.Uri
import android.view.LayoutInflater
import com.example.R
import com.example.core.ReelEditPolicy
import com.example.core.LocalAudioPreview
import kotlin.math.abs
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay

/** In-canvas playback of the selected trim window. Preview sound is independent of export. */
@OptIn(UnstableApi::class)
@Composable internal fun StoryVideoPreview(
    uri: String, startMs: Long, endMs: Long, fill: Boolean, tone: Int,
    busy: Boolean, controls: Boolean, poster: Bitmap?, modifier: Modifier = Modifier,
    speed: Float=1f, originalAudio: Boolean=true, gain: Float=1f,
    posterFilter: ColorFilter?=storyToneFilter(tone), tagPrefix: String="story",
    replacementAudio: LocalAudioPreview?=null
) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var retry by remember(uri){mutableIntStateOf(0)}
    val track=replacementAudio?.takeIf{!originalAudio && it.durationMs>0L}
    var muted by remember(uri,originalAudio,track?.uri){mutableStateOf(true)}
    var soundtrackFailed by remember(track,retry){mutableStateOf(false)}
    var wantsPlay by remember(uri,retry){mutableStateOf(true)}
    var failed by remember(uri,retry){mutableStateOf(false)}
    var ready by remember(uri,retry){mutableStateOf(false)}
    val player=remember(uri,retry){
        ExoPlayer.Builder(context).build().apply {
            repeatMode=Player.REPEAT_MODE_ONE
            volume=0f
            playWhenReady=true
        }
    }
    DisposableEffect(player,lifecycle){
        val listener=object:Player.Listener{
            override fun onPlayWhenReadyChanged(playWhenReady:Boolean,reason:Int){wantsPlay=playWhenReady}
            override fun onPlaybackStateChanged(state:Int){ready=state==Player.STATE_READY}
            override fun onPlayerError(error:PlaybackException){player.pause();failed=true;ready=false}
        }
        val observer=LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_PAUSE||event==Lifecycle.Event.ON_STOP){player.pause()}
        }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer);player.removeListener(listener);player.release()}
    }
    val soundtrack=remember(track,retry){
        track?.let{ExoPlayer.Builder(context).build().apply{playWhenReady=false;volume=0f}}
    }
    DisposableEffect(soundtrack,lifecycle){
        if(soundtrack==null||track==null)onDispose{}
        else{
            val listener=object:Player.Listener{
                override fun onPlayerError(error:PlaybackException){soundtrack.pause();soundtrackFailed=true}
            }
            val observer=LifecycleEventObserver{_,event->
                if(event==Lifecycle.Event.ON_PAUSE||event==Lifecycle.Event.ON_STOP)soundtrack.pause()
            }
            soundtrack.addListener(listener);lifecycle.addObserver(observer)
            try{
                val item=MediaItem.Builder().setUri(Uri.parse(track.uri))
                    .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(track.startMs).setEndPositionMs(track.endMs).build()).build()
                soundtrack.setMediaItem(item);soundtrack.prepare()
            }catch(_:RuntimeException){soundtrackFailed=true}
            onDispose{lifecycle.removeObserver(observer);soundtrack.removeListener(listener);soundtrack.release()}
        }
    }
    // The video remains the clock. Replacement audio runs at normal speed, matching export.
    LaunchedEffect(soundtrack,player,muted,gain,speed,busy,failed,soundtrackFailed,ready,startMs,endMs){
        if(soundtrack==null||track==null)return@LaunchedEffect
        if(muted||busy||failed||soundtrackFailed||!ready){soundtrack.pause();return@LaunchedEffect}
        soundtrack.volume=ReelEditPolicy.gain(gain)
        try{
            while(true){
                val target=ReelEditPolicy.previewAudioPosition(player.currentPosition,speed,track.durationMs)
                if(!player.isPlaying||!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)){
                    if(soundtrack.playWhenReady)soundtrack.pause()
                }else{
                    if(!soundtrack.playWhenReady||soundtrack.playbackState==Player.STATE_ENDED||
                        (soundtrack.playbackState==Player.STATE_READY&&abs(soundtrack.currentPosition-target)>250L))soundtrack.seekTo(target)
                    if(!soundtrack.playWhenReady)soundtrack.play()
                }
                delay(100)
            }
        }catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(_:RuntimeException){soundtrackFailed=true}
        finally{try{soundtrack.pause()}catch(_:RuntimeException){}}
    }
    val isBusy by rememberUpdatedState(busy)
    LaunchedEffect(player,startMs,endMs){
        // Avoid replacing the media item for every event while the trim slider is moved.
        ready=false
        delay(140)
        val item=MediaItem.Builder().setUri(Uri.parse(uri)).apply{
            if(endMs>startMs)setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
              .setStartPositionMs(startMs).setEndPositionMs(endMs).build())
        }.build()
        val resume=player.playWhenReady&&!isBusy&&lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        player.setMediaItem(item)
        player.prepare()
        player.playWhenReady=resume
    }
    LaunchedEffect(player,tone){
        val effects:List<Effect> = when(tone){
            1->listOf(RgbAdjustment.Builder().setRedScale(1.08f).setBlueScale(.88f).build())
            2->listOf(RgbAdjustment.Builder().setRedScale(.88f).setBlueScale(1.08f).build())
            3->listOf(RgbFilter.createGrayscaleFilter())
            4->listOf(RgbAdjustment.Builder().setRedScale(1.15f).setGreenScale(.91f).setBlueScale(1.03f).build())
            5->listOf(RgbAdjustment.Builder().setRedScale(.87f).setGreenScale(1.12f).setBlueScale(.91f).build())
            else->emptyList()
        }
        try { player.setVideoEffects(effects) } catch (_:RuntimeException){player.pause();failed=true}
    }
    LaunchedEffect(player,muted,originalAudio,gain){player.volume=if(muted||!originalAudio)0f else ReelEditPolicy.gain(gain)}
    LaunchedEffect(player,speed){player.setPlaybackSpeed(if(ReelEditPolicy.supportedSpeed(speed))speed else 1f)}
    LaunchedEffect(player,busy){if(busy)player.pause()}
    Box(modifier.background(Color.Black),contentAlignment=Alignment.Center){
        if(failed){
            poster?.let{Image(it.asImageBitmap(),"Clip poster",Modifier.fillMaxSize(),
                contentScale=if(fill)ContentScale.Crop else ContentScale.Fit,colorFilter=posterFilter)}
            if(controls)Surface(color=Color.Black.copy(alpha=.72f),shape=RoundedCornerShape(12.dp)){
                Column(Modifier.padding(10.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text("Clip preview unavailable",color=Color.White)
                    TextButton(onClick={retry++},enabled=!busy){Text("Retry",color=Color.White)}
                }
            }
        }else{
            AndroidView(factory={ctx->(LayoutInflater.from(ctx).inflate(R.layout.story_video_preview,null,false) as PlayerView).apply{useController=false;isClickable=false}},
                update={view->view.player=player;view.resizeMode=if(fill)AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT},
                modifier=Modifier.fillMaxSize().testTag("${tagPrefix}_clip_preview"))
            if(!ready&&!busy)CircularProgressIndicator(color=Color.White,modifier=Modifier.size(28.dp))
            if(controls)Row(Modifier.align(Alignment.BottomCenter).padding(8.dp)
                .background(Color.Black.copy(alpha=.65f),RoundedCornerShape(18.dp)),verticalAlignment=Alignment.CenterVertically){
                TextButton(onClick={if(player.playWhenReady)player.pause()else player.play()},enabled=!busy,
                    modifier=Modifier.testTag("${tagPrefix}_clip_play")){Text(if(wantsPlay)"Pause" else "Play",color=Color.White)}
                if(originalAudio||track!=null)TextButton(onClick={if(soundtrackFailed){muted=false;retry++}else muted=!muted},enabled=!busy,
                    modifier=Modifier.testTag("${tagPrefix}_clip_sound")){Text(if(soundtrackFailed)"Retry sound" else if(muted)"Sound off" else "Sound on",color=Color.White)}
            }
        }
    }
}

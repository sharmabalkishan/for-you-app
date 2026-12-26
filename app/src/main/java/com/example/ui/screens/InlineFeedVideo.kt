package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/** Composed only for the chosen in-view card. Fully releases when scrolled away. */
@OptIn(UnstableApi::class)
@Composable
internal fun InlineFeedVideo(url: String, muted: Boolean, paused: Boolean, modifier: Modifier = Modifier, onVideoRatio: (Float) -> Unit = {}) {
    val latestRatioCallback by rememberUpdatedState(onVideoRatio)
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var foreground by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> foreground = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> foreground = false
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
        if (foreground) {
            var retry by remember(url) { mutableIntStateOf(0) }
            var failed by remember(url, retry) { mutableStateOf(false) }
            var ready by remember(url, retry) { mutableStateOf(false) }
            var resolved by remember(url,retry){mutableStateOf("")}
            LaunchedEffect(url,retry){
                try{resolved=com.example.core.StoryMediaClient.resolvePostVideo(url)}
                catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){failed=true}
            }
            if(resolved.isBlank()){
                if(failed)TextButton(onClick={retry++}){Text("Video unavailable · Retry",color=Color.White)}
                else CircularProgressIndicator(color=Color.White,modifier=Modifier.size(30.dp))
                return@Box
            }
            val player = remember(resolved, retry) {
                ExoPlayer.Builder(context).build().apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ONE
                    setMediaItem(MediaItem.fromUri(resolved))
                }
            }
            DisposableEffect(player) {
                val listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) { ready = state == Player.STATE_READY }
                    override fun onPlayerError(error: PlaybackException) { failed = true }
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        if (videoSize.width > 0 && videoSize.height > 0) {
                            val ratio = videoSize.width.toFloat() * videoSize.pixelWidthHeightRatio / videoSize.height
                            if (ratio.isFinite() && ratio > 0f) latestRatioCallback(ratio.coerceIn(0.5f, 2.4f))
                        }
                    }
                }
                player.addListener(listener)
                player.prepare()
                onDispose { player.removeListener(listener); player.release() }
            }
            LaunchedEffect(player, muted, paused, failed) {
                player.volume = if (muted) 0f else 1f
                player.playWhenReady = !paused && !failed
            }
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(AndroidColor.BLACK)
                        isClickable = false
                        isFocusable = false
                    }
                },
                update = { it.player = player },
                modifier = Modifier.fillMaxSize()
            )
            if (!ready && !failed) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(30.dp))
            if (failed) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Video unavailable", color = Color.White)
                TextButton(onClick = { retry++ }) { Text("Retry", color = Color.White) }
            }
        }
    }
}

package com.example.ui.screens.stories

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.core.PreparedStory
import com.example.data.model.StoryInteractiveSticker

/** Displays the actual local JPEG or MP4 rendered by StoryMediaProcessor, not a fake moving preview. */
@Composable
internal fun StoryRenderedPreview(
    prepared: PreparedStory,
    interactive: StoryInteractiveSticker?,
    onClose: () -> Unit
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            color = Color(0xFF10111A), contentColor = Color.White, shape = MaterialTheme.shapes.large
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Story preview", style = MaterialTheme.typography.titleLarge)
                Box(
                    Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(9f / 16f)
                        .background(Color.Black).testTag("story_rendered_preview")
                ) {
                    if (prepared.type == "video") StoryPreviewVideo(prepared, Modifier.fillMaxSize())
                    else AsyncImage(model = prepared.media, contentDescription = "Rendered story photo",
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    interactive?.let { sticker ->
                        StoryStickerCard(sticker, 0L, Modifier.align(Alignment.BottomCenter)
                            .padding(horizontal = 12.dp, vertical = 42.dp), onClick = {})
                    }
                }
                Text(
                    "Rendered ${prepared.width} × ${prepared.height}" +
                        if (prepared.type == "video") " · ${prepared.seconds}s · MP4" else " · JPEG",
                    style = MaterialTheme.typography.bodySmall
                )
                if (interactive != null) Text("Interactive stickers become usable after publication.",
                    style = MaterialTheme.typography.bodySmall)
                Button(onClick = onClose, modifier = Modifier.fillMaxWidth().testTag("story_preview_close")) {
                    Text("Back to editing")
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun StoryPreviewVideo(prepared: PreparedStory, modifier: Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var failed by remember(prepared.media.absolutePath) { mutableStateOf(false) }
    val player = remember(prepared.media.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(prepared.media)))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player, lifecycle) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { failed = true }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) player.pause()
        }
        player.addListener(listener)
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView(factory = { PlayerView(it).apply { useController = true } },
            update = { it.player = player }, modifier = Modifier.fillMaxSize())
        if (failed) Text("This device could not play the preview. Return to editing and try a shorter clip.",
            color = Color.White, modifier = Modifier.background(Color.Black).padding(12.dp))
    }
}

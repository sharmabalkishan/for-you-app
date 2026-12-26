package com.example.ui.screens

import android.net.Uri
import android.util.Base64
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun PostVideoPlayer(mediaUrl: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var retry by remember(mediaUrl){mutableStateOf(0)}
    var source by remember(mediaUrl,retry) { mutableStateOf<Uri?>(null) }
    var failure by remember(mediaUrl,retry) { mutableStateOf(false) }
    var temporary by remember(mediaUrl) { mutableStateOf<File?>(null) }
    var player by remember(mediaUrl) { mutableStateOf<VideoView?>(null) }
    LaunchedEffect(mediaUrl,retry) {
        try {
            if (mediaUrl.startsWith("https://")) source = Uri.parse(com.example.core.StoryMediaClient.resolvePostVideo(mediaUrl))
            else if (mediaUrl.startsWith("data:video/") && mediaUrl.length <= 1_400_000) {
                val file = withContext(Dispatchers.IO) {
                    File.createTempFile("post-clip-", ".mp4", context.cacheDir).apply {
                        writeBytes(Base64.decode(mediaUrl.substringAfter(","), Base64.DEFAULT))
                    }
                }
                temporary = file
                source = Uri.fromFile(file)
            } else failure = true
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failure = true }
    }
    DisposableEffect(lifecycle, mediaUrl,retry) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) player?.pause() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); player?.stopPlayback(); temporary?.delete() }
    }
    when {
        failure -> TextButton(onClick={retry++}){Text("Clip unavailable · Retry")}
        source == null -> CircularProgressIndicator()
        else -> AndroidView(
            modifier = modifier,
            factory = { ctx -> VideoView(ctx).apply {
                player = this
                val video = this
                setMediaController(MediaController(ctx).apply { setAnchorView(video) })
                setOnPreparedListener { seekTo(1) }
                setOnErrorListener { _, _, _ -> failure = true; true }
                setVideoURI(source)
            } }
        )
    }
}

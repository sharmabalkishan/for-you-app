package com.example.ui.screens.reels

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.ui.components.MediaImage
import com.example.core.PreparedStory
import com.example.core.ReelAudioMode
import com.example.core.ReelEditPolicy
import com.example.core.ReelEditSettings
import com.example.core.ReelTextPosition
import com.example.ui.screens.stories.storyToneFilter
import com.example.ui.screens.stories.StoryVideoPreview

private fun seconds(ms:Long)=String.format(java.util.Locale.US,"%.1f s",ms/1000.0)
private fun reelToneFilter(tone:Int):ColorFilter?=when(tone){
    4->ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(1.15f,0f,0f,0f,0f,0f,.91f,0f,0f,0f,0f,0f,1.03f,0f,0f,0f,0f,0f,1f,0f)))
    5->ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(.87f,0f,0f,0f,0f,0f,1.12f,0f,0f,0f,0f,0f,.91f,0f,0f,0f,0f,0f,1f,0f)))
    else->storyToneFilter(tone)
}

@OptIn(UnstableApi::class)
@Composable private fun RenderedReelPreview(prepared:PreparedStory,modifier:Modifier){
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    val path=prepared.media.absolutePath
    val player=remember(path){ExoPlayer.Builder(context).build().apply{
        setMediaItem(MediaItem.fromUri(Uri.fromFile(prepared.media)))
        prepare()
        playWhenReady=false
    }}
    DisposableEffect(player,lifecycle){
        val observer=LifecycleEventObserver{_,event->
            if(event==Lifecycle.Event.ON_PAUSE||event==Lifecycle.Event.ON_STOP)player.pause()
        }
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer);player.release()}
    }
    AndroidView(factory={PlayerView(it).apply{useController=true}},update={it.player=player},modifier=modifier)
}

/** Rendered preview is the exact local MP4 reused for publication. A still is only a draft preview. */
@Composable
internal fun ReelEditorPanel(
    settings:ReelEditSettings,durationMs:Long,audioDurationMs:Long,poster:Bitmap?,
    sourceUri:String,
    prepared:PreparedStory?,processing:Boolean,editable:Boolean,
    onChange:(ReelEditSettings)->Unit,onPreview:()->Unit,onSave:()->Unit,
    coverDataUri:String,onCover:(Long)->Unit
){
    val context=LocalContext.current
    val window=ReelEditPolicy.window(durationMs,settings.startMs,settings.lengthMs,settings.speed)
    val ready=ReelEditPolicy.ready(durationMs,audioDurationMs,settings)
    val soundtrack=if(settings.audioMode==ReelAudioMode.REPLACE)ReelEditPolicy.localAudioPreview(settings.audioUri,audioDurationMs,settings.audioStartMs,window.outputMs)else null
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null&&editable){
            try{context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:SecurityException){}
            onChange(settings.copy(audioMode=ReelAudioMode.REPLACE,audioUri=uri.toString(),audioStartMs=0L))
        }
    }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(9.dp)){
        Text("Edit clip",style=MaterialTheme.typography.titleLarge)
        Box(Modifier.align(Alignment.CenterHorizontally).widthIn(max=270.dp).fillMaxWidth().aspectRatio(9f/16f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF151515)),contentAlignment=Alignment.Center){
            if(prepared!=null)RenderedReelPreview(prepared,Modifier.fillMaxSize())
            else{
                if(window.endMs>window.startMs && sourceUri.isNotBlank()) {
                    StoryVideoPreview(sourceUri,window.startMs,window.endMs,settings.fill,settings.tone,
                        processing||!editable,true,poster,Modifier.fillMaxSize(),speed=settings.speed,
                        originalAudio=settings.audioMode==ReelAudioMode.ORIGINAL,gain=settings.audioGain,
                        posterFilter=reelToneFilter(settings.tone),tagPrefix="reel",replacementAudio=soundtrack)
                } else poster?.let{Image(it.asImageBitmap(),"Selected video frame",Modifier.fillMaxSize(),contentScale=if(settings.fill)ContentScale.Crop else ContentScale.Fit,colorFilter=reelToneFilter(settings.tone))}
                if(settings.text.isNotBlank()){
                    val align=when(settings.textPosition){ReelTextPosition.TOP->Alignment.TopCenter;ReelTextPosition.CENTER->Alignment.Center;ReelTextPosition.BOTTOM->Alignment.BottomCenter}
                    Text(settings.text,modifier=Modifier.align(align).padding(vertical=54.dp,horizontal=14.dp)
                        .background(if(settings.textPill)Color.Black.copy(alpha=.72f)else Color.Transparent,RoundedCornerShape(8.dp)).padding(6.dp),
                        color=Color(settings.textColor),textAlign=TextAlign.Center,
                        fontFamily=when(settings.font){1->FontFamily.Serif;2->FontFamily.Monospace;else->FontFamily.SansSerif})
                }
            }
        }
        Text(if(prepared!=null)"Rendered MP4 · play to review before posting" else if(settings.audioMode==ReelAudioMode.REPLACE) "Turn Sound on to audition selected audio. Render the final MP4 to confirm." else "Live trim, speed and effect preview · render to review the final MP4",style=MaterialTheme.typography.bodySmall)
        if(durationMs>0){
            Text("Trim · ${seconds(window.startMs)} – ${seconds(window.endMs)}  •  Output ${seconds(window.outputMs)}",style=MaterialTheme.typography.titleSmall)
            val minimum=minOf(durationMs,kotlin.math.ceil(1000.0*settings.speed).toLong())
            val maxStart=(durationMs-minimum).coerceAtLeast(0L)
            if(maxStart>0L){
                Text("Start",style=MaterialTheme.typography.labelSmall)
                Slider(window.startMs.toFloat(),{onChange(settings.copy(startMs=it.toLong()))},valueRange=0f..maxStart.toFloat(),enabled=editable,modifier=Modifier.testTag("reel_trim_start"))
            }
            val maxLength=minOf(window.maxSourceLengthMs,durationMs-window.startMs)
            if(maxLength>minimum){
                Text("Length",style=MaterialTheme.typography.labelSmall)
                Slider((window.endMs-window.startMs).toFloat(),{onChange(settings.copy(lengthMs=it.toLong()))},valueRange=minimum.toFloat()..maxLength.toFloat(),enabled=editable,modifier=Modifier.testTag("reel_trim_length"))
            }
        }else Text("Reading video duration…",style=MaterialTheme.typography.bodySmall)
        Text("Speed",style=MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            ReelEditPolicy.speeds.forEach{rate->
                FilterChip(selected=settings.speed==rate,onClick={onChange(settings.copy(speed=rate))},label={Text("${rate}×")},enabled=editable)
            }
        }
        Text("Color",style=MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            ReelEditPolicy.filters.forEachIndexed{index,name->
                FilterChip(selected=settings.tone==index,onClick={onChange(settings.copy(tone=index))},label={Text(name)},enabled=editable)
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){Text("Fill canvas");Text("Off keeps the whole video visible",style=MaterialTheme.typography.bodySmall)}
            Switch(checked=settings.fill,onCheckedChange={onChange(settings.copy(fill=it))},enabled=editable)
        }
        Text("Text overlay",style=MaterialTheme.typography.titleSmall)
        OutlinedTextField(settings.text,{onChange(settings.copy(text=it.take(120)))},label={Text("Text / emoji")},modifier=Modifier.fillMaxWidth().testTag("reel_text_overlay"),maxLines=3,enabled=editable)
        if(settings.text.isNotBlank()){
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                ReelTextPosition.entries.forEach{pos->FilterChip(selected=settings.textPosition==pos,onClick={onChange(settings.copy(textPosition=pos))},label={Text(pos.name.lowercase().replaceFirstChar{it.uppercase()})},enabled=editable)}
            }
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("Sans","Serif","Mono").forEachIndexed{i,name->FilterChip(selected=settings.font==i,onClick={onChange(settings.copy(font=i))},label={Text(name)},enabled=editable)}
            }
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("White" to -1,"Black" to 0xFF111111.toInt(),"Gold" to 0xFFFFD166.toInt(),"Rose" to 0xFFFF82AD.toInt()).forEach{(label,color)->
                    FilterChip(selected=settings.textColor==color,onClick={onChange(settings.copy(textColor=color))},label={Text(label)},enabled=editable)
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically){Text("Text background",Modifier.weight(1f));Switch(settings.textPill,{onChange(settings.copy(textPill=it))},enabled=editable)}
        }
        Text("Audio",style=MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            listOf(ReelAudioMode.ORIGINAL to "Original",ReelAudioMode.MUTED to "Mute",ReelAudioMode.REPLACE to "Replace").forEach{(mode,label)->
                FilterChip(selected=settings.audioMode==mode,onClick={onChange(settings.copy(audioMode=mode))},label={Text(label)},enabled=editable)
            }
        }
        if(settings.audioMode==ReelAudioMode.REPLACE){
            OutlinedButton(onClick={picker.launch(arrayOf("audio/*"))},enabled=editable,modifier=Modifier.fillMaxWidth()){Text(if(settings.audioUri.isBlank())"Choose your audio file" else "Change selected audio")}
            Text("Use audio you own or have permission to share. Replaces the video's original sound.",style=MaterialTheme.typography.bodySmall)
            if(settings.audioUri.isNotBlank()){
                val audioWindow=ReelEditPolicy.audioWindow(audioDurationMs,settings.audioStartMs,window.outputMs)
                if(audioWindow==null)Text(if(audioDurationMs<=0L)"Reading selected audio…" else "Audio is shorter than the selected output. Trim the clip or choose longer audio.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                else{
                    Text("Audio start · ${seconds(audioWindow.first)}")
                    val maxStart=audioDurationMs-window.outputMs
                    if(maxStart>0L)Slider(audioWindow.first.toFloat(),{onChange(settings.copy(audioStartMs=it.toLong()))},enabled=editable,valueRange=0f..maxStart.toFloat())
                }
            }
        }
        if(settings.audioMode!=ReelAudioMode.MUTED){
            Text("Volume · ${(settings.audioGain*100).toInt()}%")
            Slider(settings.audioGain,{onChange(settings.copy(audioGain=it))},enabled=editable,valueRange=0f..1f)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Button(onClick=onPreview,enabled=ready&&!processing&&prepared==null,modifier=Modifier.weight(1f).testTag("reel_preview_render")){
                Text(if(processing)"Rendering…" else if(prepared!=null)"Preview ready" else "Render preview")
            }
            OutlinedButton(onClick=onSave,enabled=prepared!=null&&!processing,modifier=Modifier.weight(1f)){Text("Save video")}
        }
        if(prepared!=null){
            var coverTime by remember(prepared.media.absolutePath){mutableStateOf(0f)}
            Text("Cover frame",style=MaterialTheme.typography.titleSmall)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                val thumbModifier=Modifier.width(70.dp).aspectRatio(9f/16f).clip(RoundedCornerShape(10.dp))
                if(coverDataUri.isNotBlank())MediaImage(mediaUrl=coverDataUri,contentDescription="Selected cover",modifier=thumbModifier)
                else AsyncImage(model=prepared.thumbnail,contentDescription="Default cover",modifier=thumbModifier,contentScale=ContentScale.Crop)
                Column(Modifier.weight(1f)){
                    Text("Choose a frame · "+seconds(coverTime.toLong()))
                    Slider(coverTime,{coverTime=it},onValueChangeFinished={onCover(coverTime.toLong())},
                        valueRange=0f..(window.outputMs-50).coerceAtLeast(1).toFloat(),enabled=editable&&!processing,
                        modifier=Modifier.testTag("reel_cover_frame"))
                }
            }
        }
        if(processing)LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

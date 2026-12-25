package com.example.ui.screens.stories

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.*
import com.example.data.model.*
import com.example.data.repository.StoryV2Repository
import com.example.ui.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryComposerScreen(me: UserProfile, viewModel: MainViewModel, repo: StoryV2Repository, repostId: String = "", onBack: ()->Unit, onPublished: ()->Unit) {
    val ctx=LocalContext.current; val scope=rememberCoroutineScope()
    var selected by rememberSaveable { mutableStateOf("") }; var video by rememberSaveable { mutableStateOf(false) }
    var capture by rememberSaveable { mutableStateOf("") }
    var audience by rememberSaveable { mutableStateOf("followers") }; var fill by rememberSaveable { mutableStateOf(false) }
    var hd by rememberSaveable { mutableStateOf(false) }; var share by rememberSaveable { mutableStateOf(true) }
    var reshare by rememberSaveable { mutableStateOf(false) }; var gradient by rememberSaveable { mutableIntStateOf(0) }
    var text by rememberSaveable { mutableStateOf("") }; var x by rememberSaveable { mutableFloatStateOf(.5f) }; var y by rememberSaveable { mutableFloatStateOf(.48f) }
    var scale by rememberSaveable { mutableFloatStateOf(1f) }; var angle by rememberSaveable { mutableFloatStateOf(0f) }
    var textColor by rememberSaveable { mutableIntStateOf(android.graphics.Color.WHITE) }; var pill by rememberSaveable { mutableStateOf(true) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }; var dx by rememberSaveable { mutableFloatStateOf(0f) }; var dy by rememberSaveable { mutableFloatStateOf(0f) }
    var busy by remember { mutableStateOf(false) }; var stage by remember { mutableStateOf("") }; var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf("") }; var draft by rememberSaveable { mutableStateOf("") }
    var picks by remember { mutableStateOf(false) }; var mentions by remember { mutableStateOf(emptySet<String>()) }; var mentionDialog by remember { mutableStateOf(false) }
    val closeFlow=remember(me.userId){ repo.closeFriends(me.userId) }
    val closeFriends by closeFlow.collectAsStateWithLifecycle(initialValue=emptySet())
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val friends=viewModel.friendUidsFrom(friendships)
    val gradients=listOf(Color(0xFF885B50) to Color(0xFFE3BA8D),Color(0xFF324B43) to Color(0xFFB4C6A0),Color(0xFF59496F) to Color(0xFFCE9CAF),Color(0xFF23272E) to Color(0xFF7C8D91))
    val palette=gradients[gradient]
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if(uri!=null){ selected=uri.toString(); video=ctx.contentResolver.getType(uri)?.startsWith("video/")==true; draft=""; error="" }
    }
    val photoCam=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if(ok){selected=capture;video=false;draft=""} }
    val videoCam=rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok -> if(ok){selected=capture;video=true;draft=""} }
    fun launchCamera(isVideo:Boolean) {
        try {
            val f=File.createTempFile("story_",if(isVideo) ".mp4" else ".jpg",File(ctx.cacheDir,"camera").apply{mkdirs()})
            val uri=FileProvider.getUriForFile(ctx,ctx.packageName+".fileprovider",f); capture=uri.toString()
            if(isVideo) videoCam.launch(uri) else photoCam.launch(uri)
        } catch(e:Exception){error="Camera unavailable. Use Gallery."}
    }
    var pendingCameraVideo by rememberSaveable { mutableStateOf(false) }
    val cameraPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->if(ok)launchCamera(pendingCameraVideo)else error="Camera permission denied. Use Gallery."}
    fun camera(isVideo:Boolean){
        if(androidx.core.content.ContextCompat.checkSelfPermission(ctx,android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED)launchCamera(isVideo)
        else {pendingCameraVideo=isVideo;cameraPermission.launch(android.Manifest.permission.CAMERA)}
    }
    fun publish() {
        if(busy) return
        if(selected.isBlank()&&text.isBlank()&&repostId.isBlank()){error="Choose media or add text.";return}
        busy=true;error="";progress=0f;stage="Preparing media"
        scope.launch {
            var prepared:PreparedStory?=null
            try {
                val uri=selected.takeIf { it.isNotBlank() }?.let(Uri::parse)
                val content=if(text.isNotBlank()) text else if(repostId.isNotBlank()) "Shared story" else ""
                val overlays=if(content.isBlank()) emptyList() else listOf(StoryOverlay(content,x,y,scale,angle,textColor,pill))
                val result=if(video&&uri!=null) StoryMediaProcessor.video(ctx,uri,fill,hd) else StoryMediaProcessor.photo(ctx,uri,fill,overlays,palette.first.toArgb() to palette.second.toArgb(),zoom,dx,dy,hd)
                prepared=result
                val id=draft.ifBlank { UUID.randomUUID().toString().also { draft=it } }
                repo.createDraft(id,me,result.type,if(fill) "cover" else "contain",audience,share,reshare,result.width,result.height,result.seconds,mentions.toList(),repostId)
                stage="Uploading story";StoryMediaClient.upload(id,result){progress=it}
                stage="Publishing";repo.publish(id);draft="";onPublished()
            } catch(e:CancellationException){throw e} catch(e:Exception){error=e.message?.take(180) ?: "Upload failed. Retry."}
            finally {prepared?.clear();busy=false}
        }
    }
    androidx.activity.compose.BackHandler(busy) { }
    Column(Modifier.fillMaxSize().background(Color(0xFFF4F1EA)).verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack,enabled=!busy){Text("Cancel")};Text("Create story",style=MaterialTheme.typography.titleLarge);Button(onClick=::publish,enabled=!busy){Text(if(draft.isNotBlank()) "Retry" else "Share")}
        }
        BoxWithConstraints(Modifier.fillMaxWidth().heightIn(max=540.dp).aspectRatio(9f/16f).clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(palette.first,palette.second)))) {
            val pw=maxWidth;val ph=maxHeight
            if(selected.isNotBlank()&&!video) {
                AsyncImage(model=Uri.parse(selected),contentDescription="Selected media",contentScale=if(fill) ContentScale.Crop else ContentScale.Fit,modifier=Modifier.fillMaxSize().graphicsLayer { scaleX=zoom;scaleY=zoom;translationX=dx*size.width;translationY=dy*size.height }.pointerInput(busy){detectTransformGestures { _,pan,z,_ -> if(!busy){zoom=(zoom*z).coerceIn(1f,3f);dx=(dx+pan.x/size.width).coerceIn(-.5f,.5f);dy=(dy+pan.y/size.height).coerceIn(-.5f,.5f)} }})
            }
            if(video) Text("Video · first 15s · MP4",color=Color.White,modifier=Modifier.align(Alignment.Center))
            Box(Modifier.fillMaxSize().padding(start=pw*.055f,end=pw*.055f,top=ph*.14f,bottom=ph*.18f).border(1.dp,Color.White.copy(alpha=.6f),RoundedCornerShape(8.dp)))
            Text("Keep text inside this area",color=Color.White,fontSize=10.sp,modifier=Modifier.align(Alignment.TopCenter).padding(8.dp))
            if(!video&&text.isNotBlank()) {
                Text(text,color=Color(textColor),fontSize=20.sp,modifier=Modifier.offset(x=pw*x-48.dp,y=ph*y-18.dp).graphicsLayer{scaleX=scale;scaleY=scale;rotationZ=angle}.background(if(pill) Color.Black.copy(alpha=.6f) else Color.Transparent,RoundedCornerShape(9.dp)).padding(6.dp).pointerInput(busy){ detectTransformGestures { _,pan,z,r ->
                    if(!busy){val pos=StorySpec.clampOverlay(x+pan.x/(pw.toPx()),y+pan.y/(ph.toPx()));x=if(kotlin.math.abs(pos.first-.5f)<.025f) .5f else pos.first;y=pos.second;scale=(scale*z).coerceIn(.5f,2.5f);angle+=r}
                } })
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick={picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))},enabled=!busy){Text("Gallery")}
            OutlinedButton(onClick={camera(false)},enabled=!busy){Text("Camera")}
            OutlinedButton(onClick={camera(true)},enabled=!busy){Text("Video")}
        }
        if(!video) {
            OutlinedTextField(text,{text=it.take(120);draft=""},label={Text("Text / emoji")},modifier=Modifier.fillMaxWidth(),enabled=!busy)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                gradients.forEachIndexed { i,g -> Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(g.first,g.second))).clickable(enabled=!busy){gradient=i;draft=""}.then(if(i==gradient) Modifier.border(2.dp,Color.White,RoundedCornerShape(8.dp)) else Modifier)) }
                TextButton(onClick={textColor=if(textColor==android.graphics.Color.WHITE) android.graphics.Color.BLACK else android.graphics.Color.WHITE},enabled=!busy){Text("Color")}
                TextButton(onClick={pill=!pill},enabled=!busy){Text("Pill")}
            }
        } else Text("Long videos are trimmed to the first 15 seconds. Text editing is available for photo stories.",style=MaterialTheme.typography.bodySmall)
        Row(verticalAlignment=Alignment.CenterVertically){Text("Fill media",Modifier.weight(1f));Switch(fill,{fill=it;draft=""},enabled=!busy)}
        Row(verticalAlignment=Alignment.CenterVertically){Text("1080 × 1920 HD (more data)",Modifier.weight(1f));Switch(hd,{hd=it;draft=""},enabled=!busy)}
        Text("Audience",style=MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("public" to "Public","followers" to "Friends","close_friends" to "Close friends").forEach{(key,label)->FilterChip(selected=audience==key,onClick={audience=key;draft=""},label={Text(label)},enabled=!busy)}}
        TextButton(onClick={picks=true},enabled=!busy){Text("Manage close friends")}
        TextButton(onClick={mentionDialog=true},enabled=!busy){Text("Mention friends (${mentions.size})")}
        Row(verticalAlignment=Alignment.CenterVertically){Text("Allow sharing",Modifier.weight(1f));Switch(share,{share=it;draft=""},enabled=!busy)}
        Row(verticalAlignment=Alignment.CenterVertically){Text("Allow resharing",Modifier.weight(1f));Switch(reshare,{reshare=it;draft=""},enabled=!busy)}
        if(busy){Text(stage);LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth())}
        if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
    }
    if(picks) AlertDialog(onDismissRequest={picks=false},title={Text("Close friends")},text={
        Column(Modifier.heightIn(max=340.dp).verticalScroll(rememberScrollState())) {
            directory.filter{it.userId in friends}.forEach{u->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(u.userId in closeFriends,{checked->scope.launch{try{repo.setCloseFriend(me.userId,u.userId,checked)}catch(e:CancellationException){throw e}catch(_:Exception){error="Could not update close friends."}}});Text(u.fullName)}}
            if(friends.isEmpty()) Text("Add friends first.")
        }
    },confirmButton={TextButton(onClick={picks=false}){Text("Done")}})
    if(mentionDialog) AlertDialog(onDismissRequest={mentionDialog=false},title={Text("Mention friends")},text={Column(Modifier.heightIn(max=340.dp).verticalScroll(rememberScrollState())){directory.filter{it.userId in friends}.forEach{u->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(u.userId in mentions,{checked->mentions=if(checked&&mentions.size<15) mentions+u.userId else mentions-u.userId;draft=""});Text(u.fullName)}}}},confirmButton={TextButton(onClick={mentionDialog=false}){Text("Done")}})
}

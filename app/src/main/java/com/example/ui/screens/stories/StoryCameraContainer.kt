package com.example.ui.screens.stories

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.view.PreviewView
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import kotlin.math.abs

private val CameraInk=Color(0xFF211B26)
private val CameraAccent=Color(0xFFFFAB91)
private val CameraGlass=Color(0xB3211B26)
internal data class StoryCameraResult(val uri:String="",val video:Boolean=false,val textMode:Boolean=false,val autoSave:Boolean=false,val tone:Int=0,val allowReplies:Boolean=true)

@Composable
internal fun StoryViewfinder(session:MediaCaptureService, permitted:Boolean, lens:Int, modifier:Modifier=Modifier, retry:Int=0) {
    val ctx=LocalContext.current; val owner=LocalLifecycleOwner.current
    val view=remember(ctx){PreviewView(ctx).apply{scaleType=PreviewView.ScaleType.FILL_CENTER;implementationMode=PreviewView.ImplementationMode.COMPATIBLE}}
    DisposableEffect(permitted,lens,owner,retry){
        if(permitted)session.bind(owner,view,lens)
        onDispose{session.release()}
    }
    if(permitted)AndroidView(factory={view}, modifier=modifier)
    else Box(modifier.background(Brush.verticalGradient(listOf(CameraInk,Color(0xFF574653)))))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StoryCameraContainer(me:UserProfile,vm:MainViewModel,onClose:()->Unit,onStory:(StoryCameraResult)->Unit,onPost:(Uri,String)->Unit,onCarousel:(List<Uri>)->Unit,initialMode:StoryCaptureMode=StoryCaptureMode.STORY){
    val ctx=LocalContext.current;val scope=rememberCoroutineScope()
    val session=remember(ctx){MediaCaptureService(ctx)}
    val prefs=remember(me.userId){ctx.getSharedPreferences("story_camera_${me.userId}",0)}
    var allowed by remember{mutableStateOf(ContextCompat.checkSelfPermission(ctx,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)}
    var lens by rememberSaveable{mutableIntStateOf(CameraSelector.LENS_FACING_BACK)}
    var cameraRetry by remember{mutableIntStateOf(0)}
    var focusSpot by remember{mutableStateOf<Offset?>(null)}
    var focusEpoch by remember{mutableIntStateOf(0)}
    LaunchedEffect(focusEpoch){if(focusEpoch>0){delay(800);focusSpot=null}}
    var mode by rememberSaveable{mutableStateOf(initialMode)}
    var tool by rememberSaveable{mutableStateOf(StoryCaptureTool.CAMERA)}
    var expanded by rememberSaveable{mutableStateOf(false)}
    var settings by remember{mutableStateOf(false)}
    var closeList by remember{mutableStateOf(false)}
    var effects by remember{mutableStateOf(false)}
    var tone by rememberSaveable{mutableIntStateOf(0)}
    var saveGallery by rememberSaveable{mutableStateOf(prefs.getBoolean("save",false))}
    var allowReplies by rememberSaveable{mutableStateOf(prefs.getBoolean("replies",true))}
    var timer by rememberSaveable{mutableIntStateOf(0)}
    var countdown by remember{mutableIntStateOf(0)}
    var layoutColumns by rememberSaveable{mutableIntStateOf(1)}
    var layoutRows by rememberSaveable{mutableIntStateOf(2)}
    var processing by remember{mutableStateOf(false)}
    val grid=remember{mutableStateListOf<Uri>()}
    var micAsked by remember{mutableStateOf(false)}
    var lastPick by rememberSaveable{mutableStateOf("")}
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->allowed=ok;if(!ok)session.message("Camera permission denied. Gallery and text stories still work.")}
    val micPermission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){ok->session.message(if(ok)"Microphone ready. Hold again to record." else "Microphone off. Hold again for silent video.")}
    LaunchedEffect(Unit){if(!allowed)permission.launch(Manifest.permission.CAMERA)}
    val busy=session.busy||processing||countdown>0
    fun story(uri:Uri?,video:Boolean,text:Boolean=false){
        onStory(StoryCameraResult(uri?.toString().orEmpty(),video,text,saveGallery,tone,allowReplies))
    }
    fun route(uri:Uri,video:Boolean){
        if(mode==StoryCaptureMode.STORY)story(uri,video)
        else if(mode==StoryCaptureMode.POST||mode==StoryCaptureMode.REELS)onPost(uri,if(video)"video" else "photo")
    }
    fun finishPhoto(uri:Uri){
        if(tool==StoryCaptureTool.GRID||tool==StoryCaptureTool.FRONT_REAR){
            grid.add(uri)
            val count=if(tool==StoryCaptureTool.FRONT_REAR)2 else layoutColumns*layoutRows
            if(grid.size<count){
                if(tool==StoryCaptureTool.FRONT_REAR)lens=if(lens==CameraSelector.LENS_FACING_BACK)CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                return
            }
            processing=true;val picks=grid.toList()
            scope.launch{
                try{route(StoryCameraMedia.collage(ctx,picks,if(tool==StoryCaptureTool.FRONT_REAR)1 else layoutColumns,if(tool==StoryCaptureTool.FRONT_REAR)2 else layoutRows),false)}
                catch(e:CancellationException){throw e}catch(_:Exception){session.message("Collage could not be created. Retake the photos.");grid.clear()}
                finally{processing=false}
            }
        }else route(uri,false)
    }
    val gallery=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){u->
        if(u!=null){
            try{ctx.contentResolver.takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){}
            lastPick=u.toString()
            val isVideo=ctx.contentResolver.getType(u)?.startsWith("video/")==true
            if(mode==StoryCaptureMode.REELS&&!isVideo)session.message("Choose a video for a clip.")
            else if((tool==StoryCaptureTool.GRID||tool==StoryCaptureTool.FRONT_REAR)&&isVideo)session.message("Choose a photo for the collage.")
            else if(isVideo)route(u,true) else finishPhoto(u)
        }
    }
    val carouselPicker=rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems=com.example.core.CarouselMediaPolicy.MAX_ITEMS)){uris->
        if(uris.isNotEmpty()&&mode==StoryCaptureMode.POST&&!busy){
            try{
                com.example.core.CarouselPreparation.selection(ctx,uris)
                uris.forEach{try{ctx.contentResolver.takePersistableUriPermission(it,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){}}
                onCarousel(uris)
            }catch(e:Exception){session.message(e.message?:"Choose 2–10 photos or videos.")}
        }
    }
    fun openGallery(){if(!busy&&mode!=StoryCaptureMode.LIVE){val kind=if(mode==StoryCaptureMode.REELS)ActivityResultContracts.PickVisualMedia.VideoOnly else if(tool==StoryCaptureTool.GRID||tool==StoryCaptureTool.FRONT_REAR)ActivityResultContracts.PickVisualMedia.ImageOnly else ActivityResultContracts.PickVisualMedia.ImageAndVideo;gallery.launch(PickVisualMediaRequest(kind))}}
    fun startRecording(loop:Boolean=false){
        if(!session.ready||busy||mode==StoryCaptureMode.LIVE)return
        val mic=ContextCompat.checkSelfPermission(ctx,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
        if(!loop&&!mic&&!micAsked){micAsked=true;micPermission.launch(Manifest.permission.RECORD_AUDIO);return}
        session.startVideo(mic&&!loop,if(loop)StoryCameraPolicy.LOOP_CAPTURE_MS else StoryCameraPolicy.MAX_CLIP_MS){u->
            if(loop){processing=true;scope.launch{
                try{route(StoryCameraMedia.boomerang(ctx,u),true)}
                catch(e:CancellationException){throw e}catch(_:Exception){session.message("Loop export failed on this device. Use normal video or Gallery.")}
                finally{processing=false}
            }}else route(u,true)
        }
    }
    fun capturePhoto(){
        if(!session.ready||busy||mode==StoryCaptureMode.LIVE)return
        if(timer==0)session.photo(::finishPhoto)
        else scope.launch{try{for(n in timer downTo 1){countdown=n;delay(1000L)};countdown=0;session.photo(::finishPhoto)}finally{countdown=0}}
    }
    fun tapShutter(){
        if(session.recordingActive){if(tool==StoryCaptureTool.HANDS_FREE||mode==StoryCaptureMode.REELS)session.stopVideo();return}
        when{tool==StoryCaptureTool.LOOP->startRecording(true)
            tool==StoryCaptureTool.HANDS_FREE||mode==StoryCaptureMode.REELS->startRecording()
            else->capturePhoto()}
    }
    fun holdShutter(){if(!busy&&tool==StoryCaptureTool.CAMERA&&mode!=StoryCaptureMode.REELS&&mode!=StoryCaptureMode.LIVE)startRecording()}
    fun releaseShutter(){if(tool==StoryCaptureTool.CAMERA&&mode!=StoryCaptureMode.REELS)session.stopVideo()}
    fun changeMode(new:StoryCaptureMode){if(!busy){mode=new;tool=StoryCaptureTool.CAMERA;grid.clear();session.message("")}}
    fun chooseTool(new:StoryCaptureTool){if(!busy&&mode==StoryCaptureMode.STORY){tool=new;grid.clear();session.message(if(new==StoryCaptureTool.FRONT_REAR)"Front + rear: capture two photos in sequence." else "")}}
    val closeAction=rememberUpdatedState{if(!busy)onClose() else if(session.recordingActive)session.stopVideo()}
    val galleryAction=rememberUpdatedState{openGallery()}
    BackHandler{closeAction.value()}
    LaunchedEffect(session.recordingActive,tool){
        if(session.recordingActive){delay(if(tool==StoryCaptureTool.LOOP)1200L else 15_000L);session.stopVideo()}
    }
    Box(Modifier.fillMaxSize().background(CameraInk)){
        StoryViewfinder(session,allowed,lens,Modifier.fillMaxSize(),retry=cameraRetry)
        if(tone==1)Box(Modifier.fillMaxSize().background(Color(0x18FFB26E)))
        if(tone==2)Box(Modifier.fillMaxSize().background(Color(0x184A8DE0)))
        // Exclusive gesture surface is behind controls, so taps on tools never trigger navigation.
        Box(Modifier.matchParentSize().pointerInput(session){
            awaitEachGesture {
                val down=awaitFirstDown(requireUnconsumed=false)
                var delta=Offset.Zero
                var multi=false
                var elapsed=0L
                do{
                    val event=awaitPointerEvent()
                    if(event.changes.count{it.pressed}>1)multi=true
                    if(multi){
                        val factor=event.calculateZoom()
                        if(factor!=1f)session.zoomBy(factor)
                    }else{
                        event.changes.firstOrNull{it.id==down.id}?.let{change->
                            delta+=change.positionChange();elapsed=change.uptimeMillis-down.uptimeMillis
                        }
                    }
                    event.changes.forEach{if(it.positionChange()!=Offset.Zero)it.consume()}
                }while(event.changes.any{it.pressed})
                if(!multi){
                    when(StoryCameraPolicy.cameraSwipe(delta.x,delta.y,82.dp.toPx())){
                        StoryCameraGesture.OPEN_GALLERY->galleryAction.value()
                        StoryCameraGesture.CLOSE_CAMERA->closeAction.value()
                        else->if(StoryCameraPolicy.isFocusTap(delta.x,delta.y,elapsed,viewConfiguration.touchSlop)&&session.focusAt(down.position.x,down.position.y)){
                            focusSpot=down.position;focusEpoch++
                        }
                    }
                }
            }
        })
        focusSpot?.let{point->
            Box(Modifier.offset{IntOffset((point.x-24.dp.toPx()).roundToInt(),(point.y-24.dp.toPx()).roundToInt())}
                .size(48.dp).border(1.5.dp,CameraAccent,RoundedCornerShape(8.dp)))
        }
        if(session.ready&&kotlin.math.abs(session.zoomRatio-1f)>.005f){
            TextButton(onClick={session.resetZoom()},modifier=Modifier.align(Alignment.TopCenter).padding(top=66.dp).background(CameraGlass,RoundedCornerShape(20.dp)).testTag("story_camera_zoom_reset")){
                Text(String.format(java.util.Locale.US,"%.1f×",session.zoomRatio),color=Color.White)
            }
        }
        if(!allowed||!session.ready){
            Column(Modifier.align(Alignment.Center).padding(24.dp).clip(RoundedCornerShape(22.dp)).background(CameraGlass).padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(if(!allowed)"Camera access is off" else if(session.error.isNotBlank())"Camera unavailable" else "Preparing your camera",color=Color.White,fontWeight=FontWeight.SemiBold)
                Text("Gallery and text stories are still available.",color=Color.White.copy(alpha=.72f),modifier=Modifier.padding(vertical=8.dp))
                if(!allowed)TextButton(onClick={permission.launch(Manifest.permission.CAMERA)}){Text("Allow camera",color=CameraAccent)}
                else if(session.error.isNotBlank())TextButton(onClick={cameraRetry++},modifier=Modifier.testTag("story_camera_retry")){Text("Retry camera",color=CameraAccent)}
                TextButton(onClick={openGallery()}){Text("Open Gallery",color=CameraAccent)}
            }
        }
        if(mode==StoryCaptureMode.LIVE){
            Surface(Modifier.align(Alignment.Center).padding(26.dp),color=CameraGlass,shape=RoundedCornerShape(24.dp)){
                Column(Modifier.padding(20.dp)){Text("Live broadcast",color=Color.White,style=MaterialTheme.typography.titleLarge);Text("Live streaming needs a configured broadcast service. No stream will start or use paid services.",color=Color.White.copy(alpha=.8f));TextButton(onClick={changeMode(StoryCaptureMode.STORY)}){Text("Back to story",color=CameraAccent)}}
            }
        }
        if(grid.isNotEmpty())Surface(Modifier.align(Alignment.CenterEnd).padding(end=12.dp),shape=RoundedCornerShape(14.dp),color=CameraGlass){Column(Modifier.padding(10.dp)){Text("${grid.size}/${if(tool==StoryCaptureTool.FRONT_REAR)2 else layoutColumns*layoutRows} captured",color=Color.White);TextButton(onClick={grid.clear()},enabled=!busy){Text("Reset",color=CameraAccent)}}}
        if(countdown>0)Text(countdown.toString(),modifier=Modifier.align(Alignment.Center),color=Color.White,style=MaterialTheme.typography.displayLarge)
        if(processing)CircularProgressIndicator(Modifier.align(Alignment.Center),color=CameraAccent)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal=14.dp,vertical=10.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                CameraPill("✕","Close story camera",!busy||session.recordingActive){closeAction.value()}
                Surface(shape=RoundedCornerShape(24.dp),color=CameraGlass){
                    Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(horizontal=10.dp)){
                        Text("For You",color=Color.White,fontWeight=FontWeight.SemiBold)
                        Text("  ·  ",color=CameraAccent)
                        TextButton(onClick={session.cycleFlash()},enabled=session.flashAvailable&&!busy,modifier=Modifier.testTag("story_flash")){
                            Text("⚡ ${session.flash.name.lowercase()}",color=if(session.flashAvailable)CameraAccent else Color.LightGray)
                        }
                    }
                }
                IconButton(onClick={settings=true},enabled=!busy,modifier=Modifier.clip(CircleShape).background(CameraGlass).testTag("story_camera_settings")){Icon(Icons.Filled.Settings,"Story camera settings",tint=Color.White)}
            }
            Spacer(Modifier.weight(1f))
            if(mode==StoryCaptureMode.STORY){
                StoryToolTray(tool,expanded,enabled=!busy,onText={story(null,false,true)},onLoop={chooseTool(StoryCaptureTool.LOOP)},onEffects={effects=!effects},onExpand={expanded=!expanded},onLayout={
                    if(tool==StoryCaptureTool.GRID){when{layoutColumns==1&&layoutRows==2->{layoutColumns=2;layoutRows=2};layoutColumns==2->{layoutColumns=1;layoutRows=3};else->{layoutColumns=1;layoutRows=2}};grid.clear()}else chooseTool(StoryCaptureTool.GRID)
                },onHandsFree={chooseTool(StoryCaptureTool.HANDS_FREE)},onDual={chooseTool(StoryCaptureTool.FRONT_REAR)},onTimer={timer=when(timer){0->3;3->10;else->0}},onNormal={chooseTool(StoryCaptureTool.CAMERA)},timer=timer,gridLabel="${layoutColumns}×${layoutRows}")
            }
            Spacer(Modifier.weight(1f))
            if(effects&&mode==StoryCaptureMode.STORY){
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).clip(RoundedCornerShape(20.dp)).background(CameraGlass).padding(8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    listOf("Natural","Apricot","Blue hour","Mono").forEachIndexed{i,name->FilterChip(selected=tone==i,onClick={tone=i;effects=false},label={Text(name)},enabled=!busy)}
                }
            }
            if(session.error.isNotBlank())Text(session.error,color=Color.White,modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(CameraGlass).padding(8.dp),style=MaterialTheme.typography.bodySmall)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(CameraGlass).padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(if(session.recordingActive)"${(session.recordedMs/1000).coerceAtMost(15)}s / ${if(tool==StoryCaptureTool.LOOP)1 else 15}s" else when(tool){StoryCaptureTool.LOOP->"Tap for a forward / reverse loop";StoryCaptureTool.HANDS_FREE->"Tap to start and stop";StoryCaptureTool.GRID,StoryCaptureTool.FRONT_REAR->"Capture each frame";else->if(mode==StoryCaptureMode.REELS)"Tap to record a clip" else "Tap photo · hold video"},color=Color.White.copy(alpha=.8f),style=MaterialTheme.typography.labelMedium)
                Row(Modifier.fillMaxWidth().padding(vertical=8.dp),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
                    Column(horizontalAlignment=Alignment.CenterHorizontally){IconButton(onClick={openGallery()},enabled=!busy&&mode!=StoryCaptureMode.LIVE,modifier=Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha=.12f)).testTag("story_gallery_button")){if(lastPick.isNotBlank())coil.compose.AsyncImage(model=Uri.parse(lastPick),contentDescription="Recent selection, open Gallery",modifier=Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Crop)else Icon(Icons.Filled.PhotoLibrary,"Open Gallery",tint=Color.White)};Text("Gallery",color=Color.White,style=MaterialTheme.typography.labelSmall)}
                    StoryShutter(enabled=allowed&&session.ready&&mode!=StoryCaptureMode.LIVE&&!processing&&countdown==0,recording=session.recordingActive,progress=(session.recordedMs.toFloat()/(if(tool==StoryCaptureTool.LOOP)1000f else 15000f)).coerceIn(0f,1f),onTap=::tapShutter,onHold=::holdShutter,onRelease=::releaseShutter)
                    Column(horizontalAlignment=Alignment.CenterHorizontally){IconButton(onClick={lens=if(lens==CameraSelector.LENS_FACING_BACK)CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK},enabled=allowed&&!busy&&mode!=StoryCaptureMode.LIVE,modifier=Modifier.size(54.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha=.12f)).testTag("story_flip_camera")){Icon(Icons.Filled.Cameraswitch,"Flip camera",tint=Color.White)};Text("Flip",color=Color.White,style=MaterialTheme.typography.labelSmall)}
                }
                if(mode==StoryCaptureMode.POST)TextButton(enabled=!busy,onClick={carouselPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))}){Text("Select multiple media",color=CameraAccent)}
                StoryModeStrip(mode,!busy,::changeMode)
            }
        }
    }
    if(settings)ModalBottomSheet(onDismissRequest={settings=false}){
        Column(Modifier.fillMaxWidth().padding(horizontal=22.dp).padding(bottom=30.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text("Story camera settings",style=MaterialTheme.typography.titleLarge)
            Row(verticalAlignment=Alignment.CenterVertically){Text("Save edited story to gallery",Modifier.weight(1f));Switch(saveGallery,{saveGallery=it;prefs.edit().putBoolean("save",it).apply()})}
            Row(verticalAlignment=Alignment.CenterVertically){Text("Allow story replies",Modifier.weight(1f));Switch(allowReplies,{allowReplies=it;prefs.edit().putBoolean("replies",it).apply()})}
            OutlinedButton(onClick={settings=false;closeList=true},modifier=Modifier.fillMaxWidth()){Text("Manage Close Friends")}
        }
    }
    if(closeList)CameraCloseFriendsSheet(me,vm){closeList=false}
}

@Composable private fun CameraPill(text:String,label:String,enabled:Boolean,onClick:()->Unit){
    FilledTonalButton(onClick=onClick,enabled=enabled,colors=ButtonDefaults.filledTonalButtonColors(containerColor=CameraGlass,contentColor=Color.White),modifier=Modifier.testTag(label)){Text(text)}
}

@Composable internal fun StoryToolTray(tool:StoryCaptureTool,expanded:Boolean,enabled:Boolean,onText:()->Unit,onLoop:()->Unit,onEffects:()->Unit,onExpand:()->Unit,onLayout:()->Unit,onHandsFree:()->Unit,onDual:()->Unit,onTimer:()->Unit,onNormal:()->Unit,timer:Int,gridLabel:String){
    Column(verticalArrangement=Arrangement.spacedBy(6.dp),modifier=Modifier.widthIn(max=154.dp).clip(RoundedCornerShape(20.dp)).background(CameraGlass).padding(6.dp)){
        @Composable fun Tool(symbol:String,label:String,active:Boolean=false,click:()->Unit){
            Row(Modifier.clip(RoundedCornerShape(13.dp)).background(if(active)CameraAccent.copy(alpha=.22f)else Color.Transparent).clickable(enabled=enabled,onClick=click).padding(horizontal=10.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                Text(symbol,color=if(active)CameraAccent else Color.White,fontWeight=FontWeight.Bold,modifier=Modifier.width(32.dp))
                if(expanded||active)Text(label,color=Color.White,style=MaterialTheme.typography.labelSmall)
            }
        }
        Tool("Aa","Text",click=onText);Tool("∞","Loop",tool==StoryCaptureTool.LOOP,onLoop);Tool("✦","Tones",click=onEffects)
        Tool(if(expanded)"⌃" else "⌄","Tools",click=onExpand)
        if(expanded){
            Tool("▦","Layout $gridLabel",tool==StoryCaptureTool.GRID,onLayout);Tool("●","Hands-free",tool==StoryCaptureTool.HANDS_FREE,onHandsFree)
            Tool("◐","Front + rear",tool==StoryCaptureTool.FRONT_REAR,onDual);Tool("◷",if(timer==0)"Timer off" else "${timer}s timer",timer>0,onTimer)
            Tool("○","Camera",tool==StoryCaptureTool.CAMERA,onNormal)
        }
    }
}

@Composable private fun StoryShutter(enabled:Boolean,recording:Boolean,progress:Float,onTap:()->Unit,onHold:()->Unit,onRelease:()->Unit){
    val tap=rememberUpdatedState(onTap);val hold=rememberUpdatedState(onHold);val release=rememberUpdatedState(onRelease);val can=rememberUpdatedState(enabled)
    Box(Modifier.size(82.dp).testTag("story_shutter").pointerInput(Unit){
        detectTapGestures(onPress={try{tryAwaitRelease()}finally{release.value()}},onLongPress={if(can.value)hold.value()},onTap={if(can.value)tap.value()})
    },contentAlignment=Alignment.Center){
        Box(Modifier.fillMaxSize().border(3.dp,if(enabled)CameraAccent else Color.Gray,CircleShape))
        if(recording)CircularProgressIndicator(progress={progress},modifier=Modifier.fillMaxSize(),color=Color.Red,strokeWidth=5.dp,trackColor=Color.Transparent)
        Box(Modifier.size(if(recording)38.dp else 62.dp).clip(if(recording)RoundedCornerShape(12.dp)else CircleShape).background(if(recording)Color.Red else if(enabled)Color.White else Color.Gray))
    }
}

@Composable private fun StoryModeStrip(mode:StoryCaptureMode,enabled:Boolean,onSelect:(StoryCaptureMode)->Unit){
    val current=rememberUpdatedState(mode);val select=rememberUpdatedState(onSelect);val can=rememberUpdatedState(enabled)
    Row(Modifier.fillMaxWidth().pointerInput(Unit){var dx=0f;detectDragGestures(onDragStart={dx=0f},onDragEnd={if(can.value&&abs(dx)>36.dp.toPx())select.value(StoryCameraPolicy.nextMode(current.value,dx))}){change,delta->change.consume();dx+=delta.x}},horizontalArrangement=Arrangement.SpaceEvenly){
        StoryCaptureMode.entries.forEach{m->Text(m.name,color=if(m==mode)CameraInk else Color.White,fontWeight=if(m==mode)FontWeight.Bold else FontWeight.Normal,style=MaterialTheme.typography.labelMedium,modifier=Modifier.clip(RoundedCornerShape(20.dp)).background(if(m==mode)CameraAccent else Color.Transparent).clickable(enabled=enabled){onSelect(m)}.padding(horizontal=10.dp,vertical=8.dp).testTag("story_mode_${m.name.lowercase()}"))}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun CameraCloseFriendsSheet(me:UserProfile,vm:MainViewModel,onDismiss:()->Unit){
    val scope=rememberCoroutineScope();val friendships by vm.friendshipsState.collectAsStateWithLifecycle();val directory by vm.directoryState.collectAsStateWithLifecycle()
    val friends=vm.friendUidsFrom(friendships);var error by remember{mutableStateOf("")}
    var retry by remember{mutableIntStateOf(0)}
    val flow=remember(me.userId,retry){vm.storyV2Repo.closeFriends(me.userId).catch{e->if(e is CancellationException)throw e;error="Could not load close friends.";emit(emptySet())}};val selected by flow.collectAsStateWithLifecycle(initialValue=emptySet())
    ModalBottomSheet(onDismissRequest=onDismiss){
        Column(Modifier.fillMaxWidth().heightIn(max=460.dp).verticalScroll(rememberScrollState()).padding(22.dp)){
            Text("Close Friends",style=MaterialTheme.typography.titleLarge)
            if(friends.isEmpty())Text("Add friends before choosing a private audience.")
            directory.filter{it.userId in friends}.forEach{user->
                Row(verticalAlignment=Alignment.CenterVertically){Checkbox(user.userId in selected,{value->scope.launch{try{vm.storyV2Repo.setCloseFriend(me.userId,user.userId,value)}catch(e:CancellationException){throw e}catch(_:Exception){error="Could not update close friends. Retry."}}});Text(user.fullName)}
            }
            if(error.isNotBlank()){Text(error,color=MaterialTheme.colorScheme.error);TextButton(onClick={error="";retry++}){Text("Reload")}}
            Button(onClick=onDismiss,modifier=Modifier.fillMaxWidth()){Text("Done")}
        }
    }
}

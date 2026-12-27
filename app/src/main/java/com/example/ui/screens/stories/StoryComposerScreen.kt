package com.example.ui.screens.stories

import android.net.Uri
import android.content.Intent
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import org.json.JSONObject
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.*
import com.example.data.model.*
import com.example.data.repository.StoryV2Repository
import com.example.ui.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.catch
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryComposerScreen(me: UserProfile, viewModel: MainViewModel, repo: StoryV2Repository, repostId: String = "", onBack: ()->Unit, onPublished: ()->Unit, initialUri:String="",initialVideo:Boolean=false,initialText:Boolean=false,autoSave:Boolean=false,initialTone:Int=0,allowReplies:Boolean=true,onPublishedForShare:(String)->Unit={onPublished()}) {
    val ctx=LocalContext.current; val scope=rememberCoroutineScope()
    var selected by rememberSaveable { mutableStateOf(initialUri) }; var video by rememberSaveable { mutableStateOf(initialVideo) }
    var capture by rememberSaveable { mutableStateOf("") }
    var videoDuration by remember(selected,video){mutableLongStateOf(0L)}
    var durationRead by remember(selected,video){mutableStateOf(false)}
    var trimStart by rememberSaveable(selected,video){mutableLongStateOf(0L)}
    var trimLength by rememberSaveable(selected,video){mutableLongStateOf(15_000L)}
    var thumbnail by remember(selected,video){mutableStateOf<Bitmap?>(null)}
    LaunchedEffect(selected,video){
        if(video&&selected.isNotBlank())videoDuration=withContext(Dispatchers.IO){
            val r=MediaMetadataRetriever();try{r.setDataSource(ctx,Uri.parse(selected));r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L}catch(_:Exception){0L}finally{r.release()}
        }
        durationRead=true
    }
    val trimWindow=com.example.core.StoryClipTrim.window(videoDuration,trimStart,trimLength)
    var audioMode by rememberSaveable(selected,video){mutableStateOf(ReelAudioMode.ORIGINAL)}
    var audioUri by rememberSaveable(selected,video){mutableStateOf("")}
    var audioStart by rememberSaveable(selected,video){mutableLongStateOf(0L)}
    var audioGain by rememberSaveable(selected,video){mutableFloatStateOf(1f)}
    var audioDuration by remember(audioUri){mutableLongStateOf(0L)}
    var audioRead by remember(audioUri){mutableStateOf(false)}
    LaunchedEffect(audioUri){
        if(audioUri.isNotBlank())audioDuration=withContext(Dispatchers.IO){
            val r=MediaMetadataRetriever();try{r.setDataSource(ctx,Uri.parse(audioUri));if(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO).equals("yes",true))r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L else 0L}catch(_:Exception){0L}finally{r.release()}
        }
        audioRead=true
    }
    val audioWindow=ReelEditPolicy.audioWindow(audioDuration,audioStart,trimWindow.second-trimWindow.first)
    val soundtrack=if(audioMode==ReelAudioMode.REPLACE)ReelEditPolicy.localAudioPreview(audioUri,audioDuration,audioStart,trimWindow.second-trimWindow.first)else null
    LaunchedEffect(selected,video,trimWindow.first){if(video&&selected.isNotBlank()){kotlinx.coroutines.delay(120);thumbnail=withContext(Dispatchers.IO){
        val r=MediaMetadataRetriever()
        try{r.setDataSource(ctx,Uri.parse(selected));if(android.os.Build.VERSION.SDK_INT>=27)r.getScaledFrameAtTime(trimWindow.first*1000L,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,360,640)else r.getFrameAtTime(trimWindow.first*1000L)}
        catch(_:Exception){null}finally{r.release()}
    }}}
    DisposableEffect(thumbnail){val bitmap=thumbnail;onDispose{bitmap?.recycle()}}
    var overlaySize by remember{mutableStateOf(IntSize.Zero)}
    var audience by rememberSaveable { mutableStateOf("followers_only") }; var fill by rememberSaveable { mutableStateOf(true) }
    var hd by rememberSaveable { mutableStateOf(true) }; var share by rememberSaveable { mutableStateOf(true) }
    var reshare by rememberSaveable { mutableStateOf(false) }; var gradient by rememberSaveable { mutableIntStateOf(0) }
    var text by rememberSaveable { mutableStateOf("") }; var x by rememberSaveable { mutableFloatStateOf(.5f) }; var y by rememberSaveable { mutableFloatStateOf(.48f) }
    var scale by rememberSaveable { mutableFloatStateOf(1f) }; var angle by rememberSaveable { mutableFloatStateOf(0f) }
    var textColor by rememberSaveable { mutableIntStateOf(android.graphics.Color.WHITE) }; var pill by rememberSaveable { mutableStateOf(true) }
    var font by rememberSaveable { mutableIntStateOf(0) }; var alignment by rememberSaveable { mutableIntStateOf(1) }
    var draft by rememberSaveable { mutableStateOf("") }
    val audioPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){try{ctx.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:SecurityException){};audioUri=uri.toString();audioStart=0L;audioMode=ReelAudioMode.REPLACE;draft=""}
    }
    var panel by rememberSaveable { mutableStateOf(StoryEditorPolicy.initialPanel(initialText,initialUri.isNotBlank(),repostId.isNotBlank())) }
    var tone by rememberSaveable { mutableIntStateOf(initialTone.coerceIn(0,3)) }
    val strokes=remember{mutableStateListOf<StoryStroke>()}
    var brush by rememberSaveable{mutableStateOf("pen")}
    var inkColor by rememberSaveable{mutableIntStateOf(android.graphics.Color.WHITE)}
    var inkWidth by rememberSaveable{mutableFloatStateOf(.009f)}
    var stickers by remember{mutableStateOf(false)}
    var interactiveKind by remember{mutableStateOf("")}
    var interactiveJson by rememberSaveable{mutableStateOf("")}
    val interactive=remember(interactiveJson){decodeStorySticker(interactiveJson)}
    var sendConfirm by remember{mutableStateOf(false)}
    val archivePrefs=remember(me.userId){ctx.getSharedPreferences("story_archive_preferences",android.content.Context.MODE_PRIVATE)}
    var archiveEnabled by rememberSaveable(me.userId){mutableStateOf(archivePrefs.getBoolean(me.userId,false))}
    var saved by remember{mutableStateOf("")}
    var layerJson by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    fun deserialize(raw:String):StoryOverlay {val j=JSONObject(raw);return StoryOverlay(j.getString("text"),j.getDouble("x").toFloat(),j.getDouble("y").toFloat(),j.getDouble("scale").toFloat(),j.getDouble("angle").toFloat(),j.getInt("color"),j.getBoolean("pill"),j.optInt("font"),j.optInt("alignment",1))}
    fun currentOverlay()=StoryOverlay(text,x,y,scale,angle,textColor,pill,font,alignment)
    fun commitLayer(){if(text.isNotBlank()&&layerJson.size<11){val o=currentOverlay();layerJson=ArrayList(layerJson+JSONObject().put("text",o.text).put("x",o.x.toDouble()).put("y",o.y.toDouble()).put("scale",o.scale.toDouble()).put("angle",o.angle.toDouble()).put("color",o.color).put("pill",o.pill).put("font",o.font).put("alignment",o.alignment).toString());text="";x=.5f;y=.48f;scale=1f;angle=0f;draft=""}}
    fun selectLayer(i:Int){val o=deserialize(layerJson[i]);layerJson=ArrayList(layerJson.filterIndexed{index,_->index!=i});commitLayer();text=o.text;x=o.x;y=o.y;scale=o.scale;angle=o.angle;textColor=o.color;pill=o.pill;font=o.font;alignment=o.alignment;draft=""}
    val layers=layerJson.map(::deserialize)
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }; var dx by rememberSaveable { mutableFloatStateOf(0f) }; var dy by rememberSaveable { mutableFloatStateOf(0f) }
    var busy by remember { mutableStateOf(false) }; var stage by remember { mutableStateOf("") }; var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf("") }
    var picks by remember { mutableStateOf(false) }; var mentions by rememberSaveable { mutableStateOf(arrayListOf<String>()) }; var mentionDialog by remember { mutableStateOf(false) }
    val refreshGeneration by viewModel.feedRefreshGeneration.collectAsStateWithLifecycle()
    var closeSyncError by remember{mutableStateOf(false)}
    val closeFlow=remember(me.userId,refreshGeneration){ repo.closeFriends(me.userId).catch{e->if(e is CancellationException)throw e;closeSyncError=true;emit(emptySet())} }
    val closeFriends by closeFlow.collectAsStateWithLifecycle(initialValue=emptySet())
    LaunchedEffect(refreshGeneration){closeSyncError=false}
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val friends=viewModel.friendUidsFrom(friendships)
    val gradients=listOf(Color(0xFF885B50) to Color(0xFFE3BA8D),Color(0xFF324B43) to Color(0xFFB4C6A0),Color(0xFF59496F) to Color(0xFFCE9CAF),Color(0xFF23272E) to Color(0xFF7C8D91))
    val palette=gradients[gradient]
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if(uri!=null){ selected=uri.toString(); video=ctx.contentResolver.getType(uri)?.startsWith("video/")==true; draft=""; error="";zoom=1f;dx=0f;dy=0f;panel="" }
    }
    val photoCam=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if(ok){selected=capture;video=false;draft="";zoom=1f;dx=0f;dy=0f;panel=""} }
    val videoCam=rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()) { ok -> if(ok){selected=capture;video=true;draft="";zoom=1f;dx=0f;dy=0f;panel=""} }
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
    suspend fun prepare():PreparedStory {
        val uri=selected.takeIf{it.isNotBlank()}?.let(Uri::parse)
        val content=if(text.isNotBlank())text else if(repostId.isNotBlank())"Shared story" else ""
        val overlays=layers+if(content.isBlank())emptyList() else listOf(currentOverlay().copy(text=content))
        return if(video&&uri!=null){
            val replacement=if(audioMode==ReelAudioMode.REPLACE){require(audioWindow!=null){"Choose an audio segment long enough for your clip"};Uri.parse(audioUri)}else null
            val originalGain=if(audioMode==ReelAudioMode.ORIGINAL)audioGain else 0f
            suspend fun export(quality:Boolean)=StoryMediaProcessor.video(ctx,uri,fill,quality,overlays,strokes.toList(),tone,trimStart,trimLength,
                originalAudioGain=originalGain,replacementAudio=replacement,replacementAudioStartMs=audioWindow?.first?:0L,replacementAudioGain=audioGain)
            try{export(hd)}
            catch(e:CancellationException){throw e}catch(e:Exception){if(!hd)throw e;stage="Retrying at 720p";hd=false;export(false)}
        }else StoryMediaProcessor.photo(ctx,uri,fill,overlays,palette.first.toArgb() to palette.second.toArgb(),zoom,dx,dy,hd,strokes.toList(),tone)
    }
    fun valid()=(!video || (selected.isNotBlank() && durationRead && videoDuration>0L && (audioMode!=ReelAudioMode.REPLACE||audioWindow!=null))) && (selected.isNotBlank()||text.isNotBlank()||layers.isNotEmpty()||strokes.isNotEmpty()||repostId.isNotBlank()||interactive!=null)
    fun saveEdited(){
        if(busy||!valid()){error="Choose media or add text first.";return}
        busy=true;stage="Saving edited media";progress=0f;error="";saved=""
        scope.launch{var prepared:PreparedStory?=null;try{val result=prepare();prepared=result;StoryCameraMedia.saveToGallery(ctx,result);saved="Saved to gallery."}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?.take(140)?:"Could not save media."}finally{prepared?.clear();busy=false}}
    }
    fun publish(target:String=audience,sendAfter:Boolean=false) {
        if(busy) return
        if(!valid()){error="Choose media or add text.";return}
        if(target!=audience){audience=target;draft=""}
        busy=true;error="";progress=0f;stage="Preparing media"
        scope.launch {
            var prepared:PreparedStory?=null
            try {
                val result=prepare()
                prepared=result
                val id=draft.ifBlank { UUID.randomUUID().toString().also { draft=it } }
                repo.createDraft(id,me,result.type,if(fill) "cover" else "contain",audience,share,reshare,result.width,result.height,result.seconds,mentions.toList(),repostId,allowReplies,interactive)
                stage="Uploading story";StoryMediaClient.upload(id,result){progress=it}
                stage="Publishing";repo.publish(id);draft="";
                if(archiveEnabled){stage="Saving private archive";try{repo.saveArchive(id)}catch(e:CancellationException){throw e}catch(_:Exception){android.widget.Toast.makeText(ctx,"Story published; archive not saved. Retry from story options.",android.widget.Toast.LENGTH_LONG).show()}}
                if(autoSave){try{StoryCameraMedia.saveToGallery(ctx,result)}catch(e:CancellationException){throw e}catch(_:Exception){android.widget.Toast.makeText(ctx,"Story published; local save failed",android.widget.Toast.LENGTH_SHORT).show()}};if(sendAfter)onPublishedForShare(id)else onPublished()
            } catch(e:CancellationException){throw e} catch(e:Exception){error=e.message?.take(180) ?: "Upload failed. Retry."}
            finally {prepared?.clear();busy=false}
        }
    }
    androidx.activity.compose.BackHandler(enabled=busy||panel.isNotBlank()){if(!busy)panel=""}
    LaunchedEffect(video,panel){if(panel.isNotBlank()&&panel !in StoryEditorPolicy.panels(video))panel=""}
    Column(Modifier.fillMaxSize().background(Color(0xFF191A20)).imePadding(),verticalArrangement=Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            TextButton(onClick={if(panel.isNotBlank())panel="" else onBack()},enabled=!busy,colors=ButtonDefaults.textButtonColors(contentColor=Color.White),modifier=Modifier.testTag("story_editor_back")){Text(if(panel.isNotBlank())"Done" else "Close")}
            Text("Story studio",color=Color.White,style=MaterialTheme.typography.titleMedium)
            TextButton(onClick={saveEdited()},enabled=!busy&&valid(),colors=ButtonDefaults.textButtonColors(contentColor=Color.White),modifier=Modifier.testTag("story_editor_save")){Text("Save")}
        }
        StoryEditingToolbar(panel,video,!busy,onSelect={panel=StoryEditorPolicy.toggle(panel,it,video)},onStickers={stickers=true;panel=""})
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal=8.dp,vertical=4.dp),contentAlignment=Alignment.Center){
            val canvasWidth=minOf(maxWidth,maxHeight*9f/16f).coerceAtLeast(1.dp)
        StoryEditorCanvas(Modifier.align(Alignment.Center).width(canvasWidth).background(Brush.linearGradient(listOf(palette.first,palette.second)))) {
            val pw=maxWidth;val ph=maxHeight
            if(selected.isNotBlank()&&!video) {
                AsyncImage(model=Uri.parse(selected),contentDescription="Selected media",colorFilter=storyToneFilter(tone),contentScale=if(fill) ContentScale.Crop else ContentScale.Fit,modifier=Modifier.fillMaxSize().graphicsLayer { scaleX=zoom;scaleY=zoom;translationX=dx*size.width;translationY=dy*size.height }.pointerInput(busy){detectTransformGestures { _,pan,z,_ -> if(!busy){zoom=(zoom*z).coerceIn(1f,3f);dx=(dx+pan.x/size.width).coerceIn(-.5f,.5f);dy=(dy+pan.y/size.height).coerceIn(-.5f,.5f);draft=""} }})
            }
            if(video&&selected.isNotBlank()) {
                if(trimWindow.second>trimWindow.first) StoryVideoPreview(selected,trimWindow.first,trimWindow.second,fill,tone,busy,panel!="draw",thumbnail,Modifier.fillMaxSize(),originalAudio=audioMode==ReelAudioMode.ORIGINAL,gain=audioGain,replacementAudio=soundtrack)
                else Box(Modifier.fillMaxSize().background(Color.Black),contentAlignment=Alignment.Center){
                    if(!durationRead) CircularProgressIndicator(color=Color.White)
                    else Text("Cannot read clip length. Choose another video from Media.",color=Color.White,modifier=Modifier.padding(16.dp))
                }
            }
            if(panel=="text") Box(Modifier.fillMaxSize().padding(start=pw*.055f,end=pw*.055f,top=ph*.14f,bottom=ph*.18f).border(1.dp,Color.White.copy(alpha=.6f),RoundedCornerShape(8.dp)))
            if(panel=="text") Text("Text safe area",color=Color.White,fontSize=10.sp,modifier=Modifier.align(Alignment.TopCenter).padding(8.dp))
            StoryInkCanvas(strokes,panel=="draw"&&!busy,brush,inkColor,inkWidth,onAdd={if(strokes.size<50){strokes.add(it);draft=""}},onErase={point->val i=strokes.indexOfLast{it.points.any{p->kotlin.math.hypot((p.x-point.x).toDouble(),(p.y-point.y).toDouble())<.055}};if(i>=0){strokes.removeAt(i);draft=""}},modifier=Modifier.matchParentSize())
            layers.forEachIndexed{i,o->
                Text(o.text,color=Color(o.color),fontSize=19.sp,fontFamily=storyFont(o.font),modifier=Modifier.offset(pw*o.x-36.dp,ph*o.y-14.dp).graphicsLayer{scaleX=o.scale;scaleY=o.scale;rotationZ=o.angle}.background(if(o.pill)Color.Black.copy(alpha=.6f)else Color.Transparent,RoundedCornerShape(8.dp)).clickable(enabled=!busy){selectLayer(i);panel="text"}.padding(5.dp))
            }
            interactive?.let{sticker->
                StoryStickerCard(sticker,0L,Modifier.align(Alignment.BottomCenter).padding(horizontal=16.dp,vertical=36.dp),onClick={if(!busy)interactiveKind=sticker.kind})
            }
            if(text.isNotBlank()) {
                Text(text,color=Color(textColor),fontSize=20.sp,fontFamily=storyFont(font),textAlign=when(alignment){0->TextAlign.Start;2->TextAlign.End;else->TextAlign.Center},modifier=Modifier.offset{IntOffset((pw.toPx()*x-overlaySize.width/2f).roundToInt(), (ph.toPx()*y-overlaySize.height/2f).roundToInt())}.onSizeChanged{overlaySize=it}.graphicsLayer{scaleX=scale;scaleY=scale;rotationZ=angle}.background(if(pill) Color.Black.copy(alpha=.6f) else Color.Transparent,RoundedCornerShape(9.dp)).padding(6.dp).pointerInput(busy){ detectTransformGestures { _,pan,z,r ->
                    if(!busy){val pos=StorySpec.clampOverlay(x+pan.x/(pw.toPx()),y+pan.y/(ph.toPx()));x=if(kotlin.math.abs(pos.first-.5f)<.025f) .5f else pos.first;y=pos.second;scale=(scale*z).coerceIn(.5f,2.5f);angle+=r;draft=""}
                } })
            }
        }
        }
        if(panel.isNotBlank())Surface(color=MaterialTheme.colorScheme.surface,shape=RoundedCornerShape(topStart=20.dp,topEnd=20.dp),modifier=Modifier.fillMaxWidth()){
            Column(Modifier.heightIn(max=230.dp).verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text(StoryEditorPolicy.label(panel),style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(1f))
                    TextButton(onClick={panel=""},enabled=!busy){Text("Done")}
                }
        if(panel=="text") {
            OutlinedTextField(text,{text=it.take(120);draft=""},label={Text("Text / emoji")},modifier=Modifier.fillMaxWidth().testTag("story_text_input"),enabled=!busy)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                gradients.forEachIndexed { i,g -> Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Brush.linearGradient(listOf(g.first,g.second))).clickable(enabled=!busy){gradient=i;draft=""}.then(if(i==gradient) Modifier.border(2.dp,Color.White,RoundedCornerShape(8.dp)) else Modifier)) }
                TextButton(onClick={val colors=listOf(android.graphics.Color.WHITE,android.graphics.Color.BLACK,0xFFFFD18B.toInt(),0xFFFF7896.toInt(),0xFF9EE3D0.toInt());textColor=colors[(colors.indexOf(textColor)+1)%colors.size];draft=""},enabled=!busy){Text("Color")}
                TextButton(onClick={pill=!pill;draft=""},enabled=!busy){Text("Pill")}
            }
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                TextButton(onClick={font=(font+1)%6;draft=""},enabled=!busy){Text(listOf("Sans","Serif","Mono","Condensed","Script","Light")[font])}
                TextButton(onClick={alignment=(alignment+1)%3;draft=""},enabled=!busy){Text(listOf("Left","Center","Right")[alignment])}
                TextButton(onClick=::commitLayer,enabled=!busy&&text.isNotBlank()&&layers.size<11){Text("Add layer")}
                TextButton(onClick={text="";draft=""},enabled=!busy&&text.isNotBlank()){Text("Clear")}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){listOf("❤️","✨","🌿","😍","🔥").forEach{emoji->TextButton(onClick={if(text.isNotBlank())commitLayer();text=emoji;pill=false;draft=""},enabled=!busy&&layers.size<11){Text(emoji)}}}
        }
        if(panel=="draw"){
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){listOf("pen","highlight","neon","eraser").forEach{b->FilterChip(selected=brush==b,onClick={brush=b},label={Text(b.replaceFirstChar{it.uppercase()})},enabled=!busy)}}
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){listOf(0xFFFFFFFF,0xFF111111,0xFFFF7896,0xFFFFD18B,0xFF9EE3D0,0xFF66A7FF).forEach{col->Box(Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color(col)).border(if(inkColor==col.toInt())3.dp else 1.dp,Color.Gray,androidx.compose.foundation.shape.CircleShape).clickable(enabled=!busy){inkColor=col.toInt()})}}
            Slider(inkWidth,{inkWidth=it},valueRange=.003f.. .035f,enabled=!busy)
            TextButton(onClick={if(strokes.isNotEmpty()){strokes.removeAt(strokes.lastIndex);draft=""}},enabled=!busy&&strokes.isNotEmpty()){Text("Undo stroke")}
        }
        if(panel=="tone") Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("Natural","Apricot","Blue hour","Mono").forEachIndexed{i,name->FilterChip(selected=tone==i,onClick={tone=i;draft=""},label={Text(name)},enabled=!busy)}}
        if(panel=="trim"&&video){
            if(videoDuration>0){
                fun seconds(ms:Long)=String.format(java.util.Locale.US,"%.1fs",ms/1000.0)
                Text("Trim clip · ${seconds(trimWindow.first)} – ${seconds(trimWindow.second)}",style=MaterialTheme.typography.titleSmall)
                val maxStart=(videoDuration-1000L).coerceAtLeast(0L)
                if(maxStart>0)Slider(value=trimWindow.first.toFloat(),onValueChange={trimStart=it.toLong();draft=""},valueRange=0f..maxStart.toFloat(),enabled=!busy)
                val maxLength=minOf(15_000L,videoDuration-trimWindow.first)
                if(maxLength>1000L){
                    Text("Length: ${seconds(trimWindow.second-trimWindow.first)}")
                    Slider(value=(trimWindow.second-trimWindow.first).toFloat(),onValueChange={trimLength=it.toLong();draft=""},valueRange=1000f..maxLength.toFloat(),enabled=!busy)
                }
                Text("Selected segment only · maximum 15 seconds. Lower quality is used if HD export fails.",style=MaterialTheme.typography.bodySmall)
            }else Text(if(durationRead) "Cannot read video duration. Choose another clip." else "Reading video duration…",style=MaterialTheme.typography.bodySmall)
        }
                if(panel=="sound"&&video){
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        listOf(ReelAudioMode.ORIGINAL to "Original",ReelAudioMode.MUTED to "Mute",ReelAudioMode.REPLACE to "Replace").forEach{(mode,label)->
                            FilterChip(selected=audioMode==mode,onClick={audioMode=mode;draft=""},enabled=!busy,label={Text(label)})
                        }
                    }
                    if(audioMode==ReelAudioMode.REPLACE){
                        OutlinedButton(onClick={audioPicker.launch(arrayOf("audio/*"))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(audioUri.isBlank())"Choose audio file" else "Change audio")}
                        Text("Select audio you own or have permission to share. Replaces original sound in the exported story.",style=MaterialTheme.typography.bodySmall)
                        if(audioUri.isNotBlank()){
                            if(audioWindow==null)Text(if(!audioRead)"Reading audio…" else "Audio needs to be at least as long as the selected clip.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                            else{
                                Text("Start at "+String.format(java.util.Locale.US,"%.1fs",audioWindow.first/1000.0))
                                val maxAudioStart=audioDuration-(trimWindow.second-trimWindow.first)
                                if(maxAudioStart>0)Slider(audioWindow.first.toFloat(),{audioStart=it.toLong();draft=""},valueRange=0f..maxAudioStart.toFloat(),enabled=!busy)
                                Text("Turn Sound on to audition the selected soundtrack; Save exports the selection.",style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if(audioMode!=ReelAudioMode.MUTED){
                        Text("Volume · "+(audioGain*100).toInt()+"%")
                        Slider(audioGain,{audioGain=it;draft=""},valueRange=0f..1f,enabled=!busy)
                    }
                }
                if(panel=="media"){
        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick={picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))},enabled=!busy){Text("Gallery")}
            OutlinedButton(onClick={camera(false)},enabled=!busy){Text("Camera")}
            OutlinedButton(onClick={camera(true)},enabled=!busy){Text("Video")}
        }
        Row(verticalAlignment=Alignment.CenterVertically){Text("Fill media",Modifier.weight(1f));Switch(fill,{fill=it;draft=""},enabled=!busy)}
        Row(verticalAlignment=Alignment.CenterVertically){Text("1080 × 1920 HD (more data)",Modifier.weight(1f));Switch(hd,{hd=it;draft=""},enabled=!busy)}
                }
                if(panel=="privacy"){
        interactive?.let{sticker->Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Text("Interactive: "+sticker.kind.replaceFirstChar{it.uppercase()},Modifier.weight(1f))
            TextButton(onClick={interactiveKind=sticker.kind},enabled=!busy){Text("Edit")}
            TextButton(onClick={interactiveJson="";draft=""},enabled=!busy){Text("Remove")}
        }}
        Text("Audience",style=MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("public" to "Public","followers_only" to "Followers","followers" to "Friends","close_friends" to "Close friends").forEach{(key,label)->FilterChip(selected=audience==key,onClick={audience=key;draft=""},label={Text(label)},enabled=!busy)}}
        TextButton(onClick={picks=true},enabled=!busy){Text("Manage close friends")}
        TextButton(onClick={mentionDialog=true},enabled=!busy){Text("Mention friends (${mentions.size})")}
        Row(verticalAlignment=Alignment.CenterVertically){Text("Allow sharing",Modifier.weight(1f));Switch(share,{share=it;draft=""},enabled=!busy)}
        Row(verticalAlignment=Alignment.CenterVertically){Text("Allow resharing",Modifier.weight(1f));Switch(reshare,{reshare=it;draft=""},enabled=!busy)}
        Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Save private story archive");Text("Keep a private media copy for 30 days",style=MaterialTheme.typography.bodySmall)};Switch(archiveEnabled,{archiveEnabled=it;archivePrefs.edit().putBoolean(me.userId,it).apply()},enabled=!busy)}
                }
            }
        }
        Surface(color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
            Column(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                if(saved.isNotBlank())Text(saved,color=MaterialTheme.colorScheme.primary)
                if(busy){Text(stage,style=MaterialTheme.typography.bodySmall);LinearProgressIndicator(progress={progress},modifier=Modifier.fillMaxWidth())}
                if(error.isNotBlank()){Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall,maxLines=3);if(draft.isNotBlank())TextButton(onClick={draft="";error=""},enabled=!busy){Text("Start a new upload")}}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    Button(onClick={publish(audience)},enabled=!busy&&valid()&&(audience!="close_friends"||!closeSyncError),modifier=Modifier.weight(1f).testTag("story_publish_primary")){Text("Your Story",maxLines=1)}
                    FilledTonalButton(onClick={publish("close_friends")},enabled=!busy&&valid()&&!closeSyncError,modifier=Modifier.weight(1.15f).testTag("story_publish_close_friends")){Text("Close Friends",maxLines=1)}
                    OutlinedButton(onClick={sendConfirm=true},enabled=!busy&&valid()&&share,modifier=Modifier.testTag("story_publish_send")){Text("Send")}
                }
            }
        }
    }
    if(stickers)StickerSheet(onDismiss={stickers=false},onMention={stickers=false;mentionDialog=true},onLabel={label->if(layers.size<11){if(text.isNotBlank())commitLayer();text=label.take(120);pill=true;draft="";panel="text"};stickers=false},onInteractive={kind->stickers=false;interactiveKind=kind})
    if(interactiveKind.isNotBlank())ConfigureStorySticker(interactiveKind,interactive?.takeIf{it.kind==interactiveKind},onDismiss={interactiveKind=""},onSave={sticker->interactiveJson=encodeStorySticker(sticker);interactiveKind="";draft=""})
    if(sendConfirm)AlertDialog(onDismissRequest={sendConfirm=false},title={Text("Publish and send?")},text={Text("Publish to the selected audience, then choose recipients who can view this story.")},confirmButton={TextButton(onClick={sendConfirm=false;publish(audience,true)}){Text("Continue")}},dismissButton={TextButton(onClick={sendConfirm=false}){Text("Cancel")}})
    if(picks) AlertDialog(onDismissRequest={picks=false},title={Text("Close friends")},text={
        Column(Modifier.heightIn(max=340.dp).verticalScroll(rememberScrollState())) {
            directory.filter{it.userId in friends}.forEach{u->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(u.userId in closeFriends,{checked->scope.launch{try{repo.setCloseFriend(me.userId,u.userId,checked)}catch(e:CancellationException){throw e}catch(_:Exception){error="Could not update close friends."}}});Text(u.fullName)}}
            if(friends.isEmpty()) Text("Add friends first.")
        }
    },confirmButton={TextButton(onClick={picks=false}){Text("Done")}})
    if(mentionDialog) AlertDialog(onDismissRequest={mentionDialog=false},title={Text("Mention friends")},text={Column(Modifier.heightIn(max=340.dp).verticalScroll(rememberScrollState())){directory.filter{it.userId in friends}.forEach{u->Row(verticalAlignment=Alignment.CenterVertically){Checkbox(u.userId in mentions,{checked->mentions=ArrayList(if(checked&&mentions.size<15) mentions+u.userId else mentions-u.userId);if(checked&&layers.size<11&&u.username.isNotBlank()){if(text.isNotBlank())commitLayer();text="@"+u.username;panel="text";pill=true};draft=""});Text(u.fullName)}}}},confirmButton={TextButton(onClick={mentionDialog=false}){Text("Done")}})
}

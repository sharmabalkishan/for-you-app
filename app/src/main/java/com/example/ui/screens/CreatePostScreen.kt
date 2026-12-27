package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FeedMediaPolicy
import com.example.core.CarouselMediaPolicy
import com.example.core.CarouselPreparation
import com.example.core.PreparedCarouselItem
import com.example.core.ManagedUploadPolicy
import com.example.core.ManagedResetResult
import com.example.core.MediaUtils
import com.example.core.ReelCover
import com.example.core.ReelEditSettings
import com.example.core.ReelEditPolicy
import com.example.core.ReelAudioMode
import com.example.core.StoryMediaProcessor
import com.example.core.PreparedStory
import com.example.core.PostPhotoEditor
import com.example.core.PostPhotoEdits
import com.example.core.PostPhotoTone
import com.example.core.StoryOverlay
import com.example.ui.screens.reels.ReelEditorPanel
import com.example.ui.screens.stories.StoryCameraMedia
import com.example.data.model.DirectoryEntry
import com.example.data.model.ShayariCategories
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import com.example.ui.theme.SoftLoveBackground
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveLightPink
import com.example.ui.theme.SoftLoveSecondaryText
import kotlinx.coroutines.launch

private data class SelectedMediaItem(
    val uri: Uri,
    val originalDataUri: String,
    val dataUri: String = originalDataUri,
    val edits: PostPhotoEdits = PostPhotoEdits()
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreatePostScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    initialMediaUris: List<Uri> = emptyList(),
    initialMediaType: String = "photo",
    onBack: () -> Unit,
    onPublished: () -> Unit = onBack
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val friendUids = remember(friendships, me.userId) {
        viewModel.friendUidsFrom(friendships)
    }

    val mediaItems = remember { mutableStateListOf<SelectedMediaItem>() }
    var selectedVideoUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var selectedReelPhoto by rememberSaveable { mutableStateOf(false) }
    var uploadId by rememberSaveable { mutableStateOf("") }
    var carouselUris by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var carouselUploadId by rememberSaveable { mutableStateOf("") }
    var preparedCarousel by remember(carouselUris){mutableStateOf<List<PreparedCarouselItem>?>(null)}
    DisposableEffect(preparedCarousel){val prepared=preparedCarousel;onDispose{prepared?.forEach{it.file.delete()}}}
    val carouselInputs=remember(carouselUris){runCatching{CarouselPreparation.selection(context,carouselUris.map(Uri::parse))}.getOrDefault(emptyList())}
    val carouselMode=carouselUris.isNotEmpty()||carouselUploadId.isNotBlank()
    val clipMode=selectedVideoUri!=null||uploadId.isNotBlank()
    var loadingInitialMedia by remember { mutableStateOf(false) }

    val taggedUsers = remember { mutableStateListOf<DirectoryEntry>() }
    var showTagDialog by remember { mutableStateOf(false) }
    var tagSearchQuery by remember { mutableStateOf("") }

    var caption by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var tagQuery by remember{mutableStateOf("")}
    var tags by remember{mutableStateOf(setOf<String>())}
    var audience by rememberSaveable { mutableStateOf("friends") }
    var postType by rememberSaveable { mutableStateOf("post") }
    var shayariCategory by rememberSaveable { mutableStateOf(ShayariCategories.first()) }
    var publishing by remember { mutableStateOf(false) }
    var preparing by remember{mutableStateOf(false)}
    var savingVideo by remember{mutableStateOf(false)}
    var selectingCover by remember{mutableStateOf(false)}
    var photoEditing by remember { mutableStateOf(false) }
    var editingPhotoIndex by remember { mutableStateOf(0) }
    val processing=publishing||preparing||savingVideo||selectingCover||photoEditing
    BackHandler(processing) { }
    var uploadProgress by remember{mutableStateOf(0f)}
    var videoDuration by remember(selectedVideoUri,selectedReelPhoto){mutableStateOf(0L)}
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var reelEdits by remember(selectedVideoUri,selectedReelPhoto){mutableStateOf(if(selectedReelPhoto)ReelEditPolicy.photoSettings()else ReelEditSettings())}
    var preparedClip by remember(selectedVideoUri){mutableStateOf<PreparedStory?>(null)}
    var coverDataUri by remember(selectedVideoUri){mutableStateOf("")}
    DisposableEffect(preparedClip){ val prepared=preparedClip;onDispose{prepared?.clear()} }
    var replacementDuration by remember(reelEdits.audioUri){mutableStateOf(0L)}
    LaunchedEffect(reelEdits.audioUri){
        if(reelEdits.audioUri.isNotBlank())replacementDuration=withContext(Dispatchers.IO){
            val r=android.media.MediaMetadataRetriever()
            try{r.setDataSource(context,Uri.parse(reelEdits.audioUri));r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L}
            catch(e:CancellationException){throw e}catch(_:Exception){0L}finally{r.release()}
        }
    }
    var poster by remember(selectedVideoUri){mutableStateOf<android.graphics.Bitmap?>(null)}
    val window=ReelEditPolicy.window(videoDuration,reelEdits.startMs,reelEdits.lengthMs,reelEdits.speed)
    val videoReady=ReelEditPolicy.ready(videoDuration,replacementDuration,reelEdits)
    LaunchedEffect(selectedVideoUri,selectedReelPhoto){
        val uri=selectedVideoUri?:return@LaunchedEffect
        if(selectedReelPhoto)return@LaunchedEffect
        videoDuration=withContext(Dispatchers.IO){val r=android.media.MediaMetadataRetriever();try{r.setDataSource(context,uri);r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L}catch(_:Exception){0L}finally{r.release()}}
    }
    LaunchedEffect(selectedVideoUri,selectedReelPhoto,window.startMs){
        val uri=selectedVideoUri?:return@LaunchedEffect;delay(120)
        if(selectedReelPhoto){
            try {
                poster=StoryMediaProcessor.photoPoster(context,uri)
                videoDuration=ReelEditPolicy.MAX_OUTPUT_MS
            }catch(e:CancellationException){throw e}catch(_:Exception){
                poster=null;videoDuration=0L;errorMsg="Could not read the photo. Select another image."
            }
            return@LaunchedEffect
        }
        poster=withContext(Dispatchers.IO){val r=android.media.MediaMetadataRetriever();try{r.setDataSource(context,uri);if(android.os.Build.VERSION.SDK_INT>=27)r.getScaledFrameAtTime(window.startMs*1000L,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,360,640)else r.getFrameAtTime(window.startMs*1000L)}catch(_:Exception){null}finally{r.release()}}
    }
    DisposableEffect(poster){val bitmap=poster;onDispose{bitmap?.recycle()}}
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    fun resetDraft(carousel:Boolean){
        if(publishing||preparing||savingVideo||selectingCover||photoEditing||loadingInitialMedia)return
        val id=if(carousel)carouselUploadId else uploadId
        if(id.isBlank())return
        preparing=true
        scope.launch{
            try{
                val outcome=viewModel.socialRepo.abandonManagedVideo(id)
                when(outcome){
                    ManagedResetResult.ALREADY_PUBLISHED->{viewModel.showToast("This post was already published.");onPublished()}
                    ManagedResetResult.CLEARED,ManagedResetResult.CLEANUP_PENDING->{
                        if(carousel){carouselUploadId="";preparedCarousel=null}
                        else{uploadId="";preparedClip=null;coverDataUri=""}
                        errorMsg=null
                        if(outcome==ManagedResetResult.CLEANUP_PENDING)
                            viewModel.showToast("Draft cancelled. Finish storage cleanup in Settings after 3 minutes.")
                        else viewModel.showToast("Draft cleared.")
                    }
                }
            }catch(e:CancellationException){throw e}catch(_:Exception){errorMsg="Could not reset upload. Retry."}
            finally{preparing=false}
        }
    }
    suspend fun prepareReel():PreparedStory {
        preparedClip?.let{if(it.media.exists())return it}
        val uri=selectedVideoUri?:error("Select a photo or video")
        check(videoReady){"Choose a valid clip and audio first"}
        val edits=reelEdits
        val overlays=if(edits.text.isBlank())emptyList()else listOf(StoryOverlay(text=edits.text,y=edits.textPosition.y,color=edits.textColor,pill=edits.textPill,font=edits.font))
        val result=if(selectedReelPhoto)StoryMediaProcessor.photoReel(context,uri,edits,overlays)else StoryMediaProcessor.video(context,uri,edits.fill,false,overlays=overlays,tone=edits.tone,
            trimStartMs=edits.startMs,trimLengthMs=edits.lengthMs,speed=edits.speed,
            originalAudioGain=if(edits.audioMode==ReelAudioMode.ORIGINAL)edits.audioGain else 0f,
            replacementAudio=if(edits.audioMode==ReelAudioMode.REPLACE)Uri.parse(edits.audioUri)else null,
            replacementAudioStartMs=edits.audioStartMs,replacementAudioGain=edits.audioGain)
        preparedClip=result
        return result
    }
    fun renderReel(){
        if(processing||!videoReady)return
        preparing=true;errorMsg=null
        scope.launch{try{prepareReel()}
            catch(e:CancellationException){throw e}catch(e:Exception){errorMsg=e.message?.take(180)?:"Preview export failed. Try a shorter clip."}
            finally{preparing=false}}
    }
    fun selectCover(timeMs:Long){
        val rendered=preparedClip?:return
        if(processing||uploadId.isNotBlank())return
        selectingCover=true;errorMsg=null
        scope.launch{try{coverDataUri=ReelCover.fromRenderedVideo(rendered.media,timeMs)}
            catch(e:CancellationException){throw e}catch(_:Exception){errorMsg="Could not select this cover. Try another frame."}
            finally{selectingCover=false}}
    }
    fun saveReel(){
        val rendered=preparedClip?:return
        if(processing)return
        savingVideo=true;errorMsg=null
        scope.launch{try{StoryCameraMedia.saveToGallery(context,rendered);viewModel.showToast("Edited video saved to gallery")}
            catch(e:CancellationException){throw e}catch(_:Exception){errorMsg="Could not save video to this device."}
            finally{savingVideo=false}}
    }

    suspend fun addAndCompressUri(uri: Uri) {
        if (mediaItems.size >= 3) {
            viewModel.showToast("Up to 3 photos per post.")
            return
        }
        val res = MediaUtils.compressUriToDataUri(context, uri, maxDimension = 720, quality = 72)
        res.onSuccess { dataUri ->
            mediaItems.add(SelectedMediaItem(uri = uri, originalDataUri = dataUri))
        }.onFailure {
            errorMsg = "Could not process selected photo."
        }
    }

    fun editPhoto(item: SelectedMediaItem, next: PostPhotoEdits) {
        if (photoEditing || publishing || preparing || savingVideo || selectingCover || loadingInitialMedia || carouselMode || clipMode) return
        if (item.edits == next || mediaItems.none { it === item }) return
        photoEditing = true
        errorMsg = null
        scope.launch {
            try {
                val editedDataUri = PostPhotoEditor.render(item.originalDataUri, next)
                // Resolve the current item again after the async work. A stale index must never
                // overwrite a replacement or crash after deletion.
                val currentIndex = mediaItems.indexOfFirst { it === item }
                if (currentIndex >= 0) {
                    mediaItems[currentIndex] = item.copy(dataUri = editedDataUri, edits = next)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMsg = e.localizedMessage?.take(160) ?: "Could not edit this photo. Your previous edit is kept."
            } finally {
                photoEditing = false
            }
        }
    }

    fun removePhoto(item: SelectedMediaItem) {
        if (photoEditing || publishing || preparing || savingVideo || selectingCover || loadingInitialMedia) return
        val index = mediaItems.indexOfFirst { it === item }
        if (index < 0) return
        mediaItems.removeAt(index)
        editingPhotoIndex = editingPhotoIndex.coerceIn(0, mediaItems.lastIndex.coerceAtLeast(0))
    }

    fun selectCarousel(uris:List<Uri>){
        if(uris.isEmpty()||photoEditing||processing||uploadId.isNotBlank()||carouselUploadId.isNotBlank())return
        try {
            val inputs=CarouselPreparation.selection(context,uris)
            inputs.forEach { try{context.contentResolver.takePersistableUriPermission(it.uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){} }
            mediaItems.clear();selectedVideoUri=null;selectedReelPhoto=false;preparedClip=null;coverDataUri=""
            carouselUris=ArrayList(inputs.map{it.uri.toString()});errorMsg=null
        } catch(e:Exception){errorMsg=e.message?.take(180)?:"Choose valid photos and videos."}
    }
    LaunchedEffect(initialMediaUris, initialMediaType) {
        if (carouselMode||clipMode||initialMediaUris.isEmpty()) return@LaunchedEffect
        if (initialMediaType == "carousel") selectCarousel(initialMediaUris)
        else if (initialMediaType == "video" || initialMediaType == "reel_photo") {
            selectedReelPhoto = initialMediaType == "reel_photo"
            selectedVideoUri = initialMediaUris.first()
        } else {
            loadingInitialMedia = true
            initialMediaUris.take(3).forEach { uri ->
                if (mediaItems.none { it.uri == uri }) {
                    addAndCompressUri(uri)
                }
            }
            loadingInitialMedia = false
        }
    }

    val carouselPicker=rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems=CarouselMediaPolicy.MAX_ITEMS)){uris->
        if(uris.isNotEmpty())selectCarousel(uris)
    }
    val videoPicker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){uri->
        if(uri!=null&&!photoEditing&&!processing&&!carouselMode&&uploadId.isBlank()){
            try{context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)}catch(_:Exception){}
            val sourceType=ReelEditPolicy.sourceType(context.contentResolver.getType(uri))
            if(sourceType==null){errorMsg="Choose a supported photo or video.";return@rememberLauncherForActivityResult}
            mediaItems.clear();selectedReelPhoto=sourceType=="reel_photo";selectedVideoUri=uri
            reelEdits=if(selectedReelPhoto)ReelEditPolicy.photoSettings()else ReelEditSettings()
            preparedClip=null;coverDataUri="";errorMsg=null
        }
    }
    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 3)
    ) { uris ->
        scope.launch {
            if(photoEditing||processing||carouselMode||uploadId.isNotBlank()||loadingInitialMedia||uris.isEmpty())return@launch
            selectedVideoUri=null;selectedReelPhoto=false
            loadingInitialMedia=true
            try{uris.distinct().filter{uri->mediaItems.none{it.uri==uri}}.take((3-mediaItems.size).coerceAtLeast(0)).forEach{addAndCompressUri(it)}}
            finally{loadingInitialMedia=false}
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null && !photoEditing && !processing && !carouselMode && uploadId.isBlank() && !loadingInitialMedia) {
            scope.launch {
                selectedVideoUri=null;selectedReelPhoto=false;loadingInitialMedia=true
                try{addAndCompressUri(uri)}finally{loadingInitialMedia=false}
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && !photoEditing && !processing && uploadId.isBlank() && !carouselMode && !loadingInitialMedia) {
            val uri = MediaUtils.createCameraImageUri(context)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            viewModel.showToast("Camera permission is needed to take a photo.")
        }
    }

    val availableTagCandidates = remember(directory, friendUids, me.userId, tagSearchQuery) {
        val q = tagSearchQuery.trim().lowercase()
        directory
            .filter { it.userId != me.userId }
            .filter {
                q.isEmpty() ||
                    it.fullName.lowercase().contains(q) ||
                    it.username.lowercase().contains(q)
            }
            .sortedWith(
                compareByDescending<DirectoryEntry> { it.userId in friendUids }
                    .thenBy { it.fullName.lowercase() }
            )
    }

    fun buildFinalCaption(): String {
        val base = caption.trim()
        val handles = taggedUsers
            .map { "@${it.username.ifBlank { it.fullName.replace(" ", "") }}" }
            .distinct()
            .filter { handle -> !base.contains(handle, ignoreCase = true) }
        return when {
            handles.isEmpty() -> base
            base.isEmpty() -> "with ${handles.joinToString(", ")}"
            else -> "$base\nwith ${handles.joinToString(", ")}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFFFFF2F7), Color(0xFFF4F0FF), Color(0xFFFFF7ED))))
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top bar
        Surface(color = Color(0xFFFFFBFD), shadowElevation = 2.dp, border = BorderStroke(1.dp, Color(0xFFF2DCE5))) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = !processing,
                    modifier = Modifier.testTag("new_post_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SoftLoveDarkText)
                }
                Text(
                    text = if(carouselMode)"New Carousel" else if(clipMode)"New Reel" else "New Post",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SoftLoveDarkText,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = !processing && !loadingInitialMedia && (if(carouselMode)carouselUploadId.isNotBlank()||CarouselMediaPolicy.validKinds(carouselInputs.map{it.kind})
                        else if(clipMode) uploadId.isNotBlank()||videoReady else
                        FeedMediaPolicy.hasSupportedMedia("photo", mediaItems.map { it.dataUri })),
                    onClick = {
                        if(publishing||preparing||savingVideo||selectingCover||photoEditing||loadingInitialMedia)return@Button
                        publishing = true
                        errorMsg = null
                        val finalCaption = buildFinalCaption()
                        scope.launch {
                            val targetAudience=if(postType=="shayari"&&audience=="friends")"public" else audience
                            var recovered=false
                            val res=try{
                                if(carouselMode){
                                    uploadProgress=0f
                                    val previous=carouselUploadId
                                    if(previous.isNotBlank()&&viewModel.socialRepo.managedUploadPublished(previous,true)){
                                        recovered=true;Result.success(previous)
                                    }else{
                                        val cached=preparedCarousel?.takeIf{it.isNotEmpty()&&it.all{item->item.file.isFile&&item.file.length()>0}}
                                        check(ManagedUploadPolicy.canRetryWithPreparedBytes(previous,cached!=null)){"Prepared media is no longer available. Reset this draft before retrying."}
                                        val prepared=cached?:CarouselPreparation.prepare(context,carouselInputs){uploadProgress=it*.55f}.also{preparedCarousel=it}
                                        uploadProgress=.55f
                                        val id=previous.ifBlank{java.util.UUID.randomUUID().toString().also{carouselUploadId=it}}
                                        viewModel.socialRepo.createManagedCarouselPost(me,id,prepared,finalCaption,location,targetAudience,postType,
                                            if(postType=="shayari")shayariCategory else "",tags.toList()){uploadProgress=.55f+it*.45f}
                                    }
                                }else if(clipMode){
                                    uploadProgress=0f
                                    val previous=uploadId
                                    if(previous.isNotBlank()&&viewModel.socialRepo.managedUploadPublished(previous,false)){
                                        recovered=true;Result.success(previous)
                                    }else{
                                        check(ManagedUploadPolicy.canRetryWithPreparedBytes(previous,preparedClip?.media?.isFile==true)){"Prepared clip is no longer available. Reset this draft before retrying."}
                                        val result=prepareReel()
                                        val id=previous.ifBlank{java.util.UUID.randomUUID().toString().also{uploadId=it}}
                                        viewModel.socialRepo.createManagedVideoPost(me,id,result,finalCaption,location,targetAudience,postType,
                                            if(postType=="shayari")shayariCategory else "",tags.toList(),coverDataUri){uploadProgress=it}
                                    }
                                }else viewModel.socialRepo.createPost(
                                    me=me,caption=finalCaption,mediaDataUris=mediaItems.map{it.dataUri},mediaType="photo",location=location,
                                    audience=targetAudience,postType=postType,category=if(postType=="shayari")shayariCategory else "",taggedUserIds=tags.toList()
                                )
                            }catch(e:CancellationException){throw e}catch(e:Exception){Result.failure(e)}
                            publishing = false
                            res.onSuccess {
                                viewModel.showToast(if(recovered)"This post was already published." else if (postType == "shayari") "Shayari shared!" else "Post shared!")
                                onPublished()
                            }.onFailure {
                                errorMsg = it.localizedMessage ?: "Upload failed. Tap Share to retry."
                            }
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SoftLoveDeepPink),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .testTag("publish_post_button")
                ) {
                    Text(
                        text = if (publishing) "Sharing..." else "Share",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (processing || loadingInitialMedia) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = SoftLoveDeepPink,
                trackColor = SoftLoveLightPink
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero media preview (captured photo / selected gallery media)
            TextButton(onClick={carouselPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))},
                enabled=!processing&&!loadingInitialMedia&&uploadId.isBlank()&&carouselUploadId.isBlank(),modifier=Modifier.testTag("pick_carousel_media")){
                Text(if(carouselMode)"Replace selected media" else "Create carousel (2–10 photos / videos)")
            }
            if(!carouselMode&&!clipMode) TextButton(onClick={videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))},enabled=!processing&&!loadingInitialMedia,modifier=Modifier.testTag("pick_reel_media")){Text("Create Reel (photo or video)")}
            if(carouselMode){
                if(carouselInputs.isEmpty())Text("Selected media is no longer readable. Reset and select again.",color=SoftLoveDeepPink)
                else CarouselEditorPanel(carouselInputs,!processing&&carouselUploadId.isBlank(),
                    onMove={from,to->carouselUris=ArrayList(carouselUris.toMutableList().apply{add(to,removeAt(from))})},
                    onRemove={index->carouselUris=ArrayList(carouselUris.toMutableList().apply{removeAt(index)})},
                    onExit={carouselUris=arrayListOf();errorMsg=null})
                if(publishing){LinearProgressIndicator(progress={uploadProgress},modifier=Modifier.fillMaxWidth());Text("Preparing and uploading carousel…")}
                if(carouselUploadId.isNotBlank())TextButton(onClick={resetDraft(true)},enabled=!processing){Text("Reset incomplete carousel upload")}
                if(carouselInputs.isEmpty()&&carouselUploadId.isBlank())TextButton(enabled=!processing,onClick={carouselUris=arrayListOf();errorMsg=null}){Text("Clear selection")}
            } else if (loadingInitialMedia && mediaItems.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SoftLoveBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = SoftLoveDeepPink, strokeWidth = 2.5.dp)
                            Text("Preparing your photo...", style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                        }
                    }
                }
            } else if (mediaItems.isNotEmpty()) {
                if (mediaItems.size == 1) {
                    val item = mediaItems.first()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                    ) {
                        MediaImage(
                            mediaUrl = item.dataUri,
                            contentDescription = "Selected post photo",
                            modifier = Modifier.fillMaxSize()
                        )
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { editPhoto(item, item.edits.rotateClockwise()) },
                                enabled = !processing && !loadingInitialMedia,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .testTag("rotate_photo_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate photo", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { removePhoto(item) },
                                enabled = !processing && !loadingInitialMedia,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .testTag("remove_photo_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Remove photo", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(mediaItems) { idx, item ->
                            Box(
                                modifier = Modifier
                                    .size(180.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                            ) {
                                MediaImage(
                                    mediaUrl = item.dataUri,
                                    contentDescription = "Selected photo ${idx + 1}",
                                    modifier = Modifier.fillMaxSize()
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f))
                                            .clickable(enabled = !processing && !loadingInitialMedia) {
                                                editingPhotoIndex = idx
                                                editPhoto(item, item.edits.rotateClockwise())
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.55f))
                                            .clickable(enabled = !processing && !loadingInitialMedia) { removePhoto(item) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove", tint = Color.White, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                val currentPhotoIndex = editingPhotoIndex.coerceIn(0, mediaItems.lastIndex)
                val editedPhoto = mediaItems[currentPhotoIndex]
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Edit photo ${currentPhotoIndex + 1}", style = MaterialTheme.typography.titleMedium, color = SoftLoveDarkText)
                    if (mediaItems.size > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            mediaItems.indices.forEach { index ->
                                FilterChip(
                                    selected = currentPhotoIndex == index,
                                    onClick = { editingPhotoIndex = index },
                                    label = { Text("Photo ${index + 1}") },
                                    enabled = !processing && !loadingInitialMedia,
                                    modifier = Modifier.testTag("edit_photo_${index + 1}")
                                )
                            }
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PostPhotoTone.entries) { tone ->
                            FilterChip(
                                selected = editedPhoto.edits.tone == tone,
                                onClick = { editPhoto(editedPhoto, editedPhoto.edits.copy(tone = tone)) },
                                label = { Text(tone.label) },
                                enabled = !processing && !loadingInitialMedia,
                                modifier = Modifier.testTag("post_photo_filter_${tone.name.lowercase()}")
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = { editPhoto(editedPhoto, editedPhoto.edits.rotateClockwise()) },
                            enabled = !processing && !loadingInitialMedia,
                            modifier = Modifier.testTag("edit_photo_rotate")
                        ) { Text("Rotate 90°") }
                        TextButton(
                            onClick = { editPhoto(editedPhoto, PostPhotoEdits()) },
                            enabled = !processing && !loadingInitialMedia && !editedPhoto.edits.isOriginal,
                            modifier = Modifier.testTag("edit_photo_reset")
                        ) { Text("Reset edits") }
                    }
                    Text(
                        if (photoEditing) "Applying edit…" else "The edited photo you see is the photo shared. Reset restores your original selection.",
                        style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText
                    )
                }
            } else if (selectedVideoUri != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFFFFF4F8),
                    border = BorderStroke(1.dp, SoftLoveDeepPink.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SoftLoveLightPink),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = null, tint = SoftLoveDeepPink)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if(selectedReelPhoto)"Photo selected for Reel" else "Video selected", style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText, fontWeight = FontWeight.SemiBold)
                            Text(
                                if(selectedReelPhoto)"Turn this photo into a shareable 1–15 second MP4 Reel." else "Publish a short MP4 clip (up to 15 seconds) using the selected audience.",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftLoveSecondaryText
                            )
                        }
                        IconButton(onClick = { selectedVideoUri=null;selectedReelPhoto=false;preparedClip=null;coverDataUri="" },enabled=!processing&&uploadId.isBlank()) {
                            Icon(Icons.Filled.Close, contentDescription = "Remove Reel media", tint = SoftLoveSecondaryText)
                        }
                    }
                }
            }

            if(selectedVideoUri!=null){
                ReelEditorPanel(settings=reelEdits,durationMs=videoDuration,audioDurationMs=replacementDuration,poster=poster,prepared=preparedClip,
                    processing=processing,editable=!processing&&uploadId.isBlank(),
                    onChange={if(!processing&&uploadId.isBlank()){reelEdits=if(selectedReelPhoto)ReelEditPolicy.photoEdits(it)else it;preparedClip=null;coverDataUri="";errorMsg=null}},
                    stillPhoto=selectedReelPhoto,
                    onPreview=::renderReel,onSave=::saveReel,coverDataUri=coverDataUri,onCover=::selectCover)
                if(publishing){LinearProgressIndicator(progress={uploadProgress},modifier=Modifier.fillMaxWidth());Text("Preparing / uploading clip")}
                if(savingVideo)Text("Saving edited clip…")
                if(selectingCover)Text("Selecting cover…")
            }
            if(!carouselMode&&uploadId.isNotBlank()){
                if(selectedVideoUri==null)Text("Check publication or reset the restored video draft.")
                TextButton(onClick={resetDraft(false)},enabled=!processing){Text("Reset video upload")}
            }

            if (!carouselMode && !clipMode && mediaItems.isEmpty()) {
                Text("Choose at least one photo or video to share a post.",
                    style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
            }

            // Title / Caption input
            OutlinedTextField(
                value = caption,
                onValueChange = { caption = it },
                label = {
                    Text(if (postType == "shayari") "Write your Shayari..." else "Write a title or caption...")
                },
                minLines = 3,
                maxLines = 8,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = SoftLoveDeepPink,
                    unfocusedBorderColor = SoftLoveBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_caption_input")
            )

            // Tag People row (Instagram/Facebook style)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                border = BorderStroke(1.dp, SoftLoveBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tag_people_button")
                    .clickable { showTagDialog = true }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.PersonAdd,
                        contentDescription = null,
                        tint = SoftLoveDeepPink,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Tag people",
                            style = MaterialTheme.typography.bodyLarge,
                            color = SoftLoveDarkText,
                            fontWeight = FontWeight.Medium
                        )
                        if (taggedUsers.isNotEmpty()) {
                            Text(
                                text = "${taggedUsers.size} tagged",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftLoveDeepPink
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = SoftLoveSecondaryText
                    )
                }
            }

            if (taggedUsers.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    taggedUsers.forEach { user ->
                        InputChip(
                            selected = true,
                            onClick = { taggedUsers.remove(user) },
                            label = {
                                Text("@${user.username.ifBlank { user.fullName }}")
                            },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove tag",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = InputChipDefaults.inputChipColors(
                                selectedContainerColor = SoftLoveLightPink,
                                selectedLabelColor = SoftLoveDeepPink,
                                selectedTrailingIconColor = SoftLoveDeepPink
                            )
                        )
                    }
                }
            }

            // Location input
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Add location (optional)") },
                leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null, tint = SoftLoveDeepPink) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = SoftLoveDeepPink,
                    unfocusedBorderColor = SoftLoveBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("post_location_input")
            )

            Text("Tag people (up to 5)",color=SoftLoveDarkText)
            OutlinedTextField(tagQuery,{tagQuery=it},label={Text("Search username")},singleLine=true,modifier=Modifier.fillMaxWidth())
            directory.filter{it.userId in tags||(tagQuery.isNotBlank()&&it.userId!=me.userId&&(it.username.contains(tagQuery,true)||it.fullName.contains(tagQuery,true)))}.distinctBy{it.userId}.take(8).forEach{person->
                TextButton(onClick={tags=if(person.userId in tags)tags-person.userId else if(tags.size<5)tags+person.userId else tags}){Text((if(person.userId in tags)"✓ " else "+ ")+"@"+person.username)}
            }

            // Add / Replace media buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pick_photo_button")
                        .clickable(enabled=!processing&&!carouselMode&&uploadId.isBlank()&&!loadingInitialMedia) {
                            multiPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SoftLoveBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = SoftLoveDeepPink, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (mediaItems.isEmpty()) "Add Photos" else "Add More",
                            fontWeight = FontWeight.SemiBold,
                            color = SoftLoveDarkText,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("camera_capture_button")
                        .clickable(enabled=!processing&&!carouselMode&&uploadId.isBlank()&&!loadingInitialMedia) {
                            val granted = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                val uri = MediaUtils.createCameraImageUri(context)
                                pendingCameraUri = uri
                                cameraLauncher.launch(uri)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SoftLoveBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = SoftLoveDeepPink, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Camera", fontWeight = FontWeight.SemiBold, color = SoftLoveDarkText, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Post Type selector (Regular Post | Shayari)
            Text("Post Type", style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("post" to "Regular Post", "shayari" to "Shayari").forEach { (key, label) ->
                    FilterChip(
                        selected = postType == key,
                        onClick = {
                            postType = key
                            if (key == "shayari") audience = "public"
                        },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SoftLoveLightPink,
                            selectedLabelColor = SoftLoveDeepPink
                        ),
                        modifier = Modifier.testTag("post_type_$key")
                    )
                }
            }

            if (postType == "shayari") {
                Text("Shayari Category", style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(ShayariCategories) { _, cat ->
                        FilterChip(
                            selected = shayariCategory == cat,
                            onClick = { shayariCategory = cat },
                            label = { Text(cat) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SoftLoveLightPink,
                                selectedLabelColor = SoftLoveDeepPink
                            )
                        )
                    }
                }
            }

            // Audience selector
            Text("Audience", style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("friends" to "Friends", "private" to "Private", "public" to "Public").forEach { (key, label) ->
                    FilterChip(
                        selected = audience == key,
                        onClick = { audience = key },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SoftLoveLightPink,
                            selectedLabelColor = SoftLoveDeepPink
                        )
                    )
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFFFE5EC),
                    border = BorderStroke(1.dp, SoftLoveDeepPink.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = SoftLoveDeepPink,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            Text(
                text = if(carouselMode)"Media is compressed and uploaded in the selected order." else "Photos are compressed cleanly before sharing so your feed loads fast.",
                style = MaterialTheme.typography.bodySmall,
                color = SoftLoveSecondaryText
            )
        }
    }

    if (showTagDialog) {
        AlertDialog(
            onDismissRequest = {
                showTagDialog = false
                tagSearchQuery = ""
            },
            containerColor = Color.White,
            title = {
                Text("Tag People", color = SoftLoveDarkText, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = tagSearchQuery,
                        onValueChange = { tagSearchQuery = it },
                        placeholder = { Text("Search friends or users...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SoftLoveSecondaryText) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SoftLoveDeepPink,
                            unfocusedBorderColor = SoftLoveBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tag_people_search_input")
                    )
                    if (availableTagCandidates.isEmpty()) {
                        Text(
                            text = "No matching users found yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftLoveSecondaryText,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                        ) {
                            items(availableTagCandidates, key = { it.userId }) { candidate ->
                                val isSelected = taggedUsers.any { it.userId == candidate.userId }
                                val isFriend = candidate.userId in friendUids
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isSelected) {
                                                taggedUsers.removeAll { it.userId == candidate.userId }
                                            } else {
                                                taggedUsers.add(candidate)
                                            }
                                        }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(
                                        name = candidate.fullName,
                                        photoUrl = candidate.photoUrl,
                                        size = 40.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = candidate.fullName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = SoftLoveDarkText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append("@${candidate.username}")
                                                if (isFriend) append(" • Friend")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isFriend) SoftLoveDeepPink else SoftLoveSecondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(SoftLoveDeepPink),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Filled.Check, contentDescription = "Tagged", tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                HorizontalDivider(color = SoftLoveBorder.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTagDialog = false
                        tagSearchQuery = ""
                    }
                ) {
                    Text("Done", color = SoftLoveDeepPink, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

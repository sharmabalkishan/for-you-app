package com.example.ui.screens.stories

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import java.util.concurrent.TimeUnit
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.LifecycleOwner
import java.io.File

/** CameraX ownership is scoped to the Story viewfinder. No camera use outside this screen. */
internal class MediaCaptureService(private val context:Context) {
    private var provider:ProcessCameraProvider?=null
    private var preview:Preview?=null
    private var image:ImageCapture?=null
    private var video:VideoCapture<Recorder>?=null
    private var camera:Camera?=null
    private var viewfinder:PreviewView?=null
    var zoomRatio by mutableFloatStateOf(1f); private set
    private var recording:Recording?=null
    private var generation=0
    private var stopRequested=false
    var ready by mutableStateOf(false); private set
    var videoReady by mutableStateOf(false); private set
    var flashAvailable by mutableStateOf(false); private set
    var busy by mutableStateOf(false); private set
    var recordingActive by mutableStateOf(false); private set
    var recordedMs by mutableLongStateOf(0L); private set
    var error by mutableStateOf(""); private set
    var flash by mutableStateOf(StoryFlash.OFF); private set
    fun message(value:String){error=value}
    fun bind(owner:LifecycleOwner,view:PreviewView,lens:Int) {
        release()
        val ticket=++generation
        viewfinder=view
        error=""; ready=false
        val future=ProcessCameraProvider.getInstance(context)
        future.addListener({
            if(ticket!=generation)return@addListener
            try {
                val p=future.get();provider=p
                val selector=CameraSelector.Builder().requireLensFacing(lens).build()
                check(p.hasCamera(selector)){"Camera not available"}
                val pr=Preview.Builder().build().also{it.setSurfaceProvider(view.surfaceProvider)}
                val photo=ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                val rec=Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD,FallbackStrategy.lowerQualityOrHigherThan(Quality.HD))).build()
                val vc=VideoCapture.withOutput(rec)
                preview=pr;image=photo;video=vc
                camera=try {p.bindToLifecycle(owner,selector,pr,photo,vc).also{videoReady=true}}
                catch(_:Exception){
                    p.unbind(pr,photo,vc)
                    video=null;videoReady=false
                    p.bindToLifecycle(owner,selector,pr,photo)
                }
                ready=true;flashAvailable=camera?.cameraInfo?.hasFlashUnit()==true
                zoomRatio=camera?.cameraInfo?.zoomState?.value?.zoomRatio?:1f
                applyFlash(if(flashAvailable)flash else StoryFlash.OFF)
            } catch(_:Exception){
                ready=false;videoReady=false;error="Camera unavailable. Choose media from Gallery."
            }
        },ContextCompat.getMainExecutor(context))
    }
    private fun applyFlash(mode:StoryFlash){
        flash=mode
        image?.flashMode=when(mode){StoryFlash.AUTO->ImageCapture.FLASH_MODE_AUTO;StoryFlash.ON->ImageCapture.FLASH_MODE_ON;else->ImageCapture.FLASH_MODE_OFF}
        camera?.cameraControl?.enableTorch(mode==StoryFlash.TORCH)
    }
    fun zoomBy(factor:Float){
        val active=camera?:return
        if(!ready||(!recordingActive&&busy))return
        val state=active.cameraInfo.zoomState.value?:return
        val next=StoryCameraPolicy.zoomRatio(zoomRatio,factor,state.minZoomRatio,state.maxZoomRatio)
        if(kotlin.math.abs(next-zoomRatio)<.005f)return
        try{
            val future=active.cameraControl.setZoomRatio(next);zoomRatio=next
            future.addListener({
                if(camera===active&&zoomRatio==next){
                    try{future.get()}catch(_:Exception){zoomRatio=active.cameraInfo.zoomState.value?.zoomRatio?:state.zoomRatio}
                }
            },ContextCompat.getMainExecutor(context))
        }catch(_:RuntimeException){zoomRatio=state.zoomRatio}
    }
    fun resetZoom(){if(zoomRatio>0f)zoomBy(1f/zoomRatio)}
    fun focusAt(x:Float,y:Float):Boolean{
        val active=camera?:return false;val view=viewfinder?:return false
        if(!ready||(!recordingActive&&busy)||view.width<=0||view.height<=0)return false
        return try{
            val point=view.meteringPointFactory.createPoint(x.coerceIn(0f,view.width.toFloat()),y.coerceIn(0f,view.height.toFloat()))
            val action=FocusMeteringAction.Builder(point).setAutoCancelDuration(3,TimeUnit.SECONDS).build()
            if(!active.cameraInfo.isFocusMeteringSupported(action))false else {active.cameraControl.startFocusAndMetering(action);true}
        }catch(_:RuntimeException){false}
    }
    fun cycleFlash(){if(ready&&!busy&&flashAvailable)applyFlash(StoryFlash.entries[(flash.ordinal+1)%StoryFlash.entries.size])}
    private fun cache(suffix:String)=File.createTempFile("story_capture_",suffix,File(context.cacheDir,"camera").apply{mkdirs()})
    private fun uri(file:File):Uri=FileProvider.getUriForFile(context,context.packageName+".fileprovider",file)
    fun photo(onReady:(Uri)->Unit){
        val capture=image?:return
        if(!ready||busy)return
        val ticket=generation;val file=try{cache(".jpg")}catch(_:Exception){error="Could not open camera storage.";return}
        busy=true;error=""
        try{
            capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),ContextCompat.getMainExecutor(context),object:ImageCapture.OnImageSavedCallback{
                override fun onImageSaved(output:ImageCapture.OutputFileResults){
                    if(ticket!=generation){file.delete();return}
                    busy=false
                    try{onReady(uri(file))}catch(_:Exception){file.delete();error="Couldn't open captured photo."}
                }
                override fun onError(exception:ImageCaptureException){
                    file.delete();if(ticket==generation){busy=false;error="Photo capture failed. Retry."}
                }
            })
        }catch(_:Exception){file.delete();busy=false;error="Photo capture failed. Retry."}
    }
    fun startVideo(audio:Boolean,limitMs:Long,onReady:(Uri)->Unit){
        val capture=video?:run{error="Video capture not supported with this camera. Use Gallery.";return}
        if(!ready||busy)return
        val ticket=generation;val file=try{cache(".mp4")}catch(_:Exception){error="Could not open camera storage.";return}
        busy=true;recordingActive=true;stopRequested=false;recordedMs=0;error=""
        try{
            var pending=capture.output.prepareRecording(context,FileOutputOptions.Builder(file).build())
            if(audio&&ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)pending=pending.withAudioEnabled()
            recording=pending.start(ContextCompat.getMainExecutor(context)){event->
                if(event is VideoRecordEvent.Finalize){
                    if(ticket!=generation){file.delete();return@start}
                    recording=null;recordingActive=false;busy=false;stopRequested=false
                    if(!event.hasError()&&file.length()>0L){
                        try{onReady(uri(file))}catch(_:Exception){file.delete();error="Couldn't open recorded video."}
                    }else{file.delete();error="Video capture failed. Try holding the shutter again."}
                }else if(ticket==generation){
                    recordedMs=event.recordingStats.recordedDurationNanos/1_000_000L
                    if(recordedMs>=limitMs)stopVideo()
                }
            }
        }catch(_:Exception){file.delete();recording=null;busy=false;recordingActive=false;error="Could not start video recording."}
    }
    fun stopVideo(){if(!stopRequested&&recording!=null){stopRequested=true;try{recording?.stop()}catch(_:Exception){}}}
    fun release(){
        ++generation;try{recording?.stop()}catch(_:Exception){};recording=null
        try{camera?.cameraControl?.enableTorch(false)}catch(_:Exception){}
        try{val all=listOfNotNull(preview,image,video);if(all.isNotEmpty())provider?.unbind(*all.toTypedArray())}catch(_:Exception){}
        camera=null;viewfinder=null;zoomRatio=1f;image=null;video=null;preview=null;provider=null;ready=false;videoReady=false;flashAvailable=false;busy=false;recordingActive=false;stopRequested=false
    }
}

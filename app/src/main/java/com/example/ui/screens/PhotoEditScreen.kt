package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import com.example.core.PhotoEditPolicy
import com.example.core.PhotoEditSpec
import com.example.ui.components.MediaImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

internal fun renderPhoto(input:String,requested:PhotoEditSpec):String {
    val spec=PhotoEditPolicy.normalized(requested)
    require(input.startsWith("data:image/")&&input.length<=700000)
    val raw=Base64.decode(input.substringAfter(','),Base64.DEFAULT)
    val original=BitmapFactory.decodeByteArray(raw,0,raw.size)?:error("Unreadable photo")
    var rotated:Bitmap=original
    var mirrored:Bitmap=original
    var cropped:Bitmap=original
    var rendered:Bitmap?=null
    try {
        if(spec.rotation!=0)rotated=Bitmap.createBitmap(original,0,0,original.width,original.height,Matrix().apply{postRotate(spec.rotation.toFloat())},true)
        mirrored=if(spec.flipHorizontal)Bitmap.createBitmap(rotated,0,0,rotated.width,rotated.height,Matrix().apply{setScale(-1f,1f)},true) else rotated
        val crop=PhotoEditPolicy.cropWindow(mirrored.width,mirrored.height,spec)
        val w=crop.width;val h=crop.height
        cropped=if(w!=mirrored.width||h!=mirrored.height)Bitmap.createBitmap(mirrored,crop.left,crop.top,w,h)else mirrored
        val matrix=ColorMatrix().apply{setSaturation(if(spec.tone==3)0f else spec.saturation)}
        val c=spec.contrast;val offset=128f*(1f-c)+spec.brightness*255f
        val tint=when(spec.tone){1->floatArrayOf(12f,4f,-8f);2->floatArrayOf(-8f,2f,12f);else->floatArrayOf(0f,0f,0f)}
        val warmth=if(spec.tone==3)0f else spec.temperature*24f
        matrix.postConcat(ColorMatrix(floatArrayOf(c,0f,0f,0f,offset+tint[0]+warmth,0f,c,0f,0f,offset+tint[1],0f,0f,c,0f,offset+tint[2]-warmth,0f,0f,0f,1f,0f)))
        val result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);rendered=result
        Canvas(result).drawBitmap(cropped,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{colorFilter=ColorMatrixColorFilter(matrix)})
        for(quality in listOf(76,66,55,45,35)){
            val out=ByteArrayOutputStream()
            check(result.compress(Bitmap.CompressFormat.JPEG,quality,out))
            val data="data:image/jpeg;base64,"+Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP)
            if(data.length<=300000)return data
        }
        error("Edited photo exceeds upload limit.")
    } finally {
        listOfNotNull(rendered,cropped,mirrored,rotated,original).distinct().forEach{if(!it.isRecycled)it.recycle()}
    }
}

/** Local preview and final JPEG use the same renderer; no server, AI API or media upload. */
@Composable internal fun PhotoEditScreen(input:String,onBack:()->Unit,onApply:(String)->Unit){
    var rotation by rememberSaveable{mutableIntStateOf(0)}
    var ratio by rememberSaveable{mutableIntStateOf(0)}
    var tone by rememberSaveable{mutableIntStateOf(0)}
    var brightness by rememberSaveable{mutableFloatStateOf(0f)}
    var contrast by rememberSaveable{mutableFloatStateOf(1f)}
    var saturation by rememberSaveable{mutableFloatStateOf(1f)}
    var flip by rememberSaveable{mutableStateOf(false)}
    var cropZoom by rememberSaveable{mutableFloatStateOf(1f)}
    var cropX by rememberSaveable{mutableFloatStateOf(0f)}
    var cropY by rememberSaveable{mutableFloatStateOf(0f)}
    var temperature by rememberSaveable{mutableFloatStateOf(0f)}
    var framePanel by rememberSaveable{mutableStateOf(true)}
    var comparing by remember{mutableStateOf(false)}
    val spec=PhotoEditSpec(rotation,ratio,tone,brightness,contrast,saturation,flip,cropZoom,cropX,cropY,temperature)
    var preview by remember(input){mutableStateOf(input)}
    var readySpec by remember(input){mutableStateOf<PhotoEditSpec?>(null)}
    var loading by remember{mutableStateOf(true)}
    var applying by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf("")}
    var generation by remember{mutableIntStateOf(0)}
    fun centerCrop(){cropX=0f;cropY=0f;cropZoom=1f}
    fun reset(){rotation=0;ratio=0;tone=0;brightness=0f;contrast=1f;saturation=1f;flip=false;temperature=0f;centerCrop();comparing=false}
    BackHandler{if(!applying)onBack()}
    LaunchedEffect(input,spec,generation){
        readySpec=null;loading=true;error=""
        try{
            delay(120)
            preview=withContext(Dispatchers.Default){renderPhoto(input,spec)}
            readySpec=spec
        }catch(e:CancellationException){throw e}catch(_:Exception){error="Could not render photo. Try again."}
        finally{loading=false}
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF201B25)).safeDrawingPadding()){
        Row(Modifier.fillMaxWidth().height(56.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onBack,enabled=!applying){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back",tint=Color.White)}
            Text("Edit photo",color=Color.White,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
            TextButton(enabled=!applying&&readySpec==spec&&!loading&&error.isBlank(),onClick={
                applying=true;onApply(preview)
            }){Text("Apply",color=Color(0xFFF5B4CC))}
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black),contentAlignment=Alignment.Center){
            MediaImage(if(comparing)input else preview,if(comparing)"Original photo" else "Edited photo",Modifier.fillMaxSize(),ContentScale.Fit)
            if(framePanel&&!comparing&&!applying)Box(Modifier.matchParentSize().testTag("photo_crop_gesture").pointerInput(input){
                detectTransformGestures { _,pan,zoom,_ ->
                    if(zoom.isFinite())cropZoom=(cropZoom*zoom).coerceIn(1f,3f)
                    if(pan.x.isFinite()&&size.width>0)cropX=(cropX-2f*pan.x/size.width).coerceIn(-1f,1f)
                    if(pan.y.isFinite()&&size.height>0)cropY=(cropY-2f*pan.y/size.height).coerceIn(-1f,1f)
                }
            })
            if(loading&&!comparing)CircularProgressIndicator(color=Color.White,modifier=Modifier.size(26.dp))
            if(comparing)Surface(Modifier.align(Alignment.TopCenter).padding(12.dp),color=Color.Black.copy(alpha=.75f)){
                Text("Original",color=Color.White,modifier=Modifier.padding(6.dp))
            }
        }
        Column(Modifier.fillMaxWidth().background(Color.White)){
            Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                FilterChip(selected=framePanel,onClick={framePanel=true;comparing=false},label={Text("Frame")},enabled=!applying)
                FilterChip(selected=!framePanel,onClick={framePanel=false;comparing=false},label={Text("Color")},enabled=!applying)
                Spacer(Modifier.weight(1f))
                TextButton(onClick={comparing=!comparing},enabled=!applying){Text(if(comparing)"Edited" else "Original")}
                TextButton(onClick={reset()},enabled=!applying){Text("Reset")}
            }
            Column(Modifier.fillMaxWidth().heightIn(max=284.dp).verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                if(error.isNotBlank()){Text(error,color=MaterialTheme.colorScheme.error);TextButton(onClick={generation++}){Text("Try again")}}
                if(framePanel){
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        OutlinedButton(onClick={rotation=(rotation+90)%360;centerCrop();comparing=false},enabled=!applying){Text("Rotate")}
                        FilterChip(selected=flip,onClick={flip=!flip;cropX=-cropX;comparing=false},label={Text("Mirror")},enabled=!applying)
                        TextButton(onClick={centerCrop();comparing=false},enabled=!applying){Text("Center")}
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        listOf("Original","1:1","4:5","16:9","9:16").forEachIndexed{i,label->
                            FilterChip(selected=ratio==i,onClick={ratio=i;centerCrop();comparing=false},label={Text(label)},enabled=!applying)
                        }
                    }
                    Text("Pinch to crop; drag to reposition",style=MaterialTheme.typography.bodySmall)
                    Text("Zoom");Slider(cropZoom,{cropZoom=it;comparing=false},valueRange=1f..3f,enabled=!applying)
                    Text("Horizontal position");Slider(cropX,{cropX=it;comparing=false},valueRange=-1f..1f,enabled=!applying)
                    Text("Vertical position");Slider(cropY,{cropY=it;comparing=false},valueRange=-1f..1f,enabled=!applying)
                }else{
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                        listOf("Natural","Warm","Cool","Mono").forEachIndexed{i,label->FilterChip(selected=tone==i,onClick={tone=i;comparing=false},label={Text(label)},enabled=!applying)}
                    }
                    Text("Brightness");Slider(brightness,{brightness=it;comparing=false},valueRange=-.35f.. .35f,enabled=!applying)
                    Text("Contrast");Slider(contrast,{contrast=it;comparing=false},valueRange=.6f..1.5f,enabled=!applying)
                    Text("Saturation");Slider(saturation,{saturation=it;comparing=false},valueRange=0f..1.6f,enabled=!applying&&tone!=3)
                    Text("Temperature");Slider(temperature,{temperature=it;comparing=false},valueRange=-1f..1f,enabled=!applying&&tone!=3)
                }
            }
        }
    }
}

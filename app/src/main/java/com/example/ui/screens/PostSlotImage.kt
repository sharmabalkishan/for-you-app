package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.core.CarouselMediaPolicy
import com.example.core.StoryMediaClient
import com.example.data.model.Post
import com.example.ui.components.MediaImage
import kotlinx.coroutines.CancellationException

/** Resolves opaque carousel photos only from live, authorized post data.
 * Signed private URLs are intentionally never cached on disk or written to Firestore. */
@Composable
internal fun PostSlotImage(post:Post,index:Int,description:String,modifier:Modifier=Modifier,
    contentScale:ContentScale=ContentScale.Crop,onImageDimensions:((Int,Int)->Unit)?=null) {
    val reference=post.mediaUrls.getOrNull(index)?:return
    if(post.mediaType!=CarouselMediaPolicy.TYPE){
        MediaImage(reference,description,modifier,contentScale,onImageDimensions)
        return
    }
    if(CarouselMediaPolicy.kindAt(post,index)!="image"||CarouselMediaPolicy.parse(reference)!=CarouselMediaPolicy.Slot(post.id,index))return
    val context=LocalContext.current
    var retry by remember(reference){mutableIntStateOf(0)}
    var url by remember(reference,retry){mutableStateOf("")}
    var failed by remember(reference,retry){mutableStateOf(false)}
    LaunchedEffect(reference,retry){
        try{url=StoryMediaClient.resolveCarouselMedia(reference)}
        catch(e:CancellationException){throw e}catch(_:Exception){failed=true}
    }
    Box(modifier.background(Color(0xFF211B26)),contentAlignment=Alignment.Center) {
        when {
            failed -> TextButton(onClick={retry++}){Text("Photo unavailable · Retry",color=Color.White)}
            url.isBlank() -> CircularProgressIndicator(color=Color.White,modifier=Modifier.size(24.dp))
            else -> AsyncImage(
                model=remember(url){ImageRequest.Builder(context).data(url).memoryCachePolicy(CachePolicy.DISABLED)
                    .diskCachePolicy(CachePolicy.DISABLED).build()},
                contentDescription=description,modifier=Modifier.fillMaxSize(),contentScale=contentScale,
                onSuccess={state->val d=state.result.drawable;if(d.intrinsicWidth>0&&d.intrinsicHeight>0)onImageDimensions?.invoke(d.intrinsicWidth,d.intrinsicHeight)},
                onError={failed=true})
        }
    }
}

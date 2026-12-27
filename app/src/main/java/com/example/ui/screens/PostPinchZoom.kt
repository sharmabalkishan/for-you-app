package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/** Only two-finger gestures consume events. Ordinary taps and horizontal paging remain intact. */
@Composable internal fun PostPinchZoom(key:Any,modifier:Modifier=Modifier,content:@Composable ()->Unit){
    var scale by remember(key){mutableFloatStateOf(1f)}
    var pan by remember(key){mutableStateOf(Offset.Zero)}
    var pinching by remember(key){mutableStateOf(false)}
    val visualScale by animateFloatAsState(scale,if(pinching)snap() else tween(180),label="post scale")
    val visualX by animateFloatAsState(pan.x,if(pinching)snap() else tween(180),label="post x")
    val visualY by animateFloatAsState(pan.y,if(pinching)snap() else tween(180),label="post y")
    Box(modifier.clipToBounds().pointerInput(key){
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
            try{
                do{
                    val event=awaitPointerEvent(PointerEventPass.Initial)
                    if(event.changes.count{it.pressed}>=2){
                        pinching=true
                        val factor=event.calculateZoom()
                        if(factor.isFinite()&&factor>0f)scale=(scale*factor).coerceIn(1f,4f)
                        val delta=event.calculatePan()
                        val maxX=(size.width*(scale-1f)/2f).coerceAtLeast(0f)
                        val maxY=(size.height*(scale-1f)/2f).coerceAtLeast(0f)
                        if(delta.x.isFinite()&&delta.y.isFinite())pan=Offset((pan.x+delta.x).coerceIn(-maxX,maxX),(pan.y+delta.y).coerceIn(-maxY,maxY))
                    }
                    if(pinching)event.changes.forEach{it.consume()}
                }while(event.changes.any{it.pressed})
            }finally{pinching=false;scale=1f;pan=Offset.Zero}
        }
    }){
        Box(Modifier.fillMaxSize().graphicsLayer{scaleX=visualScale;scaleY=visualScale;translationX=visualX;translationY=visualY}){content()}
    }
}

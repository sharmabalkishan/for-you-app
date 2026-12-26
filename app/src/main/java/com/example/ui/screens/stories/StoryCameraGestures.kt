package com.example.ui.screens.stories

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Edge-origin horizontal gesture avoids stealing feed carousel or vertical scroll gestures. */
internal fun Modifier.openStoryCameraGesture(enabled:Boolean, onOpen:()->Unit): Modifier =
    if(!enabled) this else pointerInput(enabled) {
        val edge=32.dp.toPx()
        val threshold=84.dp.toPx()
        awaitEachGesture {
            val first=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
            if(first.position.x>edge)return@awaitEachGesture
            val origin=first.position
            var claimed=false
            while(true){
                val event=awaitPointerEvent(PointerEventPass.Initial)
                val change=event.changes.firstOrNull{it.id==first.id}?:break
                if(!change.pressed)break
                val dx=change.position.x-origin.x
                val dy=change.position.y-origin.y
                if(abs(dy)>24.dp.toPx()&&abs(dy)>abs(dx))break
                if(!claimed&&StoryCameraPolicy.feedSwipe(origin.x,dx,dy,edge,threshold)==StoryCameraGesture.OPEN_CAMERA){
                    claimed=true;change.consume();onOpen()
                }
                if(claimed)change.consume()
            }
        }
    }

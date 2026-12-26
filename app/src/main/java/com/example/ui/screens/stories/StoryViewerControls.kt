package com.example.ui.screens.stories

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.core.StoryGesture
import com.example.core.StoryViewerPolicy

/** Sibling overlay above the video surface: one gesture recognizer, no competing tap/drag handlers. */
@Composable
internal fun StoryGestureLayer(key:String,modifier:Modifier=Modifier,onHold:(Boolean)->Unit,onGesture:(StoryGesture)->Unit) {
    val hold by rememberUpdatedState(onHold)
    val action by rememberUpdatedState(onGesture)
    Box(modifier.pointerInput(key){
        awaitEachGesture {
            val down=awaitFirstDown(requireUnconsumed=false)
            val start=down.position
            val fraction=(start.x / size.width.coerceAtLeast(1)).coerceIn(0f,1f)
            var dx=0f;var dy=0f;var peak=0f;var elapsed=0L
            var released=false;var cancelled=false
            down.consume()
            hold(true)
            try{
                while(true){
                    val event=awaitPointerEvent()
                    val change=event.changes.firstOrNull{it.id==down.id}?:break
                    if(event.changes.any{it.id!=down.id && it.pressed}){cancelled=true;break}
                    if(change.isConsumed){cancelled=true;break}
                    dx=(change.position.x-start.x)/density
                    dy=(change.position.y-start.y)/density
                    elapsed=change.uptimeMillis-down.uptimeMillis
                    peak=maxOf(peak,kotlin.math.sqrt(dx*dx+dy*dy))
                    change.consume()
                    if(!change.pressed){released=true;break}
                }
            }finally{hold(false)}
            if(released&&!cancelled)action(StoryViewerPolicy.gesture(dx,dy,fraction,elapsed,peak))
        }
    })
}

@Composable
internal fun StorySegments(authors:List<String>,size:Int,index:Int,progress:Float,modifier:Modifier=Modifier) {
    val range=StoryViewerPolicy.authorRange(authors,size,index)
    // Bound visual density for unusually large story groups.
    val segments=if(range.count()>30) (maxOf(range.first,index-15)..minOf(range.last,maxOf(range.first,index-15)+29)) else range
    Row(modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
        segments.forEach{segment->
            LinearProgressIndicator(progress={when{segment<index->1f;segment==index->progress.coerceIn(0f,1f);else->0f}},
                modifier=Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(3.dp)),
                color=Color.White,trackColor=Color.White.copy(alpha=.30f))
        }
    }
}

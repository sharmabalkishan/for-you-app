package com.example.ui.screens.stories

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.core.StoryInkPoint
import com.example.core.StoryStroke

@Composable internal fun StoryEditorCanvas(modifier:Modifier=Modifier, content:@Composable BoxWithConstraintsScope.()->Unit) {
    BoxWithConstraints(modifier.aspectRatio(9f/16f).clip(RoundedCornerShape(20.dp)), content=content)
}
internal fun storyFont(font:Int)=when(font){1->FontFamily.Serif;2->FontFamily.Monospace;3->FontFamily.SansSerif;4->FontFamily.Cursive;5->FontFamily.SansSerif;else->FontFamily.Default}
internal fun storyToneFilter(tone:Int):ColorFilter?=when(tone){
    1->ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(1.08f,0f,0f,0f,0f,0f,1f,0f,0f,0f,0f,0f,.88f,0f,0f,0f,0f,0f,1f,0f)))
    2->ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(.88f,0f,0f,0f,0f,0f,1f,0f,0f,0f,0f,0f,1.08f,0f,0f,0f,0f,0f,1f,0f)))
    3->ColorFilter.colorMatrix(ColorMatrix().apply{setToSaturation(0f)})
    else->null
}
@Composable internal fun StoryInkCanvas(strokes:List<StoryStroke>,active:Boolean,brush:String,color:Int,width:Float,onAdd:(StoryStroke)->Unit,onErase:(StoryInkPoint)->Unit,modifier:Modifier=Modifier){
    var current by remember{mutableStateOf<StoryStroke?>(null)}
    val add=rememberUpdatedState(onAdd);val erase=rememberUpdatedState(onErase)
    Canvas(modifier.then(if(active)Modifier.pointerInput(brush,color,width){
        fun point(offset:Offset)=StoryInkPoint((offset.x/size.width.coerceAtLeast(1)).coerceIn(0f,1f),(offset.y/size.height.coerceAtLeast(1)).coerceIn(0f,1f))
        detectDragGestures(onDragStart={pos->if(brush=="eraser")erase.value(point(pos)) else current=StoryStroke(listOf(point(pos)),color,width,brush)},onDragEnd={current?.let{add.value(it)};current=null},onDragCancel={current=null}){change,_->
            change.consume()
            if(brush=="eraser")erase.value(point(change.position))
            else current=current?.let{if(it.points.size<400)it.copy(points=it.points+point(change.position))else it}
        }
    }else Modifier)){
        (strokes+listOfNotNull(current)).forEach{s->
            val points=s.points
            if(points.isNotEmpty()){
                val path=Path().apply{moveTo(points.first().x*size.width,points.first().y*size.height);points.drop(1).forEach{lineTo(it.x*size.width,it.y*size.height)}}
                val w=s.width*size.width
                val base=Color(s.color)
                if(s.brush=="neon")drawPath(path,base.copy(alpha=.4f),style=Stroke(w*2.4f,cap=StrokeCap.Round,join=StrokeJoin.Round))
                val tint=when(s.brush){"highlight"->base.copy(alpha=.39f);"neon"->Color.White;else->base}
                if(points.size==1)drawCircle(tint,w/2,Offset(points.first().x*size.width,points.first().y*size.height))else drawPath(path,tint,style=Stroke(w,cap=StrokeCap.Round,join=StrokeJoin.Round))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun StickerSheet(onDismiss:()->Unit,onMention:()->Unit,onLabel:(String)->Unit,onInteractive:(String)->Unit={}){
    var label by remember{mutableStateOf("")}
    ModalBottomSheet(onDismissRequest=onDismiss){
        Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            Text("Story stickers",style=MaterialTheme.typography.titleLarge)
            Text("Interactive stickers")
            listOf(listOf("poll" to "Poll","quiz" to "Quiz","question" to "Questions"),listOf("slider" to "Emoji slider","countdown" to "Countdown","link" to "Link")).forEach{row->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    row.forEach{(kind,label)->OutlinedButton(onClick={onInteractive(kind)},modifier=Modifier.weight(1f),contentPadding=PaddingValues(horizontal=4.dp,vertical=6.dp)){Text(label)}}
                }
            }
            Text("Decorative labels and mentions")
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("❤️","✨","🌿","😍","🔥").forEach{emoji->TextButton(onClick={onLabel(emoji)}){Text(emoji)}}}
            OutlinedTextField(label,{label=it.take(80)},label={Text("Location, hashtag or label")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedButton(onClick={onLabel("📍 "+label.trim())},enabled=label.isNotBlank()){Text("Location")}
                OutlinedButton(onClick={onLabel("#"+label.trim().removePrefix("#").replace(" ","_"))},enabled=label.isNotBlank()){Text("Hashtag")}
                OutlinedButton(onClick=onMention){Text("Mention")}
            }
            Button(onClick={onLabel(label.trim())},enabled=label.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Add text sticker")}
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.CarouselInput

/** Ordered selection preview; after the first upload attempt the exact slots are locked. */
@Composable
internal fun CarouselEditorPanel(items:List<CarouselInput>, editable:Boolean,
    onMove:(Int,Int)->Unit,onRemove:(Int)->Unit,onExit:()->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("Carousel · ${items.size} items",style=MaterialTheme.typography.titleMedium)
        Text("Photos and clips stay in this order. Each clip uses its first 15 seconds.",
            style=MaterialTheme.typography.bodySmall)
        LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            itemsIndexed(items,key={_,item->item.uri.toString()}) { index,item ->
                Column(Modifier.width(118.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF473B48)),
                        contentAlignment=Alignment.Center) {
                        if(item.kind=="image")AsyncImage(item.uri,"Photo ${index+1}",Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                        else Icon(Icons.Filled.Videocam,"Video ${index+1}",tint=Color.White,modifier=Modifier.size(34.dp))
                        Text("${index+1} · ${if(item.kind=="video")"Clip" else "Photo"}",
                            color=Color.White,modifier=Modifier.align(Alignment.BottomStart).background(Color.Black.copy(alpha=.55f)).padding(4.dp))
                    }
                    Row {
                        TextButton(onClick={onMove(index,index-1)},enabled=editable&&index>0,contentPadding=PaddingValues(2.dp),modifier=Modifier.weight(1f)){Text("←")}
                        TextButton(onClick={onMove(index,index+1)},enabled=editable&&index<items.lastIndex,contentPadding=PaddingValues(2.dp),modifier=Modifier.weight(1f)){Text("→")}
                    }
                    TextButton(onClick={onRemove(index)},enabled=editable&&items.size>2){Text("Remove")}
                }
            }
        }
        TextButton(onClick=onExit,enabled=editable){Text("Clear carousel selection")}
    }
}

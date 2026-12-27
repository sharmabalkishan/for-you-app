package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.RepostControl
import com.example.core.RepostPolicy
import com.example.data.model.Post
import com.example.ui.MainViewModel
import kotlinx.coroutines.delay

@Composable
internal fun repostControl(vm:MainViewModel,viewerId:String,post:Post):RepostControl {
    val read by vm.repostReadState.collectAsStateWithLifecycle()
    val actions by vm.repostActions.collectAsStateWithLifecycle()
    val refreshing by vm.repostRetrying.collectAsStateWithLifecycle()
    var timedOut by remember(vm,viewerId,read.generation){mutableStateOf(false)}
    LaunchedEffect(read.markers,read.generation){
        timedOut=false
        if(read.markers==null){delay(RepostPolicy.READ_TIMEOUT_MS);timedOut=true}
    }
    if(viewerId!=vm.currentUserId)return RepostControl(false,post.repostCount.coerceAtLeast(0L),false,false,true)
    return RepostPolicy.control(read,post.id,actions[post.id],post.repostCount,post.audience=="public",timedOut,refreshing)
}

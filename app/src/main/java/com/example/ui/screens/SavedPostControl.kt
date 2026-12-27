package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.SavedPostControl
import com.example.core.SavedPostPolicy
import com.example.ui.MainViewModel
import kotlinx.coroutines.delay

/** The menu and bookmark icon render the same account-level state in every card. */
@Composable
internal fun savedPostControl(viewModel:MainViewModel,viewerId:String,postId:String):SavedPostControl {
    val read by viewModel.savedPostReadState.collectAsStateWithLifecycle()
    val actions by viewModel.savedPostActions.collectAsStateWithLifecycle()
    val refreshing by viewModel.savedRetrying.collectAsStateWithLifecycle()
    var timedOut by remember(viewModel,viewerId,read.generation){mutableStateOf(false)}
    LaunchedEffect(read.ids,read.generation){
        timedOut=false
        if(read.ids==null){delay(SavedPostPolicy.READ_TIMEOUT_MS);timedOut=true}
    }
    if(viewerId!=viewModel.currentUserId)return SavedPostControl(false,false,false,true)
    return SavedPostPolicy.control(read,postId,actions[postId],timedOut,refreshing)
}

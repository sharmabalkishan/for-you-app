package com.example.ui.screens
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.ui.MainViewModel

@Composable
internal fun FriendProfileScreen(userId:String,me:UserProfile,viewModel:MainViewModel,actions:ProfileActions,onMessage:(String,String)->Unit,onPlayGame:(String,String)->Unit){
    BackHandler{actions.onBack()}
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val entry=directory.firstOrNull{it.userId==userId}
    val feed by viewModel.feedPostsState.collectAsStateWithLifecycle()
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    if(entry==null||blocked.any{it.blockedUid==userId}){
        ProfilePage("Profile",actions.onBack){Text("Profile unavailable or restricted.",modifier=Modifier.padding(16.dp));TextButton(onClick=viewModel::refreshDiscovery){Text("Retry")}}
    }else Column(Modifier.fillMaxSize().background(ProfileBackground).safeDrawingPadding()){
        ProfileBody(viewModel,me,entry,(feed as? UiState.Success)?.data.orEmpty(),actions){
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                ProfileFollowButton(viewModel,me.userId,entry,Modifier.weight(1f))
                OutlinedButton(onClick={onMessage(userId,entry.fullName)},modifier=Modifier.weight(1f)){Text("Message")}
            }
            if(userId in viewModel.friendUidsFrom(friendships))TextButton(onClick={onPlayGame(userId,entry.fullName)}){Text("Play game")}
        }
    }
}

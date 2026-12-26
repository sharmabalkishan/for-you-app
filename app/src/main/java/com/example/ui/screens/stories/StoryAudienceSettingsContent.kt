package com.example.ui.screens.stories

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.MainViewModel
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

@Composable
fun ColumnScope.StoryAudienceSettingsContent(vm:MainViewModel,uid:String,muted:Boolean){
    val scope=rememberCoroutineScope()
    val directory by vm.directoryState.collectAsStateWithLifecycle()
    val friends by vm.feedFriendIdsState.collectAsStateWithLifecycle()
    val blocked by vm.blockedUsersState.collectAsStateWithLifecycle()
    val blockedIds=blocked.map{it.blockedUid}.toSet()
    var selected by remember(uid,muted){mutableStateOf<Set<String>?>(null)}
    var failure by remember(uid,muted){mutableStateOf("")}
    var retry by remember{mutableIntStateOf(0)}
    var query by remember{mutableStateOf("")}
    val pending=remember{mutableStateMapOf<String,Boolean>()}
    LaunchedEffect(uid,muted,retry){
        failure=""
        try{(if(muted)vm.storyV2Repo.muted(uid)else vm.storyV2Repo.closeFriends(uid)).collect{selected=it}}
        catch(e:CancellationException){throw e}catch(_:Exception){failure="Could not load this list."}
    }
    if(failure.isNotBlank()){Text(failure,Modifier.padding(12.dp));TextButton(onClick={retry++}){Text("Retry")}}
    if(selected==null){if(failure.isBlank())CircularProgressIndicator(Modifier.padding(20.dp));return}
    val ids=selected.orEmpty()
    OutlinedTextField(query,{query=it},label={Text("Search")},modifier=Modifier.fillMaxWidth().padding(12.dp),singleLine=true)
    Text(if(muted)"Unmute stories to see them in your tray again." else "Only accepted friends can be selected. Previously published Close Friends stories use your current list.",Modifier.padding(horizontal=12.dp),style=MaterialTheme.typography.bodySmall)
    val candidates=(if(muted)ids else (friends+ids)-blockedIds).filter{it!=uid}
    val byUid=directory.associateBy{it.userId}
    val rows=candidates.filter{id->val entry=byUid[id];query.isBlank()||entry?.fullName?.contains(query,true)==true||entry?.username?.contains(query,true)==true}
        .sortedBy{byUid[it]?.fullName.orEmpty()}
    if(rows.isEmpty())Text(if(muted)"No muted stories" else "No matching accepted friends",Modifier.padding(16.dp))
    LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(12.dp)){
        items(rows,key={it}){id->
            val entry=byUid[id];val checked=pending[id]?: (id in ids)
            Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                UserAvatar(entry?.fullName?:"User",entry?.photoUrl.orEmpty(),size=44.dp)
                Column(Modifier.weight(1f).padding(horizontal=10.dp)){Text(entry?.fullName?:"Unavailable account");if(entry!=null)Text("@"+entry.username,style=MaterialTheme.typography.labelSmall)}
                Switch(checked=checked,enabled=id !in pending&&(muted||checked||id in friends),onCheckedChange={next->
                    pending[id]=next
                    scope.launch{try{if(muted)vm.storyV2Repo.mute(uid,id,next)else vm.storyV2Repo.setCloseFriend(uid,id,next)}
                        catch(e:CancellationException){throw e}catch(_:Exception){vm.showToast("Could not update story settings. Retry.")}
                        finally{pending.remove(id)}}
                })
            }
        }
    }
}

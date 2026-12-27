package com.example.ui.screens.inbox

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.data.repository.ChatRepository
import com.example.ui.components.UserAvatar
import com.example.ui.theme.InboxTheme as T
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

/** Read-only until the recipient accepts. No read receipts or remote media fetching on this page. */
@Composable internal fun InboxRequestPreview(chat:ChatThread,peer:DirectoryEntry?,viewer:String,repo:ChatRepository,declined:Boolean,busy:Boolean,
    onBack:()->Unit,onAccept:()->Unit,onDecline:()->Unit,onRestore:()->Unit,onBlock:()->Unit,
    syncReady:Boolean=true,onSyncRetry:()->Unit={}){
    BackHandler(onBack=onBack)
    var retry by remember(chat.id){mutableIntStateOf(0)}
    val source=remember(chat.id,retry,viewer){
        repo.observeMessages(chat.id,viewer,40).map<List<ChatMessage>,UiState<List<ChatMessage>>>{UiState.Success(it)}
            .catch{e->if(e is CancellationException)throw e;emit(UiState.Error("Could not read this request."))}
    }
    val state by source.collectAsStateWithLifecycle(initialValue=UiState.Loading)
    Column(Modifier.fillMaxSize().background(T.Background).windowInsetsPadding(WindowInsets.safeDrawing).testTag("inbox_request_preview")){
        Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back")}
            UserAvatar(peer?.fullName?:"User",peer?.photoUrl.orEmpty(),size=42.dp)
            Column(Modifier.weight(1f).padding(start=10.dp)){
                Text(peer?.fullName?:"Message request",fontWeight=FontWeight.Bold,color=T.Primary)
                Text(if(declined)"Declined request" else "Message request",style=MaterialTheme.typography.bodySmall,color=T.Secondary)
            }
        }
        HorizontalDivider(color=T.Hairline)
        if(!syncReady)Row(Modifier.fillMaxWidth().padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
            Text("Request settings need sync before changing this request.",Modifier.weight(1f),color=T.Secondary)
            TextButton(onClick=onSyncRetry){Text("Retry")}
        }
        Text(if(!syncReady)"Read-only until current settings are confirmed." else if(declined)"No new pending messages are allowed until you restore or accept." else "Read this request privately. The sender won't receive a seen receipt before you accept.",
            color=T.Secondary,modifier=Modifier.padding(16.dp),style=MaterialTheme.typography.bodySmall)
        when(val current=state){
            is UiState.Loading->Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){CircularProgressIndicator(color=T.Accent)}
            is UiState.Error->Column(Modifier.weight(1f).padding(16.dp)){Text(current.message);TextButton(onClick={retry++}){Text("Retry")}}
            is UiState.Success->LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                items(current.data,key={it.id}){msg->
                    val text=when{
                        msg.deleted->"Message deleted"
                        msg.type=="text"->msg.text.ifBlank{"Message"}
                        msg.type=="shared_post"->"Shared post · open after accepting"
                        msg.type in setOf("story_reply","story_share")->"Shared story · open after accepting"
                        msg.type=="photo"->"Photo"
                        msg.type=="video"->"Video"
                        msg.type=="location"->"Shared location · open after accepting"
                        else->"Attachment · open after accepting"
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=if(msg.senderId==viewer)Arrangement.End else Arrangement.Start){
                        Surface(color=if(msg.senderId==viewer)T.Selected else T.Pill,shape=RoundedCornerShape(14.dp)){
                            Text(text,Modifier.widthIn(max=280.dp).padding(12.dp),color=T.Primary)
                        }
                    }
                }
            }
        }
        HorizontalDivider(color=T.Hairline)
        Row(Modifier.fillMaxWidth().padding(12.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            Button(onClick=onAccept,enabled=!busy&&syncReady,modifier=Modifier.weight(1f)){Text("Accept")}
            OutlinedButton(onClick=if(declined)onRestore else onDecline,enabled=!busy&&syncReady,modifier=Modifier.weight(1f)){Text(if(declined)"Restore" else "Decline")}
            TextButton(onClick=onBlock,enabled=!busy&&syncReady){Text("Block",color=T.Alert)}
        }
    }
}

@Composable internal fun InboxComposeScreen(directory:List<DirectoryEntry>,query:String,onQuery:(String)->Unit,busy:Boolean,onBack:()->Unit,onOpen:(String)->Unit){
    BackHandler(onBack=onBack)
    val filtered=remember(directory,query){val q=query.trim().removePrefix("@");directory.filter{q.isBlank()||it.fullName.contains(q,true)||it.username.contains(q,true)}
        .sortedWith(compareByDescending<DirectoryEntry>{q.isNotBlank()&&it.username.equals(q,true)}.thenBy{it.username.lowercase()}).take(100)}
    Column(Modifier.fillMaxSize().background(T.Background).windowInsetsPadding(WindowInsets.safeDrawing).testTag("inbox_new_message")){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back")}
            Text("New message",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
        }
        OutlinedTextField(value=query,onValueChange={onQuery(it.take(100))},singleLine=true,placeholder={Text("Find a person")},
            leadingIcon={Icon(Icons.Filled.Search,null)},trailingIcon={if(query.isNotBlank())IconButton(onClick={onQuery("")}){Icon(Icons.Filled.Close,"Clear")}},
            modifier=Modifier.fillMaxWidth().padding(12.dp).testTag("inbox_recipient_search"),shape=RoundedCornerShape(18.dp))
        if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize()){
            if(filtered.isEmpty())item{Text("No matching people",Modifier.padding(18.dp),color=T.Secondary)}
            items(filtered,key={it.userId}){entry->
                Row(Modifier.fillMaxWidth().clickable(enabled=!busy){onOpen(entry.userId)}.padding(horizontal=16.dp,vertical=10.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    UserAvatar(entry.fullName,entry.photoUrl,size=48.dp)
                    Column{Text(entry.fullName,color=T.Primary,fontWeight=FontWeight.Medium);Text("@"+entry.username,color=T.Secondary,style=MaterialTheme.typography.bodySmall)}
                }
            }
        }
    }
}

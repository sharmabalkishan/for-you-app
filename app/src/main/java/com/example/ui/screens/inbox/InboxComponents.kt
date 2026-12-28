package com.example.ui.screens.inbox

import com.example.ui.theme.AppAppearance

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import com.example.data.model.*
import com.example.ui.components.UserAvatar
import com.example.ui.theme.InboxTheme as T
import com.example.core.MediaUtils

@Composable
internal fun InboxHeader(username:String, onBack:()->Unit, onCompose:()->Unit, onSettings:()->Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
        IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back",tint=T.Primary)}
        Column(Modifier.weight(1f)){
            Text("Inbox",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,color=T.Primary)
            Text("@$username",style=MaterialTheme.typography.labelSmall,color=T.Secondary)
        }
        Box {
            IconButton(onClick={menu=true}){Icon(Icons.Filled.MoreVert,"Inbox options",tint=T.Primary)}
            DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
                DropdownMenuItem(text={Text("@$username · current account")},onClick={menu=false},enabled=false)
                DropdownMenuItem(text={Text("Message settings")},onClick={menu=false;onSettings()})
            }
        }
        IconButton(onClick=onCompose){Icon(Icons.Filled.Edit,"New message",tint=T.Primary)}
    }
}

@Composable
internal fun InboxSearchBar(query:String, change:(String)->Unit) {
    OutlinedTextField(value=query,onValueChange=change,singleLine=true,
        placeholder={Text("Find a conversation",color=T.Secondary)},
        leadingIcon={Icon(Icons.Filled.Search,null,tint=T.Secondary)},
        trailingIcon={if(query.isNotBlank())IconButton(onClick={change("")}){Icon(Icons.Filled.Close,"Clear search",tint=T.Secondary)}},
        shape=RoundedCornerShape(28.dp),
        colors=OutlinedTextFieldDefaults.colors(focusedContainerColor=T.Pill,unfocusedContainerColor=T.Pill,focusedBorderColor=Color.Transparent,unfocusedBorderColor=Color.Transparent,focusedTextColor=T.Primary,unfocusedTextColor=T.Primary),
        modifier=Modifier.fillMaxWidth().padding(horizontal=T.Gutter,vertical=4.dp).testTag("inbox_search"))
}

@Composable
internal fun StoryAvatar(name:String,photo:String,active:Boolean,seen:Boolean=false,size:androidx.compose.ui.unit.Dp=T.Avatar,onClick:()->Unit){
    Box(Modifier.size(size+6.dp).clip(CircleShape).background(
        if(active) Brush.sweepGradient(if(seen)listOf(T.SeenRing,T.SeenRing)else T.StoryRing+T.StoryRing.first())
        else Brush.sweepGradient(listOf(Color.Transparent,Color.Transparent))
    ).clickable(onClick=onClick),contentAlignment=Alignment.Center){
        Box(Modifier.size(size+2.dp).clip(CircleShape).background(Color.White),contentAlignment=Alignment.Center){
            UserAvatar(name=name,photoUrl=photo,size=size)
        }
    }
}

@Composable
internal fun NotesAndMapTray(me:UserProfile,notes:List<InboxNote>,directory:Map<String,DirectoryEntry>,active:Set<String>,seen:Set<String>,
    onEdit:()->Unit,onReply:(InboxNote)->Unit,onAvatar:(String)->Unit,onMap:()->Unit,ownNoteReady:Boolean=true){
    val own=notes.firstOrNull{it.id==me.userId}
    LazyRow(contentPadding=PaddingValues(horizontal=T.Gutter,vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)){
        item(key="own_note"){NoteTile(me.fullName,me.photoUrl,"Your note",own,me.userId in active,me.userId in seen,true,onEdit,{onAvatar(me.userId)},if(ownNoteReady)null else "Sync note")}
        items(notes.filter{it.id!=me.userId && directory.containsKey(it.id)},key={it.id}){note->
            val user=directory.getValue(note.id)
            NoteTile(user.fullName,user.photoUrl,user.username.ifBlank{user.fullName},note,note.id in active,note.id in seen,false,{onReply(note)},{onAvatar(note.id)})
        }
        item(key="map"){
            Column(Modifier.width(88.dp).clickable(onClick=onMap),horizontalAlignment=Alignment.CenterHorizontally){
                Spacer(Modifier.height(34.dp))
                Box(Modifier.size(65.dp).clip(CircleShape).background(T.Pill),contentAlignment=Alignment.Center){Icon(Icons.Filled.LocationOn,"Friends map",tint=T.Accent,modifier=Modifier.size(28.dp))}
                Text("Map",color=T.Primary,style=MaterialTheme.typography.labelMedium)
                Text("Location off",color=T.Secondary,style=MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun NoteTile(name:String,photo:String,label:String,note:InboxNote?,active:Boolean,seen:Boolean,own:Boolean,onBubble:()->Unit,onAvatar:()->Unit,placeholder:String?=null){
    Column(Modifier.width(104.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Box(Modifier.height(103.dp).fillMaxWidth(),contentAlignment=Alignment.BottomCenter){
            StoryAvatar(name,photo,active,seen,65.dp,onAvatar)
            Surface(modifier=Modifier.align(Alignment.TopCenter).padding(horizontal=2.dp).clickable(onClick=onBubble),
                shape=RoundedCornerShape(16.dp,16.dp,16.dp,5.dp),shadowElevation=4.dp,color=AppAppearance.surfaceFor(Color.White)){
                Column(Modifier.padding(horizontal=9.dp,vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text(note?.text?.ifBlank{"Music"}?:placeholder?:"Leave a note",color=T.Primary,style=MaterialTheme.typography.labelSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                    if(!note?.track.isNullOrBlank()) Text("♫ "+note?.track.orEmpty(),color=T.Accent,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                    if(!note?.artist.isNullOrBlank()) Text(note?.artist.orEmpty(),color=T.Secondary,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }
        }
        Text(label,color=T.Primary,fontWeight=FontWeight.Medium,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
        if(own)Text("Location off",color=T.Secondary,style=MaterialTheme.typography.labelSmall)
    }
}

@Composable
internal fun InboxFilterChips(folder:String,filter:String,primaryUnread:Long,requests:Int,onFolder:(String)->Unit,onFilter:(String)->Unit){
    var menu by remember{mutableStateOf(false)}
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=T.Gutter,vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(7.dp),verticalAlignment=Alignment.CenterVertically){
        Box{
            FilterChip(selected=filter!="All",onClick={menu=true},label={Text(if(filter=="All")"Filters" else filter)},trailingIcon={Icon(Icons.Filled.ArrowDropDown,null)})
            DropdownMenu(expanded=menu,onDismissRequest={menu=false}){listOf("All","Unread","Pinned","Close friends","Media").forEach{value->DropdownMenuItem(text={Text(value)},onClick={onFilter(value);menu=false})}}
        }
        listOf("Primary","Requests","General").forEach{value->
            Surface(onClick={onFolder(value)},shape=RoundedCornerShape(30.dp),color=if(folder==value)T.Selected else T.Pill){
                Row(Modifier.padding(horizontal=13.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    if(value=="Primary"&&primaryUnread>0)Box(Modifier.size(7.dp).clip(CircleShape).background(T.Alert))
                    Text(value,color=T.Primary,fontWeight=if(folder==value)FontWeight.SemiBold else FontWeight.Normal)
                    if(value=="Primary"&&primaryUnread>0)Text(if(primaryUnread>99)"99+" else primaryUnread.toString(),color=T.Secondary)
                    if(value=="Requests"&&requests>0)Text(requests.toString(),color=T.Secondary)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ConversationRow(chat:ChatThread,peer:DirectoryEntry?,uid:String,pref:InboxPreference,activeStory:Boolean,seen:Boolean,onOpen:()->Unit,onAvatar:()->Unit,onAction:(String)->Unit){
    val unread=InboxPolicy.unread(chat,uid,pref)
    var menu by remember{mutableStateOf(false)}
    Box{
        Row(Modifier.fillMaxWidth().combinedClickable(onClick=onOpen,onLongClick={menu=true}).padding(horizontal=T.Gutter,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            StoryAvatar(peer?.fullName?:"User",peer?.photoUrl.orEmpty(),activeStory,seen,onClick=onAvatar)
            Column(Modifier.weight(1f)){
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    Text(peer?.fullName?.ifBlank{peer.username}?:"User",color=T.Primary,fontWeight=if(unread>0)FontWeight.Bold else FontWeight.Normal,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f,fill=false))
                    if(pref.pinned)Icon(Icons.Filled.PushPin,"Pinned",tint=T.Secondary,modifier=Modifier.size(14.dp))
                    if(uid in chat.mutedBy)Icon(Icons.Filled.NotificationsOff,"Muted",tint=T.Secondary,modifier=Modifier.size(14.dp))
                }
                val whenText=chat.updatedAt?.toDate()?.time?.let{MediaUtils.formatRelativeTime(it)}.orEmpty()
                val peerRead=chat.participantUids.firstOrNull{it!=uid}?.let{chat.readAt[it]?.toDate()?.time}
                val seenMessage=unread==0L&&chat.lastSenderId==uid&&peerRead!=null&&peerRead>=(chat.updatedAt?.toDate()?.time?:Long.MAX_VALUE)
                val preview=if(seenMessage) "Seen "+MediaUtils.formatRelativeTime(peerRead!!) else InboxPolicy.preview(chat,uid,pref)+if(whenText.isBlank())"" else " · $whenText"
                Text(preview,color=if(unread>0)T.Primary else T.Secondary,fontWeight=if(unread>0)FontWeight.SemiBold else FontWeight.Normal,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)
            }
            if(unread>0)Box(Modifier.size(9.dp).clip(CircleShape).background(T.Unread))
            IconButton(onClick={menu=true},modifier=Modifier.size(32.dp)){Icon(Icons.Filled.MoreVert,"Conversation options",tint=T.Secondary)}
        }
        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
            listOf(if(pref.pinned)"Unpin" else "Pin",if(uid in chat.mutedBy)"Unmute" else "Mute",if(unread>0)"Mark read" else "Mark unread",if(pref.general)"Move to Primary" else "Move to General","Remove from inbox").forEach{action->DropdownMenuItem(text={Text(action)},onClick={menu=false;onAction(action)})}
        }
    }
}

@Composable
internal fun InboxBottomNav(unread:Long,me:UserProfile,onNav:(String)->Unit){
    HorizontalDivider(color=T.Hairline)
    Row(Modifier.fillMaxWidth().height(59.dp).background(AppAppearance.surfaceFor(Color.White)),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
        IconButton(onClick={onNav("home")}){Icon(Icons.Filled.Home,"Home",tint=T.Primary)}
        IconButton(onClick={onNav("clips")}){Icon(Icons.Filled.PlayArrow,"Clips",tint=T.Primary)}
        Box{IconButton(onClick={onNav("inbox")}){Icon(Icons.AutoMirrored.Filled.Send,"Inbox",tint=T.Accent)};if(unread>0)Box(Modifier.align(Alignment.TopEnd).size(8.dp).clip(CircleShape).background(T.Alert))}
        IconButton(onClick={onNav("search")}){Icon(Icons.Filled.Search,"Search",tint=T.Primary)}
        Box(Modifier.size(38.dp).clickable{onNav("profile")},contentAlignment=Alignment.Center){UserAvatar(me.fullName,me.photoUrl,size=28.dp)}
    }
}

package com.example.ui.screens

import com.example.ui.theme.AppAppearance

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ProfileLinks
import com.example.core.FollowRead
import com.example.core.FollowControlPolicy
import com.example.data.model.*
import com.example.data.repository.FollowRepository
import com.example.data.repository.ConnectionListState
import com.example.data.repository.ProfileRepository
import com.example.ui.MainViewModel
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

@Composable internal fun ProfilePage(title:String,onBack:()->Unit,content:@Composable ColumnScope.()->Unit){
    BackHandler{onBack()}
    Column(Modifier.fillMaxSize().background(ProfileBackground).safeDrawingPadding()){
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back",tint=ProfileInk)}
            Text(title,color=ProfileInk,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
        }
        HorizontalDivider(color=AppAppearance.borderFor(Color(0xFFF1E4E9)))
        content()
    }
}

@Composable internal fun ProfileAvatarScreen(uid:String,me:UserProfile,vm:MainViewModel,onBack:()->Unit,onEdit:()->Unit,onStory:()->Unit){
    val directory by vm.directoryState.collectAsStateWithLifecycle();val entry=directory.firstOrNull{it.userId==uid}
    val blocked by vm.blockedUsersState.collectAsStateWithLifecycle()
    ProfilePage("Profile picture",onBack){
        if(uid!=me.userId&&(entry==null||blocked.any{it.blockedUid==uid})){Text("Profile picture unavailable",Modifier.padding(20.dp));return@ProfilePage}
        val name=if(uid==me.userId)me.fullName else entry?.fullName.orEmpty()
        val photo=if(uid==me.userId)me.photoUrl else entry?.photoUrl.orEmpty()
        Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){UserAvatar(name,photo,size=280.dp)}
        if(uid==me.userId)Row(Modifier.fillMaxWidth().padding(18.dp),horizontalArrangement=Arrangement.spacedBy(9.dp)){
            Button(onClick=onEdit,modifier=Modifier.weight(1f)){Text("Change photo")}
            OutlinedButton(onClick=onStory,modifier=Modifier.weight(1f)){Text("Add story")}
        }
    }
}

@Composable internal fun ProfileShareScreen(uid:String,me:UserProfile,vm:MainViewModel,onBack:()->Unit){
    val context=LocalContext.current;val directory by vm.directoryState.collectAsStateWithLifecycle();val entry=directory.firstOrNull{it.userId==uid}
    val blocked by vm.blockedUsersState.collectAsStateWithLifecycle()
    ProfilePage("Share profile",onBack){
        if(uid!=me.userId&&(entry==null||blocked.any{it.blockedUid==uid})){Text("Profile unavailable",Modifier.padding(20.dp));return@ProfilePage}
        val name=if(uid==me.userId)me.fullName else entry?.fullName.orEmpty()
        val handle=if(uid==me.userId)me.username else entry?.username.orEmpty()
        val photo=if(uid==me.userId)me.photoUrl else entry?.photoUrl.orEmpty()
        val link=remember(uid){ProfileLinks.url(uid)}
        val qr=remember(link){runCatching{val matrix=QRCodeWriter().encode(link,BarcodeFormat.QR_CODE,320,320);Bitmap.createBitmap(matrix.width,matrix.height,Bitmap.Config.ARGB_8888).apply{val pixels=IntArray(matrix.width*matrix.height){i->if(matrix[i%matrix.width,i/matrix.width])android.graphics.Color.BLACK else android.graphics.Color.WHITE};setPixels(pixels,0,width,0,0,width,height)}}.getOrNull()}
        DisposableEffect(qr){onDispose{qr?.recycle()}}
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(15.dp)){
            Surface(shape=RoundedCornerShape(24.dp),color=AppAppearance.surfaceFor(Color.White),border=BorderStroke(1.dp,AppAppearance.borderFor(Color(0xFFE9DDE4))),modifier=Modifier.fillMaxWidth()){
                Column(Modifier.padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
                    UserAvatar(name,photo,size=68.dp)
                    Text(name,fontWeight=FontWeight.Bold,color=ProfileInk);Text("@$handle",color=ProfileAccent)
                    if(qr!=null)Image(qr.asImageBitmap(),"QR code for profile link",Modifier.size(230.dp))else Text("QR unavailable. Copy the link instead.")
                    Text(link,style=MaterialTheme.typography.bodySmall,color=ProfileInk)
                }
            }
            Button(onClick={val cb=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager;cb.setPrimaryClip(ClipData.newPlainText("For You profile",link));vm.showToast("Profile link copied")},modifier=Modifier.fillMaxWidth()){Text("Copy link")}
            OutlinedButton(onClick={try{context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"@$handle on For You\n$link"),"Share profile"))}catch(_:Exception){vm.showToast("Share unavailable")}},modifier=Modifier.fillMaxWidth()){Text("Share profile")}
        }
    }
}

@Composable internal fun ProfileFollowButton(vm:MainViewModel,viewer:String,entry:DirectoryEntry,modifier:Modifier=Modifier,compact:Boolean=false){
    if(viewer==entry.userId)return
    val flow=remember(vm,viewer,entry.userId){vm.followReadState(entry.userId)}
    val actual by flow.collectAsStateWithLifecycle()
    val generation by vm.feedRefreshGeneration.collectAsStateWithLifecycle()
    val actions by vm.followActionsState.collectAsStateWithLifecycle()
    val pending=actions[entry.userId]
    val read=if(actual.generation==generation)actual else FollowRead(null,generation)
    var timedOut by remember(viewer,entry.userId,generation){mutableStateOf(false)}
    LaunchedEffect(read.relationship,generation,entry.userId){
        timedOut=false
        if(read.relationship==null){delay(FollowControlPolicy.READ_TIMEOUT_MS);timedOut=true}
    }
    LaunchedEffect(read,pending){vm.reconcileFollow(entry.userId,read)}
    val control=FollowControlPolicy.control(read,pending,timedOut)
    val action:()->Unit={if(control.retry)vm.retryFollow(entry.userId)else vm.toggleFollow(entry.userId,entry.privateProfile)}
    val tagged=modifier.testTag("follow_"+entry.userId)
    if(compact){
        TextButton(onClick=action,modifier=tagged,enabled=control.enabled,
            colors=ButtonDefaults.textButtonColors(contentColor=if(control.emphasized||control.retry)ProfileAccent else Color(0xFF6F5965))){
            Text(control.label,fontSize=12.sp,fontWeight=FontWeight.SemiBold,maxLines=1)
        }
    }else Button(onClick=action,modifier=tagged,enabled=control.enabled,
        colors=ButtonDefaults.buttonColors(containerColor=if(control.label=="Following")Color(0xFF6F5965)else ProfileAccent)){
        Text(control.label)
    }
}

@Composable internal fun ProfileConnectionsScreen(uid:String,kind:String,me:UserProfile,vm:MainViewModel,onBack:()->Unit,onProfile:(String)->Unit){
    require(kind in listOf("followers","following","followRequests"))
    val repo=remember(vm){vm.followRepo};val scope=rememberCoroutineScope()
    var query by rememberSaveable(uid,kind){mutableStateOf("")}
    var retry by remember(uid,kind,me.userId){mutableIntStateOf(0)}
    val generation by vm.feedRefreshGeneration.collectAsStateWithLifecycle()
    val flow=remember(uid,kind,retry,generation,me.userId){repo.connectionList(uid,kind)}
    val state by key(uid,kind,retry,generation,me.userId){flow.collectAsStateWithLifecycle(initialValue=ConnectionListState.Loading)}
    val snapshot=state as? ConnectionListState.Data
    val ids=if(snapshot?.confirmed==true||uid==me.userId)snapshot?.ids.orEmpty() else emptySet()
    val confirmed=snapshot?.confirmed==true
    val directory by vm.directoryState.collectAsStateWithLifecycle();val blocked by vm.blockedUsersState.collectAsStateWithLifecycle()
    val blockedIds=blocked.map{it.blockedUid}.toSet()
    val visibleIds=ids-blockedIds
    val known=directory.filter{it.userId in visibleIds}.distinctBy{it.userId}
    val missing=(visibleIds-known.map{it.userId}.toSet()).size
    val entries=known.filter{it.fullName.contains(query,true)||it.username.contains(query.trimStart('@'),true)}.sortedBy{it.username.lowercase()}
    var pending by remember(uid,kind,me.userId){mutableStateOf(setOf<String>())}
    var removed by remember(uid,kind,me.userId){mutableStateOf(setOf<String>())}
    var syncWarning by remember(uid,kind,me.userId){mutableStateOf(false)}
    LaunchedEffect(confirmed,ids){
        if(confirmed){removed=removed.filter{it in ids}.toSet();if(removed.isEmpty())syncWarning=false}
    }
    fun refresh(){retry++;vm.retrySocial();syncWarning=false;removed=emptySet()}
    val label=when(kind){"followers"->"followers";"following"->"accounts followed";else->"follow requests"}
    ProfilePage(when(kind){"followers"->"Followers";"following"->"Following";else->"Follow requests"},onBack){
        OutlinedTextField(query,{query=it.take(80)},label={Text("Search people")},singleLine=true,modifier=Modifier.fillMaxWidth().padding(12.dp))
        if(state is ConnectionListState.Loading||state is ConnectionListState.Failure||!confirmed||missing>0||syncWarning){
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                if(state==ConnectionListState.Loading)CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp)
                val message=when(val current=state){
                    ConnectionListState.Loading->"Loading connections…"
                    is ConnectionListState.Failure->if(current.accessDenied)"This connection list is private or unavailable." else "Could not load connections."
                    is ConnectionListState.Data->when{
                        !current.confirmed->if(uid!=me.userId||current.ids.isEmpty())"Waiting for server confirmation." else "Showing cached connections."
                        syncWarning->"Connection update not yet confirmed. Retry to sync."
                        missing>0->"Some accounts could not be loaded."
                        else->"Refreshing connections…"
                    }
                }
                Text(message,modifier=Modifier.weight(1f).padding(horizontal=6.dp),style=MaterialTheme.typography.bodySmall)
                TextButton(onClick=::refresh,enabled=pending.isEmpty(),modifier=Modifier.testTag("connections_retry")){Text("Retry")}
            }
        }
        val displayed=entries.filter{it.userId !in removed}
        if(confirmed&&displayed.isEmpty()){
            val message=when{
                ids.isEmpty()&&query.isBlank()->"No $label yet"
                removed.isNotEmpty()->"Updating connections…"
                missing>0&&query.isBlank()->"Waiting for account details"
                query.isNotBlank()->"No matching people"
                else->"No visible $label"
            }
            Text(message,Modifier.padding(20.dp))
        }
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            items(displayed,key={it.userId}){person->
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    UserAvatar(person.fullName,person.photoUrl,size=48.dp,modifier=Modifier.clickable{onProfile(person.userId)})
                    Column(Modifier.weight(1f).padding(start=9.dp).clickable{onProfile(person.userId)}){Text(person.fullName,fontWeight=FontWeight.SemiBold);Text("@"+person.username,style=MaterialTheme.typography.bodySmall)}
                    val isBusy=person.userId in pending
                    fun act(action:suspend ()->Result<Unit>){
                        if(!confirmed||person.userId in pending)return
                        pending=pending+person.userId;removed=removed+person.userId
                        scope.launch{
                            try{
                                val result=withTimeoutOrNull(FollowControlPolicy.WRITE_TIMEOUT_MS){action()}
                                if(result==null){
                                    removed=removed-person.userId;syncWarning=true
                                    vm.showToast("Could not confirm connection update. Retry to sync.")
                                    retry++
                                }else if(result.isFailure){
                                    removed=removed-person.userId
                                    vm.showToast("Could not update connection. Try again.")
                                }else{
                                    // Retain the optimistic removal until the confirmed list catches up.
                                    delay(FollowControlPolicy.READ_TIMEOUT_MS)
                                    if(person.userId in removed){syncWarning=true;retry++}
                                }
                            }finally{pending=pending-person.userId}
                        }
                    }
                    if(kind=="followRequests"&&uid==me.userId){
                        TextButton(enabled=confirmed&&!isBusy,onClick={act{repo.respond(uid,person.userId,true)}},modifier=Modifier.testTag("accept_"+person.userId)){Text("Accept")}
                        TextButton(enabled=confirmed&&!isBusy,onClick={act{repo.respond(uid,person.userId,false)}},modifier=Modifier.testTag("decline_"+person.userId)){Text("Decline")}
                    }else{
                        if(person.userId!=me.userId)ProfileFollowButton(vm,me.userId,person)
                        if(kind=="followers"&&uid==me.userId)TextButton(enabled=confirmed&&!isBusy,onClick={act{repo.remove(person.userId,uid)}},modifier=Modifier.testTag("remove_follower_"+person.userId)){Text("Remove")}
                    }
                }
            }
        }
    }
}

@Composable internal fun ProfileDashboardScreen(me:UserProfile,vm:MainViewModel,onBack:()->Unit){
    val mine by vm.myPostsState.collectAsStateWithLifecycle()
    val repo=remember(vm){com.example.data.repository.ProfileAnalyticsRepository(vm.socialRepo.firestoreDb)}
    val cutoff=System.currentTimeMillis()-30L*24*60*60*1000
    val recent=mine.filter{it.authorId==me.userId&&(it.createdAt?.toDate()?.time?:0)>=cutoff}
    var retry by remember{mutableIntStateOf(0)}
    var stats by remember(me.userId){mutableStateOf<com.example.data.repository.ProfileAnalytics?>(null)}
    var loading by remember{mutableStateOf(true)}
    var failed by remember{mutableStateOf(false)}
    LaunchedEffect(me.userId,retry){
        loading=true;failed=false
        try{stats=repo.load(me.userId)}catch(e:CancellationException){throw e}catch(_:Exception){failed=true}
        finally{loading=false}
    }
    ProfilePage("Your dashboard",onBack){
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text("Last 30 UTC calendar days",fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
                TextButton(enabled=!loading,onClick={retry++}){Text("Refresh")}
            }
            if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(failed)Text(if(stats==null)"Analytics unavailable. Retry when online." else "Could not refresh. Showing previous results.",color=MaterialTheme.colorScheme.error)
            listOf("Qualified public post views" to stats?.views,"Unique accounts reached" to stats?.reach).forEach{(label,num)->
                Surface(shape=RoundedCornerShape(14.dp),color=AppAppearance.surfaceFor(Color.White),modifier=Modifier.fillMaxWidth()){Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(label);Text(num?.toString()?:"—",fontWeight=FontWeight.Bold,color=ProfileAccent)}}
            }
            Text("One view per signed-in account, per public post, per UTC day: a visible feed card for at least 1 second or an opened post. Reach counts distinct accounts across those posts. Data starts when this feature is enabled; no historical estimates.",style=MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            Text("Posts published in the last 30 days",fontWeight=FontWeight.Bold)
            listOf("Lifetime unique detail opens" to recent.sumOf{it.viewCount},"Likes" to recent.sumOf{it.likesCount},"Comments" to recent.sumOf{it.commentsCount},"Shares" to recent.sumOf{it.shareCount},"Posts" to recent.size.toLong()).forEach{(label,num)->
                Surface(shape=RoundedCornerShape(14.dp),color=AppAppearance.surfaceFor(Color.White),modifier=Modifier.fillMaxWidth()){Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(label);Text(num.toString(),fontWeight=FontWeight.Bold,color=ProfileAccent)}}
            }
            Text("These engagement totals belong to recently published posts, not events within the date window.",style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable internal fun ProfileBannersScreen(me:UserProfile,vm:MainViewModel,onBack:()->Unit){
    val repo=remember(vm){ProfileRepository(vm.socialRepo.firestoreDb)};val scope=rememberCoroutineScope()
    var first by rememberSaveable{mutableStateOf(me.banners.getOrElse(0){""})};var second by rememberSaveable{mutableStateOf(me.banners.getOrElse(1){""})};var third by rememberSaveable{mutableStateOf(me.banners.getOrElse(2){""})}
    var busy by remember{mutableStateOf(false)}
    ProfilePage("Profile banners",onBack){
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Text("Add up to three short labels to your profile.")
            OutlinedTextField(first,{first=it.take(80)},modifier=Modifier.fillMaxWidth(),label={Text("Banner 1")})
            OutlinedTextField(second,{second=it.take(80)},modifier=Modifier.fillMaxWidth(),label={Text("Banner 2")})
            OutlinedTextField(third,{third=it.take(80)},modifier=Modifier.fillMaxWidth(),label={Text("Banner 3")})
            Button(enabled=!busy,onClick={busy=true;scope.launch{try{repo.saveBanners(me.userId,listOf(first,second,third)).onSuccess{vm.showToast("Banners saved");onBack()}.onFailure{vm.showToast(it.message?:"Could not save banners")}}finally{busy=false}}},modifier=Modifier.fillMaxWidth()){Text(if(busy)"Saving…" else "Save banners")}
        }
    }
}

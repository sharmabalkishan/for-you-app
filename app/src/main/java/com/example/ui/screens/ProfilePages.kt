package com.example.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ProfileLinks
import com.example.data.model.*
import com.example.data.repository.FollowRepository
import com.example.data.repository.ProfileRepository
import com.example.ui.MainViewModel
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

@Composable internal fun ProfilePage(title:String,onBack:()->Unit,content:@Composable ColumnScope.()->Unit){
    BackHandler{onBack()}
    Column(Modifier.fillMaxSize().background(ProfileBackground).safeDrawingPadding()){
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back",tint=ProfileInk)}
            Text(title,color=ProfileInk,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.titleLarge)
        }
        HorizontalDivider(color=Color(0xFFF1E4E9))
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
            Surface(shape=RoundedCornerShape(24.dp),color=Color.White,border=BorderStroke(1.dp,Color(0xFFE9DDE4)),modifier=Modifier.fillMaxWidth()){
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
    val repo=vm.followRepo;val scope=rememberCoroutineScope()
    val flow=remember(vm,viewer,entry.userId){vm.followRelationshipState(entry.userId)}
    val actual by flow.collectAsStateWithLifecycle()
    var optimistic by remember(entry.userId){mutableStateOf<String?>(null)}
    var busy by remember(entry.userId){mutableStateOf(false)}
    val state=optimistic?:actual
    LaunchedEffect(actual,busy){if(!busy&&actual==optimistic)optimistic=null}
    if(viewer==entry.userId)return
    val action: () -> Unit = action@{
        if(busy||actual==null)return@action
        if(actual=="unavailable"){vm.retrySocial();return@action}
        val next=if(state=="following"||state=="requested")"none" else if(entry.privateProfile)"requested" else "following"
        busy=true;optimistic=next
        scope.launch{try{val result=if(next=="none")repo.remove(viewer,entry.userId)else repo.follow(viewer,entry.userId,entry.privateProfile);result.onFailure{optimistic=null;vm.showToast("Could not update follow. Check your connection or try again.")}}
            finally{busy=false};delay(2500);optimistic=null}
    }
    val title=when(state){"following"->"Following";"requested"->"Requested";"unavailable"->"Retry";null->"Connecting…";else->"Follow"}
    if(compact){
        TextButton(onClick=action, modifier=modifier, enabled=!busy&&actual!=null,
            colors=ButtonDefaults.textButtonColors(contentColor=if(state=="none")ProfileAccent else Color(0xFF6F5965))){
            Text(title, fontSize=12.sp, fontWeight=FontWeight.SemiBold, maxLines=1)
        }
    }else Button(onClick=action,modifier=modifier,enabled=!busy&&actual!=null,colors=ButtonDefaults.buttonColors(containerColor=if(state=="following")Color(0xFF6F5965)else ProfileAccent)){
        Text(title)
    }
}

@Composable internal fun ProfileConnectionsScreen(uid:String,kind:String,me:UserProfile,vm:MainViewModel,onBack:()->Unit,onProfile:(String)->Unit){
    require(kind in listOf("followers","following","followRequests"))
    val repo=remember(vm){FollowRepository(vm.socialRepo.firestoreDb)};val scope=rememberCoroutineScope()
    var query by rememberSaveable(uid,kind){mutableStateOf("")};var retry by remember{mutableIntStateOf(0)}
    val generation by vm.feedRefreshGeneration.collectAsStateWithLifecycle()
    val flow=remember(uid,kind,retry,generation){repo.ids(uid,kind)}
    val ids by flow.collectAsStateWithLifecycle(initialValue=null)
    val directory by vm.directoryState.collectAsStateWithLifecycle();val blocked by vm.blockedUsersState.collectAsStateWithLifecycle()
    val entries=directory.filter{it.userId in ids.orEmpty()&&blocked.none{b->b.blockedUid==it.userId}&&(it.fullName.contains(query,true)||it.username.contains(query,true))}.sortedBy{it.username}
    var pending by remember{mutableStateOf(setOf<String>())}
    var removed by remember{mutableStateOf(setOf<String>())}
    LaunchedEffect(ids){removed=removed.filter{it in ids.orEmpty()}.toSet()}
    ProfilePage(when(kind){"followers"->"Followers";"following"->"Following";else->"Follow requests"},onBack){
        OutlinedTextField(query,{query=it},label={Text("Search people")},singleLine=true,modifier=Modifier.fillMaxWidth().padding(12.dp))
        if(ids==null){Text("Syncing list or access is restricted",Modifier.padding(16.dp));TextButton(onClick={retry++}){Text("Retry")}}
        else if(entries.filter{it.userId !in removed}.isEmpty())Text(if(ids?.isEmpty()==true && query.isBlank()) "No "+when(kind){"followers"->"followers";"following"->"accounts followed";else->"follow requests"}+" yet" else "No matching people",Modifier.padding(20.dp))
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
            items(entries.filter{it.userId !in removed},key={it.userId}){person->
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    UserAvatar(person.fullName,person.photoUrl,size=48.dp,modifier=Modifier.clickable{onProfile(person.userId)})
                    Column(Modifier.weight(1f).padding(start=9.dp).clickable{onProfile(person.userId)}){Text(person.fullName,fontWeight=FontWeight.SemiBold);Text("@"+person.username,style=MaterialTheme.typography.bodySmall)}
                    val isBusy=person.userId in pending
                    fun act(action:suspend ()->Result<Unit>,hide:Boolean){if(isBusy)return;pending=pending+person.userId;if(hide)removed=removed+person.userId;scope.launch{try{action().onFailure{removed=removed-person.userId;vm.showToast(it.message?:"Could not update connection")}}finally{pending=pending-person.userId}}}
                    if(kind=="followRequests"&&uid==me.userId){
                        TextButton(enabled=!isBusy,onClick={act({repo.respond(uid,person.userId,true)},true)}){Text("Accept")}
                        TextButton(enabled=!isBusy,onClick={act({repo.respond(uid,person.userId,false)},true)}){Text("Decline")}
                    }else{
                        if(person.userId!=me.userId)ProfileFollowButton(vm,me.userId,person)
                        if(kind=="followers"&&uid==me.userId)TextButton(enabled=!isBusy,onClick={act({repo.remove(person.userId,uid)},true)}){Text("Remove")}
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
                Surface(shape=RoundedCornerShape(14.dp),color=Color.White,modifier=Modifier.fillMaxWidth()){Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(label);Text(num?.toString()?:"—",fontWeight=FontWeight.Bold,color=ProfileAccent)}}
            }
            Text("One view per signed-in account, per public post, per UTC day: a visible feed card for at least 1 second or an opened post. Reach counts distinct accounts across those posts. Data starts when this feature is enabled; no historical estimates.",style=MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            Text("Posts published in the last 30 days",fontWeight=FontWeight.Bold)
            listOf("Lifetime unique detail opens" to recent.sumOf{it.viewCount},"Likes" to recent.sumOf{it.likesCount},"Comments" to recent.sumOf{it.commentsCount},"Shares" to recent.sumOf{it.shareCount},"Posts" to recent.size.toLong()).forEach{(label,num)->
                Surface(shape=RoundedCornerShape(14.dp),color=Color.White,modifier=Modifier.fillMaxWidth()){Row(Modifier.padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween){Text(label);Text(num.toString(),fontWeight=FontWeight.Bold,color=ProfileAccent)}}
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

package com.example.ui.screens

import com.example.ui.theme.AppAppearance

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FeedMediaPolicy
import com.example.core.ProfileLinks
import com.example.core.RepostPolicy
import com.example.core.RepostPhase
import com.example.data.model.*
import com.example.data.repository.FollowRepository
import com.example.data.repository.ProfileRepository
import com.example.data.repository.RepostMediaRead
import com.example.ui.MainViewModel
import com.example.ui.components.MediaImage
import com.example.ui.components.UserAvatar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal val ProfileBackground get() = AppAppearance.backgroundFor(Color(0xFFFFFCF9))
internal val ProfileInk get() = AppAppearance.inkFor(Color(0xFF2C2030))
internal val ProfileAccent get() = AppAppearance.accentFor(Color(0xFF9C4B67))
private val ProfileTint get() = AppAppearance.tintFor(Color(0xFFF6E8EC))
internal data class ProfileActions(
    val onBack:()->Unit={},val onEdit:()->Unit={},val onSettings:()->Unit={},val onCreate:()->Unit={},
    val onPost:(String)->Unit={},val onAvatar:(String)->Unit={},val onConnections:(String,String)->Unit={_,_->},
    val onShare:(String)->Unit={},val onDashboard:()->Unit={},val onBanners:()->Unit={},val onProfile:(String)->Unit={},
    val onStory:(List<StoryV2>)->Unit={},val onLegacyStory:(List<Story>)->Unit={}
)

@Composable
internal fun ProfileScreen(viewModel:MainViewModel,me:UserProfile,actions:ProfileActions){
    val mine by viewModel.myPostsState.collectAsStateWithLifecycle()
    ProfileBody(viewModel,me,DirectoryEntry(userId=me.userId,fullName=me.fullName,username=me.username,photoUrl=me.photoUrl,bio=me.bio,
        links=me.links,banners=me.banners,category=me.category,privateProfile=me.privateProfile),mine,actions)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ProfileBody(vm:MainViewModel,me:UserProfile,entry:DirectoryEntry,source:List<Post>,actions:ProfileActions,otherActions:@Composable ()->Unit={}){
    val uid=entry.userId;val own=uid==me.userId
    val scope=rememberCoroutineScope();val context=LocalContext.current
    val followRepo=remember(vm){FollowRepository(vm.socialRepo.firestoreDb)}
    val repo=remember(vm){ProfileRepository(vm.socialRepo.firestoreDb)}
    val generation by vm.feedRefreshGeneration.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val followerFlow=remember(uid,generation){followRepo.ids(uid,"followers")};val followingFlow=remember(uid,generation){followRepo.ids(uid,"following")}
    val followers by key(uid,me.userId,generation){followerFlow.collectAsStateWithLifecycle(initialValue=null)}
    val following by key(uid,me.userId,generation){followingFlow.collectAsStateWithLifecycle(initialValue=null)}
    val friends by vm.feedFriendIdsState.collectAsStateWithLifecycle()
    val myFollowing by vm.followingIdsState.collectAsStateWithLifecycle()
    val followsAuthor=uid in myFollowing.orEmpty()
    val blocked by vm.blockedUsersState.collectAsStateWithLifecycle();val blockedIds=blocked.map{it.blockedUid}.toSet()
    val directory by vm.directoryState.collectAsStateWithLifecycle()
    val feed by vm.feedPostsState.collectAsStateWithLifecycle()
    val legacy by vm.storiesState.collectAsStateWithLifecycle()
    var now by remember{mutableLongStateOf(System.currentTimeMillis())}
    LaunchedEffect(uid){while(true){now=System.currentTimeMillis();delay(15_000)}}
    var storyRetry by remember(uid){mutableIntStateOf(0)}
    val storyFlow=remember(uid,me.userId,friends,followsAuthor,storyRetry,generation){vm.storyV2Repo.observeForProfile(me.userId,uid,uid in friends,followsAuthor)
        .map<List<StoryV2>,UiState<List<StoryV2>>>{UiState.Success(it)}.catch{if(it is CancellationException)throw it;emit(UiState.Error("Story ring could not sync."))}}
    val storyState by storyFlow.collectAsStateWithLifecycle(initialValue=UiState.Loading)
    val stories=(storyState as? UiState.Success)?.data.orEmpty().filter{it.authorId==uid&&it.isActive(now)}
    val oldStories=legacy.filter{it.authorId==uid&&it.expiresAtMillis>now&&(own||it.audience=="public"||(it.audience=="friends"&&uid in friends))}
    val active=stories.isNotEmpty()||oldStories.isNotEmpty()
    val seenNow by vm.storyV2Repo.recordedSeenIds.collectAsStateWithLifecycle()
    var previouslySeen by remember(uid){mutableStateOf(emptySet<String>())}
    LaunchedEffect(stories.map{it.id},me.userId){previouslySeen=stories.filter{vm.storyV2Repo.seen(it.id,me.userId)}.map{it.id}.toSet()}
    val ringSeen=!own&&stories.isNotEmpty()&&oldStories.isEmpty()&&stories.all{it.id in (seenNow+previouslySeen)}
    fun avatar(){
        val fresh=System.currentTimeMillis()
        val valid=stories.filter{it.isActive(fresh)}
        val older=oldStories.filter{it.expiresAtMillis>fresh}
        when{valid.isNotEmpty()->actions.onStory(valid);older.isNotEmpty()->actions.onLegacyStory(older);storyState is UiState.Loading->vm.showToast("Loading stories. Try again in a moment.");else->actions.onAvatar(uid)}
    }
    val feedFriends by vm.feedFriendIdsState.collectAsStateWithLifecycle()
    fun canSee(post:Post):Boolean=com.example.core.PostAccessPolicy.accessible(post,me.userId,feedFriends,blockedIds)
    val authoredFlow=remember(uid,me.userId,feedFriends,generation){repo.observeProfilePosts(me.userId,uid,uid in feedFriends)}
    val directPosts by authoredFlow.collectAsStateWithLifecycle(initialValue=emptyList())
    val authored=(source+directPosts).filter{it.authorId==uid&&canSee(it)}.distinctBy{it.id}.sortedByDescending{it.createdAt?.seconds?:0}
    val pinFlow=remember(uid,own,generation){if(own)vm.pinnedPostsState else repo.observePins(uid)}
    val pins by pinFlow.collectAsStateWithLifecycle(initialValue=null)
    var clearPins by remember(uid){mutableStateOf(false)}
    val rankedAuthored=authored.sortedWith(compareBy<Post>{pins.orEmpty().indexOf(it.id).let{index->if(index<0)Int.MAX_VALUE else index}}.thenByDescending{it.createdAt?.seconds?:0})
    var tab by rememberSaveable(uid){mutableIntStateOf(0)}
    var repostTabRetry by remember(uid,me.userId){mutableIntStateOf(0)}
    val repostsRestricted=!own&&(entry.privateProfile||uid in blockedIds)
    val myRepostActions by vm.repostActions.collectAsStateWithLifecycle()
    val myRepostRetrying by vm.repostRetrying.collectAsStateWithLifecycle()
    val repostNeedsRetry=own&&myRepostActions.values.any{it.phase==RepostPhase.RETRY}
    // Attach the other-user list and source documents only on Reposts. Own markers are shared with cards.
    val repostMarkerFlow:Flow<Set<String>?> = remember(vm,uid,me.userId,tab,generation,repostTabRetry,repostsRestricted){
        when{
            tab!=2||repostsRestricted->flowOf(null)
            own->vm.repostIdsState
            else->repo.repostIds(uid)
        }
    }
    val markerIds by key(uid,me.userId,tab,generation,repostTabRetry,repostsRestricted){
        repostMarkerFlow.collectAsStateWithLifecycle(initialValue=null)
    }
    val visibleMarkerIds=if(repostsRestricted||(own&&myRepostRetrying))null else markerIds
    val repostMediaFlow:Flow<RepostMediaRead?> = remember(uid,me.userId,tab,generation,repostTabRetry,visibleMarkerIds){
        if(tab!=2||visibleMarkerIds==null)flowOf(null)
        else repo.observeRepostMedia(visibleMarkerIds).map<RepostMediaRead,RepostMediaRead?>{it}
    }
    val repostMedia by key(uid,me.userId,tab,generation,repostTabRetry,visibleMarkerIds){
        repostMediaFlow.collectAsStateWithLifecycle(initialValue=null)
    }
    var repostTimedOut by remember(uid,me.userId,tab,generation,repostTabRetry){mutableStateOf(false)}
    LaunchedEffect(uid,tab,generation,repostTabRetry,visibleMarkerIds,repostMedia?.pending){
        repostTimedOut=false
        if(tab==2&&!repostsRestricted&&(visibleMarkerIds==null||repostMedia==null||(repostMedia?.pending?:0)>0)){
            delay(RepostPolicy.READ_TIMEOUT_MS);repostTimedOut=true
        }
    }
    fun retryRepostTab(){
        repostTabRetry++
        if(own)vm.retryReposts()
    }
    val taggedFlow=remember(uid,me.userId,generation){repo.observeTagged(uid,me.userId)}
    val directTagged by taggedFlow.collectAsStateWithLifecycle(initialValue=emptyList())
    val tagged=(directTagged+(feed as? UiState.Success)?.data.orEmpty()+source).filter{uid in it.taggedUserIds&&canSee(it)}.distinctBy{it.id}.sortedByDescending{it.createdAt?.seconds?:0}
    val displayed=when(tab){1->authored.filter{it.mediaType=="video"};2->if(repostsRestricted||visibleMarkerIds==null)emptyList() else repostMedia?.posts.orEmpty().filter{it.id in visibleMarkerIds&&it.audience=="public"&&canSee(it)};3->tagged;else->rankedAuthored}
    val repostStatus=if(tab!=2)null else when{
        repostsRestricted->"Reposts are private or unavailable."
        own&&myRepostRetrying->"Syncing reposts…"
        repostNeedsRetry->"Repost update unconfirmed."
        visibleMarkerIds==null||repostMedia==null->if(repostTimedOut)"Could not sync reposts." else "Syncing reposts…"
        (repostMedia?.pending?:0)>0->if(repostTimedOut)"Some reposts could not sync." else "Loading reposted media…"
        visibleMarkerIds.isEmpty()->"No public reposts yet"
        displayed.isEmpty()->"Reposted posts are no longer public or available."
        (repostMedia?.unavailable?:0)>0->"Some reposts are no longer public or available."
        repostMedia?.limited==true->"Showing up to ${RepostPolicy.PROFILE_LIMIT} reposts."
        else->null
    }
    fun launchLink(raw:String){val safe=ProfileLinks.safeLink(raw)?:return;try{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(safe)))}catch(_:Exception){vm.showToast("No browser is available.")}}
    fun whatsapp(){val phone=ProfileLinks.phone(me.whatsappPhone);if(phone.isNullOrBlank()){actions.onEdit();return}
        val uri=Uri.parse("https://wa.me/$phone")
        try{context.startActivity(Intent(Intent.ACTION_VIEW,uri).setPackage("com.whatsapp"))}catch(_:Exception){
            try{context.startActivity(Intent(Intent.ACTION_VIEW,uri))}catch(_:Exception){vm.showToast("WhatsApp or browser unavailable.")}
        }
    }
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(isRefreshing=refreshing,onRefresh=vm::refreshDiscovery,modifier=Modifier.fillMaxSize()) {
    LazyVerticalGrid(columns=GridCells.Fixed(3),modifier=Modifier.fillMaxSize().background(ProfileBackground),contentPadding=PaddingValues(bottom=16.dp),horizontalArrangement=Arrangement.spacedBy(3.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
        item(span={GridItemSpan(3)}){
            Column(Modifier.padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                Row(Modifier.fillMaxWidth().height(56.dp),verticalAlignment=Alignment.CenterVertically){
                    if(!own)IconButton(onClick=actions.onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back",tint=ProfileInk)}
                    Text("@"+entry.username,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold,color=ProfileInk,modifier=Modifier.weight(1f),maxLines=1)
                    if(own){IconButton(onClick=actions.onSettings,modifier=Modifier.testTag("profile_settings_button")){Icon(Icons.Filled.Menu,"Settings and activity",tint=ProfileInk)}}
                    else IconButton(onClick={actions.onShare(uid)}){Icon(Icons.Filled.Share,"Share profile",tint=ProfileInk)}
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
                    Box{
                        UserAvatar(entry.fullName,entry.photoUrl,size=88.dp,showStoryRing=active,storySeen=ringSeen,modifier=Modifier.clickable{avatar()}.testTag("profile_avatar"))
                        if(own)Surface(shape=CircleShape,color=ProfileAccent,modifier=Modifier.align(Alignment.BottomEnd).size(28.dp).clickable{actions.onCreate()}){Box(contentAlignment=Alignment.Center){Icon(Icons.Filled.Add,"Add story or media",tint=Color.White,modifier=Modifier.size(18.dp))}}
                    }
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        Text(entry.fullName,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold,color=ProfileInk)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(2.dp)){
                            ProfileMetric("Posts",authored.size.toString(),Modifier.weight(1f))
                            ProfileMetric("Followers",followers?.size?.toString()?:"—",Modifier.weight(1f)){actions.onConnections(uid,"followers")}
                            ProfileMetric("Following",following?.size?.toString()?:"—",Modifier.weight(1f)){actions.onConnections(uid,"following")}
                        }
                    }
                }
                if(storyState is UiState.Error)Row(verticalAlignment=Alignment.CenterVertically){Text("Stories unavailable.",color=ProfileAccent,modifier=Modifier.weight(1f));TextButton(onClick={storyRetry++}){Text("Retry")};TextButton(onClick={actions.onAvatar(uid)}){Text("Avatar")}}
                if(entry.category.isNotBlank())Text(entry.category,color=ProfileAccent,style=MaterialTheme.typography.labelMedium)
                if(entry.bio.isNotBlank())Text(entry.bio,color=ProfileInk,style=MaterialTheme.typography.bodyMedium)
                val mentions=Regex("@([A-Za-z0-9._]{2,40})").findAll(entry.bio).map{it.groupValues[1]}.distinct().take(5).toList()
                if(mentions.isNotEmpty())Row(Modifier.horizontalScroll(rememberScrollState())){mentions.forEach{handle->TextButton(onClick={directory.firstOrNull{it.username.equals(handle,true)}?.let{actions.onProfile(it.userId)}?:vm.showToast("Profile unavailable")}){Text("@$handle")}}}
                entry.links.mapNotNull(ProfileLinks::safeLink).take(3).forEach{url->Surface(shape=RoundedCornerShape(18.dp),color=ProfileTint,modifier=Modifier.clickable{launchLink(url)}){Row(Modifier.padding(horizontal=10.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Filled.Link,"External link",modifier=Modifier.size(16.dp),tint=ProfileAccent);Spacer(Modifier.width(5.dp));Text(url.removePrefix("https://"),maxLines=1,color=ProfileAccent,style=MaterialTheme.typography.labelMedium)}}}
                if(entry.banners.isNotEmpty()||own)Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)){
                    entry.banners.take(3).forEach{label->Surface(shape=RoundedCornerShape(9.dp),color=ProfileTint){Text(label,Modifier.padding(8.dp),color=ProfileInk)}}
                    if(own)OutlinedButton(onClick=actions.onBanners){Text("+ Add banners")}
                }
                if(own){
                    Surface(shape=RoundedCornerShape(16.dp),color=ProfileTint,modifier=Modifier.fillMaxWidth().clickable(onClick=actions.onDashboard)){
                        Row(Modifier.padding(13.dp),verticalAlignment=Alignment.CenterVertically){Icon(Icons.Filled.BarChart,null,tint=ProfileAccent);Spacer(Modifier.width(9.dp));Column(Modifier.weight(1f)){Text("Your dashboard",fontWeight=FontWeight.SemiBold,color=ProfileInk);Text("Views, reach & engagement",style=MaterialTheme.typography.labelMedium,color=ProfileAccent)};Icon(Icons.Filled.ChevronRight,"Open dashboard",tint=ProfileAccent)}
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Button(onClick=actions.onEdit,modifier=Modifier.weight(1f).testTag("edit_profile_button"),colors=ButtonDefaults.buttonColors(containerColor=ProfileAccent),shape=RoundedCornerShape(12.dp)){Text("Edit profile")}
                        OutlinedButton(onClick={actions.onShare(uid)},modifier=Modifier.weight(1f),shape=RoundedCornerShape(12.dp)){Text("Share profile")}
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                        if(pins.orEmpty().isNotEmpty())TextButton(onClick={clearPins=true}){Text("Clear pins (${pins.orEmpty().size})")}
                    }
                }else otherActions()
                com.example.ui.screens.stories.StoryHighlightsRow(vm.storyV2Repo,me.userId,uid,uid in friends,followsAuthor)
            }
        }
        item(span={GridItemSpan(3)}){
            Column{
                HorizontalDivider(color=ProfileTint)
                Row(Modifier.fillMaxWidth()){
                    listOf("Posts","Clips","Reposts","Tagged").forEachIndexed{i,label->
                        Column(Modifier.weight(1f).clickable{tab=i}.padding(top=11.dp),horizontalAlignment=Alignment.CenterHorizontally){
                            Text(label,style=MaterialTheme.typography.labelMedium,color=if(tab==i)ProfileAccent else ProfileInk,fontWeight=if(tab==i)FontWeight.Bold else FontWeight.Normal)
                            Spacer(Modifier.height(9.dp));Box(Modifier.fillMaxWidth().height(3.dp).background(if(tab==i)ProfileAccent else Color.Transparent))
                        }
                    }
                }
            }
        }
        if(tab==2&&repostStatus!=null)item(span={GridItemSpan(3)}){
            Column(Modifier.fillMaxWidth().padding(20.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text(repostStatus,color=ProfileInk)
                if(!repostsRestricted&&!(own&&myRepostRetrying)&&(repostTimedOut||repostNeedsRetry||(repostMedia?.unavailable?:0)>0))TextButton(onClick=::retryRepostTab){Text("Retry")}
            }
        }
        if(displayed.isEmpty()&&tab!=2)item(span={GridItemSpan(3)}){Column(Modifier.fillMaxWidth().padding(30.dp),horizontalAlignment=Alignment.CenterHorizontally){Text(listOf("No posts yet","No clips yet","No public reposts yet","No tagged posts yet")[tab],color=ProfileInk);if(own&&tab==0)TextButton(onClick=actions.onCreate){Text("Create a post")}}}
        else if(displayed.isNotEmpty())items(displayed,key={it.id}){post->ProfileMediaTile(post,pinned=tab==0&&post.id in pins.orEmpty()&&post.audience=="public"){actions.onPost(post.id)}}
    }
    }
    if(clearPins)AlertDialog(onDismissRequest={clearPins=false},title={Text("Clear pinned posts?")},text={Text("Posts will remain on your profile. Only their pinned position will be removed.")},confirmButton={TextButton(onClick={clearPins=false;scope.launch{repo.clearPins(uid).onSuccess{vm.showToast("Pins cleared")}.onFailure{vm.showToast("Could not clear pins")}}}){Text("Clear pins")}},dismissButton={TextButton(onClick={clearPins=false}){Text("Cancel")}})
}
@Composable internal fun ProfileMetric(label:String,value:String,modifier:Modifier=Modifier,onClick:(()->Unit)?=null){
    Column(modifier.then(if(onClick!=null)Modifier.clickable(onClick=onClick)else Modifier),horizontalAlignment=Alignment.CenterHorizontally){
        Text(value,fontWeight=FontWeight.Bold,color=ProfileInk,style=MaterialTheme.typography.titleMedium)
        Text(label,color=ProfileInk,style=MaterialTheme.typography.labelSmall,maxLines=1)
    }
}
@Composable internal fun ProfileMediaTile(post:Post,pinned:Boolean=false,onOpen:()->Unit){
    Box(Modifier.aspectRatio(1f).background(Color(0xFF473B48)).clickable(onClick=onOpen)){
        if(com.example.core.CarouselMediaPolicy.kindAt(post,0)=="image")PostSlotImage(post,0,post.caption,Modifier.fillMaxSize())
        else ProfileVideoThumbnail(post, Modifier.fillMaxSize())
        if(post.mediaType=="video"||post.mediaUrls.size>1)Icon(if(post.mediaType=="video")Icons.Filled.PlayArrow else Icons.Filled.Collections,"Media type",tint=Color.White,modifier=Modifier.align(Alignment.TopEnd).padding(5.dp).size(19.dp))
        if(pinned)Icon(Icons.Filled.PushPin,"Pinned to profile",tint=Color.White,modifier=Modifier.align(Alignment.TopStart).padding(5.dp).size(20.dp))
        if(post.viewCount>0)Text("${post.viewCount} opens",color=Color.White,style=MaterialTheme.typography.labelSmall,modifier=Modifier.align(Alignment.BottomStart).background(Color.Black.copy(alpha=.55f)).padding(4.dp))
    }
}

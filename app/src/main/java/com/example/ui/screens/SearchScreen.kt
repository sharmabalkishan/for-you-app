package com.example.ui.screens

import com.example.ui.theme.AppAppearance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.core.DiscoveryCatalog
import com.example.core.DiscoveryRead
import com.example.core.DiscoveryReadPolicy
import com.example.data.repository.DiscoveryRepository
import com.example.data.repository.getAppFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.DiscoveryPolicy
import com.example.data.model.Post
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.AppearanceBackground as SoftLoveBackground
import com.example.ui.theme.AppearanceBorder as SoftLoveBorder
import com.example.ui.theme.AppearanceDarkText as SoftLoveDarkText
import com.example.ui.theme.AppearanceDeepPink as SoftLoveDeepPink
import com.example.ui.theme.AppearanceSecondaryText as SoftLoveSecondaryText

private enum class DiscoveryTab(val label:String){EXPLORE("Explore"),PEOPLE("People"),TOPICS("Topics"),CLIPS("Clips"),CODE("Friend code")}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenPost: (String) -> Unit,
    embedded: Boolean = false,
    onOpenFriends: (() -> Unit)? = null,
    onOpenRequests: (() -> Unit)? = null
) {
    BackHandler(enabled = !embedded) { onBack() }
    // Ranking may use the existing non-authoritative follow hint, never for access control.
    val following by viewModel.followingIdsState.collectAsStateWithLifecycle()
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val reader = remember(context,me.userId) { DiscoveryRepository(getAppFirestore(context)) }
    var query by rememberSaveable(me.userId) { mutableStateOf("") }
    var tabName by rememberSaveable(me.userId,embedded) { mutableStateOf(if(embedded)DiscoveryTab.EXPLORE.name else DiscoveryTab.PEOPLE.name) }
    val tab=DiscoveryTab.valueOf(tabName)
    var topic by rememberSaveable(me.userId){mutableStateOf<String?>(null)}
    val media = tab != DiscoveryTab.PEOPLE && tab != DiscoveryTab.CODE
    var generation by remember(me.userId) { mutableIntStateOf(0) }
    var attempted by remember(me.userId) { mutableIntStateOf(0) }
    var read by remember(me.userId,media,generation) { mutableStateOf<DiscoveryRead<DiscoveryCatalog>>(DiscoveryRead.Loading) }
    var timedOut by remember(me.userId,media,generation) { mutableStateOf(false) }
    val loading = read is DiscoveryRead.Loading
    LaunchedEffect(loading,me.userId,media,generation) {
        timedOut=false
        if (loading) {
            delay(DiscoveryReadPolicy.READ_TIMEOUT_MS)
            timedOut=true
        }
    }
    LaunchedEffect(reader,me.userId,media,generation,lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            read=DiscoveryRead.Loading
            if(generation>attempted) {
                attempted=generation
                if(!reader.refresh(me.userId,media)) {
                    read=DiscoveryRead.Failed
                    return@repeatOnLifecycle
                }
            }
            reader.observe(me.userId,media).collect { read=it }
        }
    }
    val catalog=(read as? DiscoveryRead.Confirmed)?.value
    val directory=catalog?.directory.orEmpty()
    val blockedIds=catalog?.blocked.orEmpty()
    val publicPosts=remember(catalog,me.userId){
        catalog?.let{DiscoveryReadPolicy.publicMedia(it,me.userId)}.orEmpty()
    }
    val refresh:()->Unit={ generation++ }
    val matched=remember(publicPosts,query,topic,tab){
        publicPosts.filter{(tab!=DiscoveryTab.CLIPS||it.mediaType=="video")&&
            (topic?.let{tag->tag in DiscoveryPolicy.hashtags(it.caption)}?:DiscoveryPolicy.matches(it,query))}
    }
    val ids=remember(matched){matched.map{it.id}.toSet()}
    // Engagement updates don't move tiles while a person is scrolling; refreshing or a new query can reorder.
    val candidates=remember(ids,generation,query,tab,following){
        DiscoveryPolicy.ranked(DiscoveryPolicy.recent(matched).take(500),following.orEmpty(),System.currentTimeMillis())
    }
    var order by remember(generation,query,tab,topic){mutableStateOf(emptyList<String>())}
    val rankedIds=DiscoveryPolicy.ordered(order,candidates)
    SideEffect{if(order!=rankedIds)order=rankedIds}
    val ranked=remember(matched,rankedIds){val index=matched.associateBy{it.id};rankedIds.mapNotNull{index[it]}}
    val people=remember(directory,query,tab,blockedIds,me.userId){DiscoveryPolicy.people(directory,me.userId,blockedIds,query,tab==DiscoveryTab.CODE)}
    val topics=remember(publicPosts,query){DiscoveryPolicy.topics(publicPosts,query)}
    val scrollKey=Triple(tab,topic,query)
    Column(Modifier.fillMaxSize().background(AppAppearance.backgroundFor(Color(0xFFFFFBFC))).then(if(embedded)Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing))){
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
            if(!embedded)IconButton(onClick=onBack){Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back")}
            OutlinedTextField(value=query,onValueChange={
                query=it.take(100);topic=null
                if(tab!=DiscoveryTab.CODE&&query.startsWith("@"))tabName=DiscoveryTab.PEOPLE.name
                else if(tab!=DiscoveryTab.CODE&&query.startsWith("#"))tabName=DiscoveryTab.TOPICS.name
            },placeholder={Text(if(tab==DiscoveryTab.CODE)"Enter exact friend code" else "Find people, clips or #topics")},
                leadingIcon={Icon(Icons.Filled.Search,null)},
                trailingIcon={if(query.isNotBlank())IconButton(onClick={query="";topic=null}){Icon(Icons.Filled.Close,"Clear search")}},
                singleLine=true,shape=RoundedCornerShape(16.dp),modifier=Modifier.weight(1f).testTag("search_input"))
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=2.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
            DiscoveryTab.entries.forEach{choice->
                FilterChip(selected=tab==choice,onClick={tabName=choice.name;topic=null;if(choice==DiscoveryTab.CODE)query=""},label={Text(choice.label)},modifier=Modifier.testTag("discover_"+choice.name.lowercase()))
            }
        }
        if(onOpenFriends!=null||onOpenRequests!=null){
            Row(Modifier.fillMaxWidth().padding(horizontal=12.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                onOpenFriends?.let{TextButton(onClick=it){Text("Friends")}}
                onOpenRequests?.let{TextButton(onClick=it){Text("Requests")}}
            }
        }
        HorizontalDivider(color=SoftLoveBorder)
        PullToRefreshBox(isRefreshing=generation>0&&loading&&!timedOut,onRefresh=refresh,modifier=Modifier.weight(1f).fillMaxWidth()){
            key(scrollKey){
                LazyVerticalGrid(columns=GridCells.Fixed(2),modifier=Modifier.fillMaxSize().testTag("discovery_results"),
                    contentPadding=PaddingValues(12.dp),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    when {
                        read is DiscoveryRead.Failed || (loading && timedOut) -> item(span={GridItemSpan(2)}) {
                            EmptyStateCard(title="Could not verify discovery",subtitle="Connect and retry to load current results.",actionLabel="Retry",onAction=refresh)
                        }
                        loading -> item(span={GridItemSpan(2)}) {
                            Box(Modifier.fillMaxWidth().padding(40.dp),contentAlignment=Alignment.Center){CircularProgressIndicator(color=SoftLoveDeepPink)}
                        }
                        else -> when(tab){
                        DiscoveryTab.PEOPLE,DiscoveryTab.CODE->{
                            if(people.isEmpty())item(span={GridItemSpan(2)}){EmptyStateCard(
                                title=if(tab==DiscoveryTab.CODE&&query.isBlank())"Enter a friend code" else "No matching people",
                                subtitle=if(tab==DiscoveryTab.CODE)"Use the exact code to open the account." else "Try a different name or handle.",
                                actionLabel="Retry",onAction=refresh)}
                            items(people,key={it.userId},span={GridItemSpan(2)}){entry->
                                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppAppearance.surfaceFor(Color.White))
                                    .clickable{onOpenProfile(entry.userId)}.padding(11.dp),verticalAlignment=Alignment.CenterVertically){
                                    UserAvatar(entry.fullName,entry.photoUrl,size=46.dp)
                                    Spacer(Modifier.width(11.dp))
                                    Column(Modifier.weight(1f)){
                                        Text(entry.fullName,fontWeight=FontWeight.SemiBold,color=SoftLoveDarkText,maxLines=1,overflow=TextOverflow.Ellipsis)
                                        Text("@"+entry.username,color=SoftLoveSecondaryText,style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                                        if(entry.privateProfile)Text("Private account",style=MaterialTheme.typography.labelSmall,color=SoftLoveSecondaryText)
                                    }
                                    ProfileFollowButton(viewModel,me.userId,entry,compact=true)
                                }
                            }
                        }
                        else->{
                                if(tab==DiscoveryTab.TOPICS){
                                    if(topics.isEmpty())item(span={GridItemSpan(2)}){EmptyStateCard(title="No matching topics",subtitle="Try another hashtag.",actionLabel="Retry",onAction=refresh)}
                                    items(topics,key={it.tag},span={GridItemSpan(2)}){tag->
                                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(AppAppearance.surfaceFor(Color.White)).clickable{
                                            query=tag.tag;topic=tag.tag;tabName=DiscoveryTab.EXPLORE.name
                                        }.padding(14.dp),verticalAlignment=Alignment.CenterVertically){
                                            Text(tag.tag,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f),color=SoftLoveDarkText)
                                            Text("${tag.count} posts",style=MaterialTheme.typography.bodySmall,color=SoftLoveSecondaryText)
                                        }
                                    }
                                }else{
                                    if(query.isBlank()&&topics.isNotEmpty())item(span={GridItemSpan(2)}){
                                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                            topics.take(8).forEach{tag->SuggestionChip(onClick={query=tag.tag;topic=tag.tag},label={Text(tag.tag)})}
                                        }
                                    }
                                    if(ranked.isEmpty())item(span={GridItemSpan(2)}){EmptyStateCard(
                                        title="No matching public media",
                                        subtitle="Try another search or check back later.",
                                        actionLabel="Retry",onAction=refresh)}
                                    items(ranked,key={it.id}){post->DiscoveryTile(post){onOpenPost(post.id)}}
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun DiscoveryTile(post:Post,onOpen:()->Unit){
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppAppearance.surfaceFor(Color.White))){
        ProfileMediaTile(post,onOpen=onOpen)
        Column(Modifier.fillMaxWidth().clickable(onClick=onOpen).padding(horizontal=9.dp,vertical=7.dp)){
            Text("@"+post.authorUsername,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis,color=SoftLoveDarkText,style=MaterialTheme.typography.labelMedium)
            if(post.caption.isNotBlank())Text(post.caption,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall,color=SoftLoveSecondaryText)
        }
    }
}

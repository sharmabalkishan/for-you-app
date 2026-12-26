package com.example.ui.screens.stories

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.StoryStickerPolicy
import com.example.data.model.*
import com.example.data.repository.StoryV2Repository
import com.example.ui.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import org.json.JSONArray
import org.json.JSONObject

internal fun encodeStorySticker(s:StoryInteractiveSticker):String=JSONObject().put("kind",s.kind).put("prompt",s.prompt)
    .put("options",JSONArray(s.options)).put("correctIndex",s.correctIndex).put("url",s.url).put("endsAtMillis",s.endsAtMillis).toString()
internal fun decodeStorySticker(raw:String):StoryInteractiveSticker?=try {
    val j=JSONObject(raw);val o=j.getJSONArray("options")
    StoryInteractiveSticker(j.getString("kind"),j.getString("prompt"),List(o.length()){o.getString(it)},j.getInt("correctIndex"),j.getString("url"),j.getLong("endsAtMillis"))
        .takeIf{StoryStickerPolicy.valid(it)}
}catch(_:Exception){null}

private fun stickerLabel(kind:String):String=when(kind){
    "poll"->"Poll";"quiz"->"Quiz";"question"->"Questions";"slider"->"Emoji slider";"countdown"->"Countdown";"link"->"Link";else->"Sticker"
}

@Composable
internal fun StoryStickerCard(sticker:StoryInteractiveSticker,clock:Long,modifier:Modifier=Modifier,onClick:()->Unit) {
    val text=when(sticker.kind){
        "poll","quiz"->sticker.options.joinToString("  ·  ")
        "question"->"Send an answer privately"
        "slider"->"♡  ━━━━━━  ♥"
        "countdown"->StoryStickerPolicy.countdown(sticker.endsAtMillis,if(clock>0L)clock else System.currentTimeMillis())
        "link"->"Open link"
        else->"Open"
    }
    Surface(modifier.widthIn(max=300.dp).fillMaxWidth(.88f).clickable(onClick=onClick),
        color=Color(0xFFFFF5F8),contentColor=Color(0xFF362431),shape=RoundedCornerShape(16.dp),shadowElevation=4.dp){
        Column(Modifier.padding(horizontal=14.dp,vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(3.dp)){
            Text(stickerLabel(sticker.kind),style=MaterialTheme.typography.labelSmall,color=Color(0xFF9C4B67),fontWeight=FontWeight.Bold)
            Text(sticker.prompt,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(text,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun ConfigureStorySticker(kind:String,initial:StoryInteractiveSticker?,onDismiss:()->Unit,onSave:(StoryInteractiveSticker)->Unit){
    var prompt by remember(kind,initial){mutableStateOf(initial?.prompt?:"")}
    val hasOptions=kind in setOf("poll","quiz")
    val options=remember(kind,initial){(initial?.options?.takeIf{it.isNotEmpty()}?:if(kind=="poll")listOf("Yes","No")else listOf("","")).toMutableStateList()}
    var correct by remember(kind,initial){mutableIntStateOf(initial?.correctIndex?.coerceAtLeast(0)?:0)}
    var url by remember(kind,initial){mutableStateOf(initial?.url?:"")}
    var hours by remember(kind,initial){mutableStateOf(if(initial!=null&&kind=="countdown")((initial.endsAtMillis-System.currentTimeMillis())/3600000L).coerceIn(1,168).toString() else "24")}
    fun value():StoryInteractiveSticker{
        val end=if(kind=="countdown")System.currentTimeMillis()+(hours.toLongOrNull()?:0L).coerceIn(0,168)*3600000L else 0L
        return StoryInteractiveSticker(kind,prompt.trim(),if(hasOptions)options.map{it.trim()}else emptyList(),if(kind=="quiz")correct else -1,if(kind=="link")url.trim()else "",end)
    }
    val valid=StoryStickerPolicy.valid(value(),System.currentTimeMillis())&&(kind!="countdown"||(hours.toIntOrNull()?:0) in 1..168)
    AlertDialog(onDismissRequest=onDismiss,title={Text(stickerLabel(kind))},text={
        Column(Modifier.heightIn(max=410.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){
            OutlinedTextField(prompt,{prompt=it.take(100)},label={Text(if(kind=="link")"Link label" else "Prompt / title")},modifier=Modifier.fillMaxWidth(),maxLines=2)
            if(hasOptions){
                if(kind=="quiz")Text("Select the correct answer.",style=MaterialTheme.typography.bodySmall)
                options.forEachIndexed{index,option->
                    Row(verticalAlignment=Alignment.CenterVertically){
                        if(kind=="quiz")RadioButton(selected=correct==index,onClick={correct=index})
                        OutlinedTextField(option,{options[index]=it.take(45)},label={Text("Option "+(index+1))},modifier=Modifier.weight(1f),singleLine=true)
                    }
                }
                Row{TextButton(onClick={options.add("")},enabled=options.size<4){Text("Add option")};TextButton(onClick={options.removeAt(options.lastIndex);correct=correct.coerceAtMost(options.lastIndex)},enabled=options.size>2){Text("Remove last")}}
            }
            if(kind=="question")Text("Only you will see written responses.")
            if(kind=="slider")Text("Viewers can move the heart slider from 0 to 100.")
            if(kind=="countdown")OutlinedTextField(hours,{hours=it.filter(Char::isDigit).take(3)},label={Text("Hours from now (1–168)")},singleLine=true,modifier=Modifier.fillMaxWidth())
            if(kind=="link")OutlinedTextField(url,{url=it.take(250)},label={Text("https:// link")},modifier=Modifier.fillMaxWidth(),singleLine=true)
            Text("One interactive sticker per story. Decorative stickers can still be added.",style=MaterialTheme.typography.labelSmall)
        }
    },confirmButton={TextButton(onClick={onSave(value())},enabled=valid){Text("Add sticker")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StoryStickerInteractionSheet(story:StoryV2,me:UserProfile,vm:MainViewModel,repo:StoryV2Repository,onDismiss:()->Unit){
    val sticker=story.interactiveSticker?:return
    if(!StoryStickerPolicy.valid(sticker))return
    val context=LocalContext.current;val scope=rememberCoroutineScope()
    val own=story.authorId==me.userId
    val responseKind=sticker.kind in StoryStickerPolicy.responseKinds
    val stats=story.stickerStats?:StoryStickerStats()
    var response by remember(story.id){mutableStateOf<StoryStickerResponse?>(null)}
    var responses by remember(story.id){mutableStateOf(emptyList<StoryStickerResponse>())}
    var loaded by remember(story.id){mutableStateOf(!responseKind)}
    var failed by remember(story.id){mutableStateOf(false)}
    var retry by remember(story.id){mutableIntStateOf(0)}
    var busy by remember(story.id){mutableStateOf(false)}
    var sent by remember(story.id){mutableStateOf(false)}
    var notice by remember(story.id){mutableStateOf("")}
    var answer by remember(story.id){mutableStateOf("")}
    var slider by remember(story.id){mutableFloatStateOf(50f)}
    var confirmLink by remember(story.id){mutableStateOf(false)}
    var clock by remember{mutableLongStateOf(System.currentTimeMillis())}
    val directory by vm.directoryState.collectAsStateWithLifecycle()
    LaunchedEffect(sticker.kind){if(sticker.kind=="countdown")while(true){kotlinx.coroutines.delay(1000);clock=System.currentTimeMillis()}}
    LaunchedEffect(story.id,own,retry,responseKind){
        if(responseKind){
            loaded=false;failed=false
            try{if(own)repo.observeStickerResponses(story.id).collect{responses=it;loaded=true}
                else repo.observeStickerResponse(story.id,me.userId).collect{response=it;loaded=true}}
            catch(e:CancellationException){throw e}catch(_:Exception){failed=true}
        }
    }
    fun submit(option:Int=-1,text:String="",score:Int=0){
        if(own||busy||!loaded||failed||sent||response!=null||!story.isActive())return
        busy=true;notice=""
        scope.launch{try{repo.submitStickerResponse(story,me,option,text,score);sent=true;notice="Response submitted"}
            catch(e:CancellationException){throw e}catch(_:Exception){notice="Could not submit response. Try again."}finally{busy=false}}
    }
    ModalBottomSheet(onDismissRequest={if(!busy)onDismiss()}){
        Column(Modifier.fillMaxWidth().padding(16.dp).imePadding().padding(bottom=12.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
            Text(stickerLabel(sticker.kind),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.primary)
            Text(sticker.prompt,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
            when{
                sticker.kind=="link"->{
                    val safe=StoryStickerPolicy.safeHttps(sticker.url)
                    Text(safe?.let{Uri.parse(it).host}?:"Invalid link")
                    Button(onClick={confirmLink=true},enabled=safe!=null,modifier=Modifier.fillMaxWidth()){Text("Open website")}
                }
                sticker.kind=="countdown"->Text(StoryStickerPolicy.countdown(sticker.endsAtMillis,clock),style=MaterialTheme.typography.headlineMedium)
                failed->{Text("Responses could not load.");TextButton(onClick={retry++}){Text("Retry")}}
                !loaded->CircularProgressIndicator(Modifier.size(28.dp))
                else->{
                    val answered=own||response!=null||sent
                    if(sticker.kind in setOf("poll","quiz")){
                        sticker.options.forEachIndexed{index,option->
                            val chosen=response?.optionIndex==index
                            if(answered){
                                val percentage=StoryStickerPolicy.percentage(stats,index)
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                    Text(option+(if(chosen)" ✓" else "")+(if(sticker.kind=="quiz"&&index==sticker.correctIndex)" · Correct" else ""),Modifier.weight(1f))
                                    Text("$percentage%")
                                }
                                LinearProgressIndicator(progress={percentage/100f},modifier=Modifier.fillMaxWidth())
                            }else OutlinedButton(onClick={submit(option=index)},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(option)}
                        }
                    }
                    if(sticker.kind=="question"){
                        if(!answered){Text("Your answer is visible only to the story author.");OutlinedTextField(answer,{answer=it.take(250)},modifier=Modifier.fillMaxWidth(),label={Text("Your answer")},maxLines=3)
                            Button(onClick={submit(text=answer)},enabled=!busy&&answer.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text("Send answer")}}
                        else if(!own)Text(response?.text?:"Answer sent privately.")
                    }
                    if(sticker.kind=="slider"){
                        if(answered)Text(if(stats.total>0)"Average: "+(stats.sliderSum/stats.total).coerceIn(0,100)+"%" else "No responses yet")
                        else{Text("❤️ "+slider.toInt()+"%");Slider(slider,{slider=it},valueRange=0f..100f,enabled=!busy);Button(onClick={submit(score=slider.toInt())},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("Send rating")}}
                    }
                    if(own){
                        Text("${stats.total} responses",fontWeight=FontWeight.SemiBold)
                        if(responses.isEmpty())Text("No responses yet.")
                        else LazyColumn(Modifier.heightIn(max=230.dp)){
                            items(responses,key={it.id}){entry->
                                val name=directory.firstOrNull{it.userId==entry.viewerId}?.fullName?.ifBlank{"For You user"}?:"For You user"
                                Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                                    Text(name,Modifier.weight(1f),fontWeight=FontWeight.Medium)
                                    Text(when(entry.kind){"poll","quiz"->sticker.options.getOrNull(entry.optionIndex).orEmpty();"question"->entry.text;"slider"->"${entry.sliderValue}%";else->""},Modifier.weight(1f))
                                }
                            }
                        }
                    }
                    if(!own&&answered&&sticker.kind!="question")Text("Your response has been recorded.",style=MaterialTheme.typography.bodySmall)
                }
            }
            if(notice.isNotBlank())Text(notice,color=MaterialTheme.colorScheme.primary)
        }
    }
    if(confirmLink)AlertDialog(onDismissRequest={confirmLink=false},title={Text("Open external website?")},text={Text(sticker.url)},confirmButton={TextButton(onClick={
        confirmLink=false;val safe=StoryStickerPolicy.safeHttps(sticker.url)
        if(safe!=null)try{context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(safe)))}catch(_:Exception){notice="No browser available"}
    }){Text("Open")}},dismissButton={TextButton(onClick={confirmLink=false}){Text("Cancel")}})
}

package com.example.ui

import android.util.Log
import com.example.core.*
import com.example.data.model.StoryV2
import com.example.data.model.UserProfile
import com.example.data.repository.ChatRepository
import com.example.data.repository.StoryV2Repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** One immutable payload and message ID per recipient until the user explicitly starts a new delivery. */
class StoryDeliveryController(
    private val uid:String,
    private val chat:ChatRepository,
    private val stories:StoryV2Repository,
    private val scope:CoroutineScope
) {
    private val _jobs=MutableStateFlow<Map<StoryDeliveryKey,StoryDelivery>>(emptyMap())
    val jobs=_jobs.asStateFlow()
    private fun put(job:StoryDelivery){_jobs.value=_jobs.value+(job.key to job)}
    fun dismiss(key:StoryDeliveryKey){
        if(_jobs.value[key]?.phase!=StoryDeliveryPhase.RUNNING)_jobs.value=_jobs.value-key
    }
    fun start(story:StoryV2,me:UserProfile,kind:StoryDeliveryKind,note:String,recipients:Set<String>,friends:Set<String>):Boolean {
        val key=StoryDeliveryKey(story.id,kind)
        if(me.userId!=uid||!story.isActive()||_jobs.value.containsKey(key)||uid in recipients)return false
        val allowed=when(kind){
            StoryDeliveryKind.REPLY->story.authorId!=uid&&story.allowReplies&&recipients==setOf(story.authorId)
            StoryDeliveryKind.REACTION->story.authorId!=uid&&recipients==(if(story.allowReplies)setOf(story.authorId)else emptySet())
            StoryDeliveryKind.SHARE->story.allowShare
        }
        if(!allowed)return false
        val job=try{StoryDeliveryPolicy.newDelivery(story.id,kind,note,recipients){ "story_"+UUID.randomUUID().toString() }}
            catch(_:IllegalArgumentException){return false}
        put(job);run(story,me,job,friends);return true
    }
    fun retry(story:StoryV2,me:UserProfile,kind:StoryDeliveryKind,friends:Set<String>){
        if(me.userId!=uid)return
        val key=StoryDeliveryKey(story.id,kind)
        val job=_jobs.value[key]?.let{StoryDeliveryPolicy.retry(it)}?:return
        put(job);run(story,me,job,friends)
    }
    private fun run(story:StoryV2,me:UserProfile,initial:StoryDelivery,friends:Set<String>){
        scope.launch{
            var job=initial
            try{
                if(job.key.kind==StoryDeliveryKind.REACTION&&!job.reactionSaved){
                    val saved=withTimeoutOrNull(StoryDeliveryPolicy.SEND_TIMEOUT_MS){stories.react(story,me,job.note);true}==true
                    if(!saved){put(StoryDeliveryPolicy.finish(job));return@launch}
                    job=job.copy(reactionSaved=true);put(job)
                }
                for(target in StoryDeliveryPolicy.pending(job)){
                    val sent=withTimeoutOrNull(StoryDeliveryPolicy.SEND_TIMEOUT_MS){
                        chat.sendStory(target.uid,story,job.note,job.key.kind!=StoryDeliveryKind.SHARE,target.uid in friends,
                            clientMessageId=target.messageId,notificationScope=scope)
                    }?.isSuccess==true
                    if(sent){job=StoryDeliveryPolicy.confirm(job,target.uid);put(job)}
                }
                put(StoryDeliveryPolicy.finish(job))
                // The distinct share marker is best-effort, never part of DM acknowledgement.
                if(job.key.kind==StoryDeliveryKind.SHARE&&job.confirmed.isNotEmpty()){
                    try{withTimeoutOrNull(6_000L){stories.recordShare(story,uid)}}
                    catch(e:CancellationException){throw e}catch(e:Exception){Log.w("StoryDelivery","Share metric not confirmed",e)}
                }
            }catch(e:CancellationException){throw e}catch(e:Exception){
                Log.w("StoryDelivery","Delivery not confirmed",e)
                put(StoryDeliveryPolicy.finish(job))
            }
        }
    }
}

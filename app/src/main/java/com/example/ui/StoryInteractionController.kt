package com.example.ui

import android.util.Log
import com.example.core.*
import com.example.data.model.StoryV2
import com.example.data.model.UserProfile
import com.example.data.repository.StoryV2Repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Account-scoped interaction state; leaving the viewer does not cancel an in-flight write. */
@OptIn(ExperimentalCoroutinesApi::class)
class StoryInteractionController(
    private val uid:String,
    private val repo:StoryV2Repository,
    private val scope:CoroutineScope,
    private val notice:(String)->Unit
) {
    private data class Entry(val generation:MutableStateFlow<Long>,val read:StateFlow<StoryHeartRead>)
    private val entries=mutableMapOf<String,Entry>()
    private val _actions=MutableStateFlow<Map<String,StoryHeartAction>>(emptyMap())
    val actions=_actions.asStateFlow()
    private val viewing=mutableSetOf<String>()

    private fun set(id:String,value:StoryHeartAction?){
        _actions.value=if(value==null)_actions.value-id else _actions.value+(id to value)
    }
    private fun entry(id:String):Entry=entries.getOrPut(id){
        val generation=MutableStateFlow(0L)
        val read=generation.flatMapLatest{g->
            repo.observeLiked(id,uid).map{StoryHeartRead(it,g)}.onStart{emit(StoryHeartRead(null,g))}
        }.onEach{r->
            val action=_actions.value[id]
            if(action?.phase==StoryHeartPhase.RETRY&&StoryInteractionPolicy.confirmed(r,action.generation,null))set(id,null)
        }.stateIn(scope,SharingStarted.WhileSubscribed(5_000L,replayExpirationMillis=0L),StoryHeartRead(null,0L))
        Entry(generation,read)
    }
    fun read(id:String):StateFlow<StoryHeartRead> = entry(id).read

    // A retry only attaches a new server-confirmed read. Never replay an ambiguous write.
    fun retry(id:String) {
        if(!PostLinks.validId(id)||StoryInteractionPolicy.busy(_actions.value[id]))return
        val e=entry(id)
        val g=e.generation.value+1
        set(id,StoryHeartAction(null,g,StoryHeartPhase.REFRESHING))
        e.generation.value=g
        scope.launch{
            val result=withTimeoutOrNull(StoryInteractionPolicy.READ_TIMEOUT_MS){
                e.read.filter{StoryInteractionPolicy.confirmed(it,g,null)}.first()
            }
            if(result==null){
                set(id,StoryHeartAction(null,g,StoryHeartPhase.RETRY))
                notice("Could not sync story like. Retry when connected.")
            }else set(id,null)
        }
    }

    fun toggle(story:StoryV2,me:UserProfile):Boolean? {
        val id=story.id
        if(me.userId!=uid||story.authorId==uid||!story.isActive()||!PostLinks.validId(id))return null
        val current=_actions.value[id]
        if(current!=null){
            if(current.phase==StoryHeartPhase.RETRY)retry(id)
            return null
        }
        val e=entry(id)
        val g=e.generation.value
        val desired=StoryInteractionPolicy.desired(e.read.value,g,current)
        if(desired==null){retry(id);return null}
        set(id,StoryHeartAction(desired,g,StoryHeartPhase.WRITING))
        scope.launch{
            val saved=try{
                withTimeoutOrNull(StoryInteractionPolicy.WRITE_TIMEOUT_MS){repo.setLiked(story,me,desired);true}==true
            }catch(e:CancellationException){throw e}catch(e:Exception){
                Log.w("StoryInteractions","Could not confirm heart write",e);false
            }
            if(saved){
                set(id,StoryHeartAction(desired,g,StoryHeartPhase.CONFIRMING))
                val confirmed=withTimeoutOrNull(StoryInteractionPolicy.READ_TIMEOUT_MS){
                    e.read.filter{StoryInteractionPolicy.confirmed(it,g,desired)}.first()
                }
                if(confirmed!=null){set(id,null);return@launch}
            }
            // Do not unlock using an earlier snapshot after an unconfirmed outcome.
            set(id,StoryHeartAction(null,e.generation.value+1,StoryHeartPhase.RETRY))
            notice("Story like not confirmed. Retry to sync.")
        }
        return desired
    }

    fun markViewed(story:StoryV2,me:UserProfile){
        val id=story.id
        if(me.userId!=uid||story.authorId==uid||!story.isActive()||!PostLinks.validId(id)||
            id in repo.recordedSeenIds.value||!viewing.add(id))return
        scope.launch{
            try{
                withTimeoutOrNull(StoryInteractionPolicy.WRITE_TIMEOUT_MS){repo.recordView(story,me)}
            }catch(e:CancellationException){throw e}catch(e:Exception){
                Log.w("StoryInteractions","View not confirmed; next open can retry",e)
            }finally{viewing.remove(id)}
        }
    }
}

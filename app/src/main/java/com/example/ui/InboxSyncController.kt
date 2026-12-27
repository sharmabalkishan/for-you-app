package com.example.ui

import android.util.Log
import com.example.core.PostLinks
import com.example.data.model.*
import com.example.data.repository.ChatRepository
import com.example.data.repository.InboxRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One account-scoped chat/prefs listener pair serves the inbox and the home badge. */
@OptIn(ExperimentalCoroutinesApi::class)
class InboxSyncController(
    private val uid:String,private val chatRepo:ChatRepository,private val repo:InboxRepository,
    private val scope:CoroutineScope,private val notice:(String)->Unit,private val onRefresh:()->Unit
){
    private val generation=MutableStateFlow(0)
    val refreshGeneration=generation.asStateFlow()
    private val _refreshing=MutableStateFlow(false)
    val refreshing=_refreshing.asStateFlow()
    private val issue=MutableStateFlow<String?>(null)
    private val pending=MutableStateFlow<Map<String,InboxPreferenceAction>>(emptyMap())
    val pendingState=pending.asStateFlow()

    private fun <T> reads(source:()->Flow<InboxSourceSnapshot<T>>):StateFlow<InboxSourceRead<T>> =
        generation.flatMapLatest{g->
            source().map{InboxSourceEvent(g,it)}.onStart{emit(InboxSourceEvent<T>(g))}
                .catch{e->if(e is CancellationException)throw e;Log.w("InboxSync","Listener failed",e);emit(InboxSourceEvent<T>(g,failed=true))}
        }.scan(InboxSourceRead<T>()){read,event->read.reduce(event)}
            .stateIn(scope,SharingStarted.WhileSubscribed(5_000L),InboxSourceRead<T>())

    private val chatRead=reads{chatRepo.observeInboxChats(uid)}
    private val prefRead=reads{repo.observeInboxPreferences(uid)}
    val view=combine(chatRead,prefRead,pending,generation,issue){chats,prefs,actions,g,error->
        InboxSyncPolicy.view(chats,prefs,actions,g,error)
    }.stateIn(scope,SharingStarted.WhileSubscribed(5_000L),InboxViewState())

    // Existing chat/call/share consumers keep their compatible cached chat stream.
    val chats=chatRead.map{it.latest.orEmpty()}.distinctUntilChanged()
        .stateIn(scope,SharingStarted.WhileSubscribed(5_000L),emptyList())
    val preferences=view.map{it.preferences.orEmpty()}.distinctUntilChanged()
        .stateIn(scope,SharingStarted.WhileSubscribed(5_000L),emptyMap())
    val errors=view.map{it.issue}.distinctUntilChanged().stateIn(scope,SharingStarted.WhileSubscribed(5_000L),null)
    private fun fresh():Boolean{
        val g=generation.value
        return chatRead.value.fresh&&prefRead.value.fresh&&chatRead.value.generation==g&&prefRead.value.generation==g
    }

    fun change(chatId:String,next:InboxPreference,fields:Map<String,Any>,onFailure:(()->Unit)?=null){
        if(chatId in pending.value)return
        if(!fresh()||!PostLinks.validId(chatId)){notice("Sync inbox before changing settings.");return}
        val chat=chatRead.value.verified?.firstOrNull{it.id==chatId}
        if(chat==null||InboxPolicy.other(chat,uid)==null||
            ("declinedRequest" in fields&&!InboxPolicy.incoming(chat,uid))||
            fields.isEmpty()||!fields.keys.all{it in InboxSyncPolicy.preferenceFields})return
        val base=prefRead.value.verified?.get(chatId)?:InboxPreference(id=chatId)
        val action=InboxPreferenceAction(next.copy(id=chatId),fields.keys.toSet(),base.hiddenAt,generation.value)
        pending.value=pending.value+(chatId to action)
        scope.launch{
            val written=try{withTimeoutOrNull(InboxSyncPolicy.WRITE_TIMEOUT_MS){repo.preference(uid,chatId,fields);true}==true}
                catch(e:CancellationException){throw e}catch(e:Exception){Log.w("InboxSync","Preference write failed",e);false}
            val confirmed=if(written)withTimeoutOrNull(InboxSyncPolicy.READ_TIMEOUT_MS){
                prefRead.filter{r->r.fresh&&r.generation==generation.value&&r.generation>=action.generation&&
                    action.acknowledged(r.verified?.get(chatId)?:InboxPreference(id=chatId))}.first()
            }else null
            if(confirmed==null){
                // No blind replay. A new generation must reconcile an uncertain outcome.
                issue.value="Inbox change not confirmed. Retry."
                generation.value+=1
            }
            pending.value=pending.value-chatId
            if(confirmed==null){notice("Inbox change not confirmed. Sync before retrying.");onFailure?.invoke()}
        }
    }

    fun clearManualUnread(chatId:String){
        val pref=view.value.preferences?.get(chatId)?:return
        if(pref.markedUnread&&fresh())change(chatId,pref.copy(markedUnread=false),mapOf("markedUnread" to false))
    }

    fun refresh(){
        if(_refreshing.value)return
        _refreshing.value=true;issue.value=null;generation.value+=1
        scope.launch{
            try{
                val first=withTimeoutOrNull(InboxSyncPolicy.READ_TIMEOUT_MS){view.filter{it.fresh&&fresh()}.first()}
                if(first==null){
                    // Explicit server reads are a bounded fallback only when reattaching
                    // the live listeners did not confirm both sources.
                    val fetched=withTimeoutOrNull(5_000L){try{
                        chatRepo.refreshInbox(uid);repo.refresh(uid);true
                    }catch(e:CancellationException){throw e}catch(e:Exception){Log.w("InboxSync","Server refresh failed",e);false}}==true
                    if(fetched){generation.value+=1;withTimeoutOrNull(4_000L){view.filter{it.fresh&&fresh()}.first()}}
                }
                if(!fresh()){issue.value="Could not refresh inbox. Check connection.";notice(issue.value.orEmpty())}
            }finally{_refreshing.value=false;onRefresh()}
        }
    }
}

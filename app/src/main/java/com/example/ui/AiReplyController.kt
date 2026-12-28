package com.example.ui

import android.content.Context
import com.example.core.MessageAlert
import com.example.data.model.AiMessage
import com.example.data.repository.AiCompanionRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AiReplyState(val streaming:Boolean=false,val partial:String="",val error:String?=null)

/** Account-scoped send lives beyond the AI screen, not beyond Android process death. */
class AiReplyController(private val uid:String,private val repo:AiCompanionRepository,
    private val scope:CoroutineScope,private val context:Context){
    private val _states=MutableStateFlow<Map<String,AiReplyState>>(emptyMap())
    val states=_states.asStateFlow()
    private fun set(bot:String,state:AiReplyState){_states.value=_states.value+(bot to state)}
    fun send(bot:String,name:String,history:List<AiMessage>,text:String):Boolean{
        if(bot !in setOf("sanvi","jordan")||text.isBlank()||
            FirebaseAuth.getInstance().currentUser?.uid!=uid||_states.value[bot]?.streaming==true)return false
        set(bot,AiReplyState(streaming=true))
        scope.launch{
            try{
                val result=repo.sendMessageAndStreamReply(uid,bot,name,history.toList(),text,
                    onPartialReply={partial->if(FirebaseAuth.getInstance().currentUser?.uid==uid)set(bot,AiReplyState(true,partial))},
                    onReplySaved={id,body->MessageAlert.ai(context,uid,bot,id,body)})
                set(bot,AiReplyState(error=result.exceptionOrNull()?.localizedMessage))
            }catch(e:CancellationException){set(bot,AiReplyState());throw e}
            catch(_:Exception){set(bot,AiReplyState(error="AI reply unavailable. Please try again."))}
        }
        return true
    }
}

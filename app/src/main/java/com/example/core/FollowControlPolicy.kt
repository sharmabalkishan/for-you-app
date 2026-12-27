package com.example.core

/** One account-scoped action per target; only a server-confirmed relationship can initiate a write. */
data class FollowRead(val relationship:String?,val generation:Int)
enum class FollowPhase { WRITING, CONFIRMING, REFRESHING, RETRY }
data class FollowAction(val expected:String?,val phase:FollowPhase,val generation:Int)
data class FollowControl(val label:String,val enabled:Boolean,val retry:Boolean=false,val emphasized:Boolean=false)

object FollowControlPolicy {
    const val READ_TIMEOUT_MS=6_000L
    const val WRITE_TIMEOUT_MS=20_000L
    fun known(value:String?)=value=="none"||value=="following"||value=="requested"
    fun next(value:String?,privateHint:Boolean):String?=when(value){
        "following","requested"->"none"
        "none"->if(privateHint)"requested" else "following"
        else->null
    }
    private fun label(value:String?)=when(value){
        "following"->"Following"
        "requested"->"Requested"
        else->"Follow"
    }
    fun control(read:FollowRead,action:FollowAction?,timedOut:Boolean):FollowControl{
        if(action!=null)return when(action.phase){
            FollowPhase.WRITING,FollowPhase.CONFIRMING->FollowControl(label(action.expected),false,emphasized=action.expected=="none")
            FollowPhase.REFRESHING->FollowControl("Syncing…",false)
            FollowPhase.RETRY->FollowControl("Retry",true,retry=true)
        }
        return when{
            known(read.relationship)->FollowControl(label(read.relationship),true,emphasized=read.relationship=="none")
            timedOut||read.relationship=="unavailable"->FollowControl("Retry",true,retry=true)
            else->FollowControl("Connecting…",false)
        }
    }
    fun acknowledged(read:FollowRead,action:FollowAction):Boolean =
        read.generation>=action.generation&&known(read.relationship)&&
            (action.expected==null||read.relationship==action.expected)
    fun canAutoReconcile(read:FollowRead,action:FollowAction):Boolean =
        action.phase==FollowPhase.RETRY&&acknowledged(read,action)
}

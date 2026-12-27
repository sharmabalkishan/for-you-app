package com.example.core

enum class StoryDeliveryKind { REPLY, REACTION, SHARE }
enum class StoryDeliveryPhase { RUNNING, RETRY, COMPLETE }
data class StoryDeliveryKey(val storyId:String,val kind:StoryDeliveryKind)
data class StoryDeliveryTarget(val uid:String,val messageId:String)
data class StoryDelivery(
    val key:StoryDeliveryKey,
    val note:String,
    val targets:List<StoryDeliveryTarget>,
    val confirmed:Set<String> = emptySet(),
    val reactionSaved:Boolean = false,
    val phase:StoryDeliveryPhase = StoryDeliveryPhase.RUNNING
)

object StoryDeliveryPolicy {
    const val MAX_RECIPIENTS=20
    const val MAX_NOTE=2000
    const val SEND_TIMEOUT_MS=20_000L
    val emojis=setOf("❤️","🔥","😍","😂","👏","😮","😢")
    fun newDelivery(storyId:String,kind:StoryDeliveryKind,note:String,recipients:Set<String>,newId:()->String):StoryDelivery {
        require(PostLinks.validId(storyId)&&recipients.all{PostLinks.validId(it)}&&recipients.size<=MAX_RECIPIENTS)
        val clean=note.trim().take(MAX_NOTE)
        require(when(kind){
            StoryDeliveryKind.REPLY->recipients.size==1&&clean.isNotBlank()
            StoryDeliveryKind.REACTION->recipients.size<=1&&clean in emojis
            StoryDeliveryKind.SHARE->recipients.isNotEmpty()
        })
        val targets=recipients.sorted().map{StoryDeliveryTarget(it,newId())}
        require(targets.all{PostLinks.validId(it.messageId)}&&targets.map{it.messageId}.distinct().size==targets.size)
        return StoryDelivery(StoryDeliveryKey(storyId,kind),clean,targets)
    }
    fun pending(job:StoryDelivery):List<StoryDeliveryTarget> = job.targets.filter{it.uid !in job.confirmed}
    fun confirm(job:StoryDelivery,uid:String):StoryDelivery =
        if(job.targets.any{it.uid==uid})job.copy(confirmed=job.confirmed+uid)else job
    fun finish(job:StoryDelivery):StoryDelivery =
        job.copy(phase=if(pending(job).isEmpty()&&(job.key.kind!=StoryDeliveryKind.REACTION||job.reactionSaved))StoryDeliveryPhase.COMPLETE else StoryDeliveryPhase.RETRY)
    fun retry(job:StoryDelivery):StoryDelivery? = if(job.phase==StoryDeliveryPhase.RETRY)job.copy(phase=StoryDeliveryPhase.RUNNING)else null
}

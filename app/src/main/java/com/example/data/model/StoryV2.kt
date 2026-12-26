package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class StoryV2(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorAvatar: String = "",
    val mediaType: String = "image",
    val fitMode: String = "contain",
    val width: Int = 720,
    val height: Int = 1280,
    val durationSec: Int = 5,
    val audience: String = "followers",
    val state: String = "draft",
    val allowShare: Boolean = true,
    val allowReplies: Boolean = true,
    val allowReshare: Boolean = false,
    val mentionedUserIds: List<String> = emptyList(),
    val repostStoryId: String = "",
    val viewCount: Long = 0,
    val shareCount: Long = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
    val interactiveSticker: StoryInteractiveSticker? = null,
    val stickerStats: StoryStickerStats? = null
) {
    fun isActive(now: Long = System.currentTimeMillis()): Boolean =
        state == "active" && (expiresAt?.toDate()?.time ?: 0L) > now
}

@Keep
@IgnoreExtraProperties
data class StoryV2View(
    @DocumentId val id: String = "",
    val viewerId: String = "",
    val viewerName: String = "",
    val viewerAvatar: String = "",
    @ServerTimestamp val viewedAt: Timestamp? = null,
    val reaction: String = "",
    val liked: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class StoryV2Comment(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StoryShare(
    val storyId: String = "",
    val storyAuthorId: String = "",
    val storyAuthorName: String = "",
    val storyExpiresAt: Timestamp? = null,
    val audience: String = ""
)

object StorySpec {
    const val WIDTH = 720
    const val HEIGHT = 1280
    const val PHOTO_SECONDS = 5
    const val MAX_VIDEO_SECONDS = 15
    const val MAX_VIDEO_BYTES = 15L * 1024 * 1024
    const val MAX_PHOTO_BYTES = 2L * 1024 * 1024
    const val TOP_SAFE = 0.14f
    const val BOTTOM_SAFE = 0.18f
    const val SIDE_SAFE = 0.055f
    const val TTL_MILLIS = 86_400_000L
    fun clampOverlay(x: Float, y: Float): Pair<Float, Float> =
        x.coerceIn(SIDE_SAFE, 1f - SIDE_SAFE) to y.coerceIn(TOP_SAFE, 1f - BOTTOM_SAFE)
}

@Keep
@IgnoreExtraProperties
data class StoryHighlight(
    @DocumentId val id:String="",
    val authorId:String="",
    val authorName:String="",
    val mediaType:String="image",
    val audience:String="followers",
    val state:String="draft",
    @ServerTimestamp val createdAt:Timestamp?=null,
    val album:String=""
)

@Keep
@IgnoreExtraProperties
data class StoryInteractiveSticker(
    val kind:String="",
    val prompt:String="",
    val options:List<String> = emptyList(),
    val correctIndex:Int=-1,
    val url:String="",
    val endsAtMillis:Long=0L
) {
    fun toFields():Map<String,Any> = mapOf("kind" to kind,"prompt" to prompt,"options" to options,
        "correctIndex" to correctIndex,"url" to url,"endsAtMillis" to endsAtMillis)
}

@Keep
@IgnoreExtraProperties
data class StoryStickerStats(
    val total:Long=0L,val option0:Long=0L,val option1:Long=0L,val option2:Long=0L,val option3:Long=0L,val sliderSum:Long=0L
) {
    fun option(index:Int):Long = listOf(option0,option1,option2,option3).getOrElse(index){0L}
    fun toFields():Map<String,Long> = mapOf("total" to total,"option0" to option0,"option1" to option1,"option2" to option2,"option3" to option3,"sliderSum" to sliderSum)
}

@Keep
@IgnoreExtraProperties
data class StoryStickerResponse(
    @DocumentId val id:String="",
    val viewerId:String="",
    val kind:String="",
    val optionIndex:Int=-1,
    val text:String="",
    val sliderValue:Int=0,
    @ServerTimestamp val createdAt:Timestamp?=null
)

@Keep
@IgnoreExtraProperties
data class StoryArchiveEntry(
    @DocumentId val id:String="",
    val authorId:String="",
    val authorName:String="",
    val mediaType:String="image",
    val audience:String="followers",
    val state:String="draft",
    val originalCreatedAt:Timestamp?=null,
    val expiresAt:Timestamp?=null,
    @ServerTimestamp val createdAt:Timestamp?=null
) {
    fun available(now:Long=System.currentTimeMillis()) =
        state=="active" && (expiresAt?.toDate()?.time?:0)>now
}

package com.example.data.model

import androidx.annotation.DrawableRes
import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.R
import com.example.ui.theme.ChatBlueBg
import com.example.ui.theme.ChatBlueBubble
import com.example.ui.theme.ChatClassicBg
import com.example.ui.theme.ChatClassicBubble
import com.example.ui.theme.ChatDarkBg
import com.example.ui.theme.ChatDarkBubble
import com.example.ui.theme.ChatDarkIncoming
import com.example.ui.theme.ChatPurpleBg
import com.example.ui.theme.ChatPurpleBubble
import com.example.ui.theme.SoftLoveBackground
import com.example.ui.theme.SoftLoveCard
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveLightPink
import com.example.ui.theme.SoftLovePrimaryPink
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val username: String = "",
    val email: String = "",
    val gender: String = "Boy",
    val friendCode: String = "",
    val photoUrl: String = "",
    val bio: String = "",
    val links: List<String> = emptyList(),
    val banners: List<String> = emptyList(),
    val category: String = "",
    val whatsappPhone: String = "",
    val maritalStatus: String = "Single",
    val location: String = "",
    val dateOfBirth: String = "",
    val privateProfile: Boolean = false,
    val voiceOpenEnabled: Boolean = true,
    val voicePostTapEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val showOnline: Boolean = true,
    val showLastSeen: Boolean = true,
    val showReadReceipts: Boolean = true,
    val voiceScheduleEnabled: Boolean = true,
    val voiceMuted: Boolean = false,
    val fcmToken: String = "",
    val aiInitialized: Boolean = false,
    val profileCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val newPostActivityEnabled: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class DirectoryEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val fullNameLower: String = "",
    val friendCode: String = "",
    val photoUrl: String = "",
    val bio: String = "",
    val links: List<String> = emptyList(),
    val banners: List<String> = emptyList(),
    val category: String = "",
    val gender: String = "Boy",
    val maritalStatus: String = "Single",
    val location: String = "",
    val online: Boolean = true,
    val privateProfile: Boolean = false,
    val postsCount: Long = 0L,
    val friendsCount: Long = 0L,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val fromName: String = "",
    val fromUsername: String = "",
    val fromPhotoUrl: String = "",
    val toName: String = "",
    val toUsername: String = "",
    val toPhotoUrl: String = "",
    val status: String = "pending",
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Friendship(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Post(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorPhotoUrl: String = "",
    val caption: String = "",
    val mediaUrls: List<String> = emptyList(),
    val mediaType: String = "text",
    val mediaKinds: List<String> = emptyList(), // ordered kinds for managed carousels only
    val location: String = "",
    val audience: String = "friends",
    val postType: String = "post",
    val category: String = "",
    val botPost: Boolean = false,
    val botId: String = "",
    val dailyKey: String = "",
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val shareCount: Long = 0L,
    val viewCount: Long = 0L,
    val thumbnailUrl: String = "",
    val taggedUserIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val repostCount: Long = 0L,
    val audioTitle: String = "",
    val audioArtist: String = ""
)

@Keep
@IgnoreExtraProperties
data class PostComment(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorPhotoUrl: String = "",
    val text: String = "",
    val botComment: Boolean = false,
    val botId: String = "",
    val parentCommentId: String = "",
    val likesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GreetingHistoryEntry(
    @DocumentId val id: String = "",
    val slotKey: String = "",
    val slotType: String = "morning",
    val dateKey: String = "",
    val phrase: String = "",
    @ServerTimestamp val playedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Story(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val authorPhotoUrl: String = "",
    val mediaUrl: String = "",
    val caption: String = "",
    val audience: String = "friends",
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientId: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actorPhotoUrl: String = "",
    val type: String = "like",
    val message: String = "",
    val targetId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val eventId: String = ""
)

@Keep
@IgnoreExtraProperties
data class AiMessage(
    @DocumentId val id: String = "",
    val role: String = "user",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val participantUids: List<String> = emptyList(),
    val lastMessage: String = "",
    val lastSenderId: String = "",
    val theme: String = "Soft Love",
    val status: String = "active",
    val requestedBy: String = "",
    val unreadBy: List<String> = emptyList(),
    val unreadCounts: Map<String, Long> = emptyMap(),
    val mutedBy: List<String> = emptyList(),
    val readAt: Map<String, Timestamp> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val lastMessageType: String = "",
    val lastMessageTypeAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharedPost(
    val postId: String = "",
    val authorId: String = "",
    val authorHandle: String = "",
    val authorAvatarUrl: String = "",
    val thumbnailUrl: String = "",
    val captionPreview: String = "",
    val mediaType: String = "image"
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val receiverId: String = "",
    val participantUids: List<String> = emptyList(),
    val type: String = "text",
    val text: String = "",
    val mediaUrl: String = "",
    val clientMessageId: String = "",
    val mediaSizeBytes: Long = 0L,
    val durationSeconds: Long = 0L,
    val lat: Double? = null,
    val lng: Double? = null,
    val locationLabel: String = "",
    val gameType: String = "",
    val gameSessionId: String = "",
    val gameStatus: String = "",
    val deliveredBy: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    val replyToMessageId: String = "",
    val replyToText: String = "",
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val reactions: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    val sharedPost: SharedPost? = null,
    val storyShare: StoryShare? = null
)

@Keep
@IgnoreExtraProperties
data class UserPresence(
    @DocumentId val id: String = "",
    val userId: String = "",
    val online: Boolean = false,
    val showOnline: Boolean = true,
    val showLastSeen: Boolean = true,
    val typingInChatId: String = "",
    val typingUntilMillis: Long = 0L,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class LocalDeliveryState {
    PENDING,
    SENT,
    DELIVERED,
    READ,
    FAILED
}

data class PendingChatMessage(
    val clientMessageId: String,
    val chatId: String,
    val senderId: String,
    val receiverId: String,
    val type: String,
    val text: String,
    val mediaUrl: String = "",
    val failed: Boolean = false,
    val errorMessage: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val uploadProgress: Float = 0f
)

@Keep
@IgnoreExtraProperties
data class GameSession(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val gameType: String = "tic_tac_toe",
    val playerUids: List<String> = emptyList(),
    val playerNames: Map<String, String> = emptyMap(),
    val status: String = "invited",
    val currentTurnUid: String = "",
    val winnerUid: String = "",
    val drawGame: Boolean = false,
    val boardState: String = "",
    val scores: Map<String, Long> = emptyMap(),
    val round: Long = 1L,
    val movesCount: Long = 0L,
    val lastDice: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val blockedUid: String = "",
    val blockedName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FavoriteMeme(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val title: String = "",
    val category: String = "Desi",
    val mediaUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class AiCompanion(
    val id: String,
    val name: String,
    val handle: String,
    val gender: String,
    val bio: String,
    val tagline: String,
    @DrawableRes val avatarRes: Int
)

object AiCompanions {
    val SANVI = AiCompanion(
        id = "sanvi",
        name = "Sanvi",
        handle = "@sanvi.ai",
        gender = "Girl",
        bio = "Sweet, caring, funny & supportive AI dost — hamesha Roman Hinglish mein baat karti hai!",
        tagline = "Online • AI Dost (Roman Hinglish)",
        avatarRes = R.drawable.img_avatar_sanvi
    )

    val JORDAN = AiCompanion(
        id = "jordan",
        name = "Jordan",
        handle = "@jordan.ai",
        gender = "Boy",
        bio = "Funny, confident, caring & supportive AI dost — full vibe aur masti Roman Hinglish mein!",
        tagline = "Online • AI Dost (Roman Hinglish)",
        avatarRes = R.drawable.img_avatar_jordan
    )

    val ALL = listOf(SANVI, JORDAN)
    fun byId(id: String): AiCompanion = if (id == "jordan") JORDAN else SANVI
}

enum class ChatThemeOption(
    val label: String,
    val bgColor: Color,
    val outgoingColor: Color,
    val incomingColor: Color,
    val outgoingTextColor: Color,
    val incomingTextColor: Color
) {
    SOFT_LOVE("Soft Love", Color(0xFFFFF1F5), Color(0xFFDA789A), Color(0xFFFFE2EB), Color.White, Color(0xFF633B4B)),
    PINK("Pink", SoftLoveLightPink, SoftLovePrimaryPink, Color.White, Color.White, SoftLoveDarkText),
    PURPLE("Purple", ChatPurpleBg, ChatPurpleBubble, Color.White, Color.White, SoftLoveDarkText),
    BLUE("Blue", ChatBlueBg, ChatBlueBubble, Color.White, Color.White, SoftLoveDarkText),
    DARK("Dark", ChatDarkBg, ChatDarkBubble, ChatDarkIncoming, Color.White, Color(0xFFF6E7EE)),
    CLASSIC("Classic", ChatClassicBg, ChatClassicBubble, Color.White, Color.White, Color(0xFF222222)),
    ROSE_GOLD("Rose Gold", Color(0xFFFFF0EA), Color(0xFFC77C78), Color(0xFFFFDDD5), Color.White, Color(0xFF704743)),
    LAVENDER_DREAM("Lavender Dream", Color(0xFFF3EEFF), Color(0xFF9B83D6), Color(0xFFE7DEFF), Color.White, Color(0xFF4F426F)),
    PEACH_BLOSSOM("Peach Blossom", Color(0xFFFFF2E8), Color(0xFFE69A78), Color(0xFFFFE2CE), Color.White, Color(0xFF754D3D)),
    SAGE_GARDEN("Sage Garden", Color(0xFFEEF5ED), Color(0xFF789C83), Color(0xFFDDEBDD), Color.White, Color(0xFF3F5D48)),
    MIDNIGHT_LOVE("Midnight Love", Color(0xFF211D35), Color(0xFF8B73C7), Color(0xFF39304F), Color.White, Color(0xFFF2ECFF)),
    CHERRY_BLOSSOM("Cherry Blossom", Color(0xFFFFF3F7), Color(0xFFD66D91), Color(0xFFFFE0EA), Color.White, Color(0xFF6E4051)),
    OCEAN_KISS("Ocean Kiss", Color(0xFFEDF7FA), Color(0xFF5C9FB1), Color(0xFFD9EEF3), Color.White, Color(0xFF315966)),
    BUTTER_CREAM("Butter Cream", Color(0xFFFFF8E8), Color(0xFFD6AA54), Color(0xFFFFEFC7), Color.White, Color(0xFF69552F)),
    MOCHA_HEART("Mocha Heart", Color(0xFFF6EEE9), Color(0xFF9C7461), Color(0xFFE8D8CD), Color.White, Color(0xFF5B4034)),
    COTTON_CANDY("Cotton Candy", Color(0xFFF4F0FF), Color(0xFF9D8FE0), Color(0xFFE7E2FF), Color.White, Color(0xFF4D4677)),
    AURORA("Aurora", Color(0xFFEAF7F4), Color(0xFF5C9E91), Color(0xFFD5EEE8), Color.White, Color(0xFF315B53));

    companion object {
        fun fromLabel(label: String): ChatThemeOption =
            entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: SOFT_LOVE
    }
}

val MemeCategories = listOf(
    "Trending",
    "Bollywood",
    "Desi",
    "Gujarati",
    "Hindi",
    "Cricket",
    "Reactions",
    "Relatable",
    "Festival",
    "Viral"
)

val ShayariCategories = listOf(
    "Love",
    "Romantic",
    "Sad",
    "Dosti",
    "Heartbreak",
    "Life",
    "Motivational",
    "Attitude",
    "Friendship",
    "Good Morning",
    "Good Night"
)

fun pairDocId(a: String, b: String): String =
    if (a < b) "${a}_${b}" else "${b}_${a}"

fun generateFriendCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return "FY-" + (1..6).map { chars.random() }.joinToString("")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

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
    @ServerTimestamp val updatedAt: Timestamp? = null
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
    val location: String = "",
    val audience: String = "friends",
    val postType: String = "post",
    val category: String = "",
    val botPost: Boolean = false,
    val botId: String = "",
    val dailyKey: String = "",
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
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
    @ServerTimestamp val createdAt: Timestamp? = null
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
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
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
    @ServerTimestamp val createdAt: Timestamp? = null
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
    SOFT_LOVE("Soft Love", SoftLoveBackground, SoftLoveDeepPink, SoftLoveCard, Color.White, SoftLoveDarkText),
    PINK("Pink", SoftLoveLightPink, SoftLovePrimaryPink, Color.White, Color.White, SoftLoveDarkText),
    PURPLE("Purple", ChatPurpleBg, ChatPurpleBubble, Color.White, Color.White, SoftLoveDarkText),
    BLUE("Blue", ChatBlueBg, ChatBlueBubble, Color.White, Color.White, SoftLoveDarkText),
    DARK("Dark", ChatDarkBg, ChatDarkBubble, ChatDarkIncoming, Color.White, Color(0xFFF6E7EE)),
    CLASSIC("Classic", ChatClassicBg, ChatClassicBubble, Color.White, Color.White, Color(0xFF222222));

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

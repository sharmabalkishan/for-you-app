package com.example.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Handles incoming Firebase Cloud Messaging (FCM) notifications for chat messages and social updates.
 * Note: Triggering cross-device pushes requires a trusted server-side sender (e.g., Cloud Functions for Firebase)
 * using the Firebase Admin SDK — never embed Admin credentials in this Android client.
 */
class ForYouMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token refreshed")
        val ctx = applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            persistTokenToUser(ctx, token)
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        ensureChannels(this)
        val data = remoteMessage.data
        if (data.isEmpty() && remoteMessage.notification == null) return

        val title = remoteMessage.notification?.title ?: data["title"] ?: "For You"
        val body = remoteMessage.notification?.body ?: data["body"] ?: "New message"
        if (data["type"] == "incoming_audio_call") {
            showIncomingCallNotification(
                callId = data["callId"].orEmpty(),
                chatId = data["chatId"].orEmpty(),
                callerUid = data["callerId"].orEmpty(),
                title = title,
                body = body
            )
            return
        }

        val uid = Firebase.auth.currentUser?.uid ?: return
        if (data["type"] != "chat_message") return
        if (!data["recipientId"].isNullOrBlank() && data["recipientId"] != uid) return
        if (!getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("enabled_$uid", true)) return
        if (!androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) return
        val chatId = data["chatId"].orEmpty()
        val otherUid = data["senderId"].orEmpty()
        val messageId = data["messageId"].orEmpty()
        if (!chatId.matches(Regex("[A-Za-z0-9_-]{1,260}")) || !PostLinks.validId(otherUid) ||
            !PostLinks.validId(messageId) || otherUid == uid) return
        showChatMessageNotification(chatId, otherUid, messageId, title, body, uid)
    }

    private fun showChatMessageNotification(
        chatId: String,
        otherUid: String,
        messageId: String,
        title: String,
        body: String,
        recipientId: String
    ) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (chatId.isNotBlank()) putExtra(EXTRA_OPEN_CHAT_ID, chatId)
            if (otherUid.isNotBlank()) putExtra(EXTRA_OPEN_OTHER_UID, otherUid)
            putExtra(EXTRA_NOTIFICATION_RECIPIENT, recipientId)
        }
        val notifId = ("msg_${recipientId}_${chatId}_$messageId").hashCode()
        val pi = PendingIntent.getActivity(
            this,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(pi)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notifId, notification)
    }

    private fun showIncomingCallNotification(
        callId: String,
        chatId: String,
        callerUid: String,
        title: String,
        body: String
    ) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (chatId.isNotBlank()) putExtra(EXTRA_OPEN_CHAT_ID, chatId)
            if (callerUid.isNotBlank()) putExtra(EXTRA_OPEN_OTHER_UID, callerUid)
        }
        val notifId = ("call_$callId").hashCode()
        val contentPi = PendingIntent.getActivity(
            this, notifId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val answerIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_CHAT_ID, chatId)
            putExtra(EXTRA_OPEN_OTHER_UID, callerUid)
            putExtra(EXTRA_ACCEPT_CALL_ID, callId)
        }
        val answerPi = PendingIntent.getActivity(
            this, notifId + 1, answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val rejectIntent = Intent(this, IncomingCallActionReceiver::class.java).apply {
            action = IncomingCallActionReceiver.ACTION_REJECT
            putExtra(EXTRA_CALL_ID, callId)
        }
        val rejectPi = PendingIntent.getBroadcast(
            this, notifId + 2, rejectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setContentIntent(contentPi)
            .setFullScreenIntent(contentPi, true)
            .addAction(R.drawable.ic_launcher_foreground, "Accept", answerPi)
            .addAction(R.drawable.ic_launcher_foreground, "Reject", rejectPi)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notifId, notification)
    }

    companion object {
        private const val TAG = "ForYouFCM"
        const val CHANNEL_MESSAGES = "foryou_messages_v2"
        const val CHANNEL_CALLS = "foryou_calls_v1"
        const val EXTRA_OPEN_CHAT_ID = "open_chat_id"
        const val EXTRA_OPEN_OTHER_UID = "open_other_uid"
        const val EXTRA_ACCEPT_CALL_ID = "accept_call_id"
        const val EXTRA_CALL_ID = "call_id"
        const val EXTRA_NOTIFICATION_RECIPIENT = "notification_recipient"
        private const val PREFS = "chat_notification_preferences"
        fun cacheChatPreference(context: Context, uid: String, enabled: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("enabled_$uid", enabled).apply()
        }

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val msgChannel = NotificationChannel(
                    CHANNEL_MESSAGES,
                    "Chat Messages",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts for new messages from friends"
                    setSound(
                        android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    enableVibration(true)
                }
                nm.createNotificationChannel(msgChannel)

                val callChannel = NotificationChannel(
                    CHANNEL_CALLS,
                    "Incoming Voice Calls",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts for incoming voice calls"
                    setSound(
                        android.provider.Settings.System.DEFAULT_RINGTONE_URI,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    enableVibration(true)
                }
                nm.createNotificationChannel(callChannel)
            }
        }

        suspend fun syncFcmToken(context: Context) {
            try {
                val token = FirebaseMessaging.getInstance().token.await()
                persistTokenToUser(context, token)
            } catch (e: Exception) {
                Log.d(TAG, "FCM token sync deferred: ${e.message}")
            }
        }

        private suspend fun persistTokenToUser(context: Context, token: String) {
            val uid = Firebase.auth.currentUser?.uid ?: return
            if (token.isBlank()) return
            try {
                val dbId = context.getString(R.string.firestore_database_id)
                val db = if (dbId.isBlank() || dbId == "(default)") FirebaseFirestore.getInstance() else FirebaseFirestore.getInstance(dbId)
                db.collection("users").document(uid)
                    .update(
                        mapOf(
                            "fcmToken" to token,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            } catch (e: Exception) {
                Log.d(TAG, "Unable to persist FCM token yet: ${e.message}")
            }
        }
    }
}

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
import androidx.core.app.Person
import com.example.data.repository.getAppFirestore
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.Source
import java.util.concurrent.TimeUnit
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Handles incoming Firebase Cloud Messaging (FCM) notifications for chat messages and social updates.
 * Note: Triggering cross-device pushes requires a trusted server-side sender (e.g., Cloud Functions for Firebase)
 * using the Firebase Admin SDK — never embed Admin credentials in this Android client.
 */
class ForYouMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "FCM token refreshed")
        val uid = Firebase.auth.currentUser?.uid ?: return
        ChatPushWork.enqueueToken(applicationContext, uid, force = true, tokenChanged = true)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        ensureChannels(this)
        val data = remoteMessage.data
        if (data.isEmpty() && remoteMessage.notification == null) return

        val uid = Firebase.auth.currentUser?.uid ?: return
        val title = data["title"] ?: remoteMessage.notification?.title.orEmpty()
        val body = data["body"] ?: remoteMessage.notification?.body.orEmpty()
        when(data["type"]) {
            "incoming_audio_call" -> {
                val call=data["callId"].orEmpty()
                val chat=data["chatId"].orEmpty()
                val caller=data["callerId"].orEmpty()
                if(!IncomingCallAlertPolicy.validRecipient(uid,caller,chat,call,data["recipientId"])||!MessageAlert.canNotify(this))return
                if(remoteMessage.sentTime>0L&&!IncomingCallAlertPolicy.fresh(remoteMessage.sentTime,System.currentTimeMillis()))return
                // Reject delayed or cancelled calls before waking a locked device.
                val created=confirmedIncomingCall(uid,caller,chat,call)?:return
                showIncomingCallNotification(call,chat,caller,uid,IncomingCallAlertPolicy.callerName(data["callerName"],title,body),created)
            }
            "chat_message" -> {
                val chat=data["chatId"].orEmpty();val sender=data["senderId"].orEmpty();val message=data["messageId"].orEmpty()
                if(!ChatPushPolicy.acceptsRecipient(uid,sender,chat,data["recipientId"],message)||!MessageAlert.canNotify(this))return
                val senderName=if(title.isBlank()||title.equals("For You",true))resolveSenderName(uid,sender) else title
                val preview=if(body.isBlank()||body.equals("New message",true))resolveMessageBody(uid,chat,sender,message) else body
                MessageAlert.chat(this,uid,chat,sender,message,senderName,preview)
            }
            "ai_message" -> {
                if(data["recipientId"]!=uid)return
                MessageAlert.ai(this,uid,data["botId"].orEmpty(),data["messageId"].orEmpty(),body)
            }
        }
    }

    private fun resolveSenderName(uid:String,sender:String):String = try{
        configureAppCheck(applicationContext)
        val doc=Tasks.await(getAppFirestore(applicationContext).collection("directory").document(sender).get(Source.SERVER),2,TimeUnit.SECONDS)
        if(Firebase.auth.currentUser?.uid!=uid||!doc.exists())"For You contact"
        else doc.getString("fullName").orEmpty().ifBlank{doc.getString("username").orEmpty()}.ifBlank{"For You contact"}
    }catch(_:Exception){"For You contact"}

    private fun resolveMessageBody(uid:String,chat:String,sender:String,message:String):String=try{
        configureAppCheck(applicationContext)
        val doc=Tasks.await(getAppFirestore(applicationContext).collection("chats").document(chat).collection("messages").document(message).get(Source.SERVER),2,TimeUnit.SECONDS)
        if(!doc.exists()||Firebase.auth.currentUser?.uid!=uid||doc.getString("senderId")!=sender||doc.getString("receiverId")!=uid)"New message"
        else doc.getString("text").orEmpty().trim().ifBlank{
            when(doc.getString("type")){
                "photo"->"Sent a photo";"video"->"Sent a video";"voice"->"Sent a voice message";"gif"->"Sent a GIF"
                "shared_post"->"Shared a post";"story_share"->"Shared a story";"story_reply"->"Replied to your story";else->"New message"
            }
        }
    }catch(_:Exception){"New message"}

    private fun confirmedIncomingCall(uid:String,caller:String,chat:String,call:String):Long?=try{
        configureAppCheck(applicationContext)
        val doc=Tasks.await(getAppFirestore(applicationContext).collection("calls").document(call).get(Source.SERVER),3,TimeUnit.SECONDS)
        val created=doc.getTimestamp("createdAt")?.toDate()?.time?:0L
        val participants=(doc.get("participantUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
        if(doc.exists()&&!doc.metadata.isFromCache&&!doc.metadata.hasPendingWrites()&&Firebase.auth.currentUser?.uid==uid&&
            IncomingCallAlertPolicy.matchesSession(uid,caller,chat,doc.getString("receiverId").orEmpty(),doc.getString("callerId").orEmpty(),
                doc.getString("chatId").orEmpty(),participants,doc.getString("callType").orEmpty(),doc.getString("status").orEmpty(),created,System.currentTimeMillis()))created
        else null
    }catch(_:Exception){null}

    private fun showIncomingCallNotification(callId:String,chatId:String,callerUid:String,uid:String,name:String,created:Long){
        if(Firebase.auth.currentUser?.uid!=uid)return
        val notifId=("call_$callId").hashCode()
        fun alertIntent(answer:Boolean)=Intent(this,IncomingCallActivity::class.java).apply{
            flags=Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            data=android.net.Uri.parse("foryou-call://incoming/$callId/"+if(answer)"answer" else "show")
            putExtra(EXTRA_CALL_ID,callId);putExtra(EXTRA_OPEN_CHAT_ID,chatId);putExtra(EXTRA_OPEN_OTHER_UID,callerUid)
            putExtra(EXTRA_NOTIFICATION_RECIPIENT,uid);putExtra(EXTRA_CALLER_NAME,name);putExtra(EXTRA_CALL_CREATED,created)
            putExtra(EXTRA_CALL_AUTO_ACCEPT,answer)
        }
        val contentPi=PendingIntent.getActivity(this,notifId,alertIntent(false),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val answerPi=PendingIntent.getActivity(this,notifId+1,alertIntent(true),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val rejectIntent=Intent(this,IncomingCallActionReceiver::class.java).apply{
            action=IncomingCallActionReceiver.ACTION_REJECT
            data=android.net.Uri.parse("foryou-call://incoming/$callId/reject")
            putExtra(EXTRA_CALL_ID,callId);putExtra(EXTRA_NOTIFICATION_RECIPIENT,uid)
        }
        val rejectPi=PendingIntent.getBroadcast(this,notifId+2,rejectIntent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val nm=getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val person=Person.Builder().setName(name).setImportant(true).build()
        val builder=NotificationCompat.Builder(this,CHANNEL_CALLS)
            .setSmallIcon(R.drawable.ic_launcher_foreground).setContentTitle(name).setContentText("Incoming voice call")
            .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(person,rejectPi,answerPi))
            .setOngoing(true).setOnlyAlertOnce(true).setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(contentPi)
            .setTimeoutAfter(IncomingCallAlertPolicy.ALERT_TIMEOUT_MS)
        if(canShowFullScreen(this))builder.setFullScreenIntent(contentPi,true)
        try{if(MessageAlert.canNotify(this))nm.notify(notifId,builder.build())}catch(_:SecurityException){Log.w(TAG,"Call alert permission unavailable")}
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
        const val EXTRA_OPEN_AI_BOT = "open_ai_bot"
        const val EXTRA_CALLER_NAME = "caller_name"
        const val EXTRA_CALL_CREATED = "call_created"
        const val EXTRA_CALL_AUTO_ACCEPT = "call_auto_accept"
        fun canShowFullScreen(context:Context):Boolean = Build.VERSION.SDK_INT<34 ||
            (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent()
        private const val PREFS = "chat_notification_preferences"
        fun isMessageChannelEnabled(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < 26) return true
            ensureChannels(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            return manager.getNotificationChannel(CHANNEL_MESSAGES)?.importance != NotificationManager.IMPORTANCE_NONE
        }

        fun clearOtherChatNotifications(context:Context,uid:String?) = MessageAlert.clearOtherAccounts(context,uid)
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
            Firebase.auth.currentUser?.uid?.let { ChatPushWork.enqueueToken(context, it) }
        }
    }
}

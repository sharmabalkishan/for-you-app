package com.example.core

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.example.data.model.AiCompanions

/** Actual saved message/FCM delivery only; shared account-scoped receipts prevent double alerts. */
object MessageAlert {
    private val lock=Any()
    fun canNotify(context:Context):Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT<33||ContextCompat.checkSelfPermission(context,android.Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)

    fun ai(context:Context,uid:String,botId:String,messageId:String,text:String){
        if(botId !in setOf("sanvi","jordan")||!PostLinks.validId(messageId)||text.isBlank())return
        post(context,uid,"ai_$botId",messageId,AiCompanions.byId(botId).name,text,
            Intent(context,MainActivity::class.java).putExtra(ForYouMessagingService.EXTRA_OPEN_AI_BOT,botId))
    }

    fun chat(context:Context,uid:String,chatId:String,sender:String,messageId:String,name:String,text:String){
        post(context,uid,chatId,messageId,name,text,Intent(context,MainActivity::class.java)
            .putExtra(ForYouMessagingService.EXTRA_OPEN_CHAT_ID,chatId)
            .putExtra(ForYouMessagingService.EXTRA_OPEN_OTHER_UID,sender))
    }

    private fun post(context:Context,uid:String,conversation:String,messageId:String,rawName:String,rawText:String,intent:Intent){
        if(!PostLinks.validId(uid))return
        ForYouMessagingService.ensureChannels(context)
        val name=rawName.trim().take(100).ifBlank{"For You contact"}
        val body=rawText.trim().take(1000).ifBlank{"New message"}
        val key=ChatPushPolicy.key(uid,conversation,messageId)
        val notifId=key.hashCode()
        intent.flags=Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        intent.putExtra(ForYouMessagingService.EXTRA_NOTIFICATION_RECIPIENT,uid)
        // A unique data URI distinguishes open actions even if integer hashes ever collide.
        intent.data=android.net.Uri.parse("foryou-notification://message/$key")
        val pi=PendingIntent.getActivity(context,notifId,intent,PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val publicVersion=NotificationCompat.Builder(context,ForYouMessagingService.CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_launcher_foreground).setContentTitle("For You").setContentText("New message").build()
        val notification=NotificationCompat.Builder(context,ForYouMessagingService.CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(name).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true).setOnlyAlertOnce(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion).setContentIntent(pi).build()
        synchronized(lock){
            if(Firebase.auth.currentUser?.uid!=uid||!canNotify(context)||
                !context.getSharedPreferences("chat_notification_preferences",Context.MODE_PRIVATE).getBoolean("enabled_$uid",true)||
                !ForYouMessagingService.isMessageChannelEnabled(context))return
            val receipts=context.getSharedPreferences("chat_push_receipts",Context.MODE_PRIVATE)
            val recent=receipts.getString("recent","").orEmpty().split('\n').filter{it.isNotBlank()}.takeLast(512)
            if(key in recent)return
            try{
                val manager=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.notify("chat:$uid",notifId,notification)
                receipts.edit().putString("recent",(recent+key).takeLast(512).joinToString("\n")).apply()
            }catch(_:SecurityException){ android.util.Log.w("ForYouAlerts","Notification permission unavailable") }
        }
    }

    fun clearOtherAccounts(context:Context,uid:String?){
        synchronized(lock){
            val manager=context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.activeNotifications.filter{it.tag?.startsWith("chat:")==true&&it.tag!="chat:$uid"}
                .forEach{manager.cancel(it.tag,it.id)}
        }
    }
}

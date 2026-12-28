package com.example.core

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.example.MainActivity
import com.example.data.repository.getAppFirestore
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Only the incoming alert is displayed over a locked screen. Private app content stays behind Keyguard. */
class IncomingCallActivity:ComponentActivity(){
    private var registration:ListenerRegistration?=null
    private var timeout:Job?=null
    private var callId=""
    private var chatId=""
    private var callerUid=""
    private var recipient=""
    private var callerName by mutableStateOf("For You contact")
    private var ready by mutableStateOf(false)
    private var opening by mutableStateOf(false)
    private var autoAnswer=false
    private var created=0L

    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        if(Build.VERSION.SDK_INT>=27){setShowWhenLocked(true);setTurnScreenOn(true)}
        else{
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_SECURE)
        configureAppCheck(this)
        bind(intent)
        setContent{
            com.example.ui.theme.ForYouTheme{
                BackHandler{finish()}
                Column(Modifier.fillMaxSize().background(Color(0xFF201A29)).windowInsetsPadding(WindowInsets.safeDrawing).padding(32.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    Text("For You",style=MaterialTheme.typography.titleMedium,color=Color(0xFFE7C8DC))
                    Spacer(Modifier.height(28.dp))
                    Text(if(ready)callerName else "Incoming call",style=MaterialTheme.typography.headlineMedium,color=Color.White,fontWeight=FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    Text(if(ready)"Incoming voice call" else "Checking incoming call…",color=Color(0xFFE2D5E4))
                    Spacer(Modifier.height(56.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(18.dp)){
                        Button(onClick={reject()},enabled=ready&&!opening,colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFB3261E),contentColor=Color.White)){Text("Reject")}
                        Button(onClick={accept()},enabled=ready&&!opening,colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF147D53),contentColor=Color.White)){Text("Accept")}
                    }
                }
            }
        }
    }
    override fun onNewIntent(intent:Intent){
        super.onNewIntent(intent);setIntent(intent);bind(intent)
    }
    private fun bind(intent:Intent){
        registration?.remove();timeout?.cancel()
        ready=false;opening=false
        callId=intent.getStringExtra(ForYouMessagingService.EXTRA_CALL_ID).orEmpty()
        chatId=intent.getStringExtra(ForYouMessagingService.EXTRA_OPEN_CHAT_ID).orEmpty()
        callerUid=intent.getStringExtra(ForYouMessagingService.EXTRA_OPEN_OTHER_UID).orEmpty()
        recipient=intent.getStringExtra(ForYouMessagingService.EXTRA_NOTIFICATION_RECIPIENT).orEmpty()
        callerName=intent.getStringExtra(ForYouMessagingService.EXTRA_CALLER_NAME).orEmpty().take(100).ifBlank{"For You contact"}
        created=intent.getLongExtra(ForYouMessagingService.EXTRA_CALL_CREATED,0L)
        autoAnswer=intent.getBooleanExtra(ForYouMessagingService.EXTRA_CALL_AUTO_ACCEPT,false)
        val uid=FirebaseAuth.getInstance().currentUser?.uid
        if(uid!=recipient||!IncomingCallAlertPolicy.validRecipient(recipient,callerUid,chatId,callId,recipient)||
            !IncomingCallAlertPolicy.fresh(created,System.currentTimeMillis())){finish();return}
        val observedId=callId
        timeout=lifecycleScope.launch{
            delay((IncomingCallAlertPolicy.MAX_AGE_MS-(System.currentTimeMillis()-created)).coerceIn(1L,IncomingCallAlertPolicy.ALERT_TIMEOUT_MS))
            if(callId==observedId)closeAlert()
        }
        registration=getAppFirestore(applicationContext).collection("calls").document(observedId)
            .addSnapshotListener(MetadataChanges.INCLUDE){snapshot,error->
                if(callId!=observedId||isFinishing)return@addSnapshotListener
                if(error!=null){closeAlert();return@addSnapshotListener}
                if(snapshot==null||snapshot.metadata.isFromCache||snapshot.metadata.hasPendingWrites()){ready=false;return@addSnapshotListener}
                val members=(snapshot.get("participantUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                val confirmed=FirebaseAuth.getInstance().currentUser?.uid==recipient&&snapshot.exists()&&
                    IncomingCallAlertPolicy.matchesSession(recipient,callerUid,chatId,
                        snapshot.getString("receiverId").orEmpty(),snapshot.getString("callerId").orEmpty(),
                        snapshot.getString("chatId").orEmpty(),members,snapshot.getString("callType").orEmpty(),
                        snapshot.getString("status").orEmpty(),snapshot.getTimestamp("createdAt")?.toDate()?.time?:0L,System.currentTimeMillis())
                if(!confirmed){closeAlert();return@addSnapshotListener}
                ready=true
                if(autoAnswer){autoAnswer=false;accept()}
            }
    }
    private fun closeAlert(){
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(("call_$callId").hashCode())
        finish()
    }
    private fun stillReady()=ready&&!isFinishing&&FirebaseAuth.getInstance().currentUser?.uid==recipient&&
        IncomingCallAlertPolicy.fresh(created,System.currentTimeMillis())
    private fun reject(){
        if(!stillReady())return
        sendBroadcast(Intent(this,IncomingCallActionReceiver::class.java).setAction(IncomingCallActionReceiver.ACTION_REJECT)
            .putExtra(ForYouMessagingService.EXTRA_CALL_ID,callId)
            .putExtra(ForYouMessagingService.EXTRA_NOTIFICATION_RECIPIENT,recipient))
        closeAlert()
    }
    private fun accept(){
        if(!stillReady()||opening)return
        opening=true
        val acceptingCall=callId
        val keyguard=getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if(Build.VERSION.SDK_INT>=26&&keyguard.isKeyguardLocked){
            keyguard.requestDismissKeyguard(this,object:KeyguardManager.KeyguardDismissCallback(){
                override fun onDismissSucceeded(){if(callId==acceptingCall)launchExistingCall()}
                override fun onDismissCancelled(){if(callId==acceptingCall)opening=false}
                override fun onDismissError(){if(callId==acceptingCall)opening=false}
            })
        }else launchExistingCall()
    }
    private fun launchExistingCall(){
        if(!stillReady()){closeAlert();return}
        val target=Intent(this,MainActivity::class.java).apply{
            flags=Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(ForYouMessagingService.EXTRA_OPEN_CHAT_ID,chatId)
            putExtra(ForYouMessagingService.EXTRA_OPEN_OTHER_UID,callerUid)
            putExtra(ForYouMessagingService.EXTRA_ACCEPT_CALL_ID,callId)
            putExtra(ForYouMessagingService.EXTRA_NOTIFICATION_RECIPIENT,recipient)
        }
        startActivity(target)
        closeAlert()
    }
    override fun onDestroy(){registration?.remove();timeout?.cancel();super.onDestroy()}
}

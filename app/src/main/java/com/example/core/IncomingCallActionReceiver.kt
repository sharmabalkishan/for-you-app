package com.example.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/** Handles notification-level decline without opening the chat UI. */
class IncomingCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_REJECT) return
        val callId = intent.getStringExtra(ForYouMessagingService.EXTRA_CALL_ID).orEmpty()
        if (!PostLinks.validId(callId)) return
        val recipient=intent.getStringExtra(ForYouMessagingService.EXTRA_NOTIFICATION_RECIPIENT)
        if(!recipient.isNullOrBlank()&&Firebase.auth.currentUser?.uid!=recipient)return
        val pending = goAsync()
        val appContext = context.applicationContext
        // Silence the notification immediately; do not wait for a Firestore round-trip.
        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        notificationManager.cancel(("call_$callId").hashCode())
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val uid = Firebase.auth.currentUser?.uid ?: return@launch
                val dbId = appContext.getString(R.string.firestore_database_id)
                val db = if (dbId.isBlank() || dbId == "(default)") {
                    FirebaseFirestore.getInstance()
                } else FirebaseFirestore.getInstance(dbId)
                val ref = db.collection("calls").document(callId)
                val snapshot = ref.get().await()
                if (snapshot.getString("receiverId") == uid && snapshot.getString("status") == "ringing") {
                    ref.update(
                        mapOf(
                            "status" to "rejected",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } catch (error: Exception) {
                Log.w(TAG, "Could not reject incoming call from notification", error)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_REJECT = "com.aistudio.foryou.app.ACTION_REJECT_CALL"
        private const val TAG = "IncomingCallAction"
    }
}

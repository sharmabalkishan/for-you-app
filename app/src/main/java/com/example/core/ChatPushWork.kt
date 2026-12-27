package com.example.core

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.repository.getAppFirestore
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/** Local OS queue. Only private IDs (never message content or credentials) are persisted. */
object ChatPushWork {
    private const val TAG="ForYouPushWork"
    private const val PREFS="foryou_push_registration"
    private val network=Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    fun enqueueMessage(context:Context,uid:String,chatId:String,messageId:String){
        if(!ChatPushPolicy.validJob(uid,chatId,messageId))return
        try{
            val builder=OneTimeWorkRequestBuilder<ChatPushWorker>()
                .setInputData(workDataOf("uid" to uid,"chat" to chatId,"message" to messageId,"created" to System.currentTimeMillis()))
                .setConstraints(network).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS)
            // Android 12+ supports expedited jobs without a foreground service notification.
            if(Build.VERSION.SDK_INT>=31)builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "chat_push_"+ChatPushPolicy.key(uid,chatId,messageId),ExistingWorkPolicy.KEEP,builder.build())
        }catch(_:Exception){Log.w(TAG,"Could not enqueue chat push; message remains saved")}
    }

    fun enqueueToken(context:Context,uid:String,force:Boolean=false,tokenChanged:Boolean=false){
        if(!PostLinks.validId(uid))return
        try{
            val prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
            val last=prefs.getLong("confirmed_$uid",0L)
            if(!force&&!tokenChanged&&System.currentTimeMillis()-last in 0L until 12L*60*60*1000)return
            val request=OneTimeWorkRequestBuilder<PushTokenWorker>()
                .setInputData(workDataOf("uid" to uid,"created" to System.currentTimeMillis()))
                .setConstraints(network).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build()
            if(force||tokenChanged||last==0L)status(context,uid,"Waiting for registration check")
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "push_token_"+ChatPushPolicy.key(uid),
                if(tokenChanged)ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,request)
        }catch(_:Exception){status(context,uid,"Could not schedule registration. Retry.")}
    }
    internal fun status(context:Context,uid:String,value:String,confirmed:Boolean=false){
        val edit=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().putString("status_$uid",value)
        if(confirmed)edit.putLong("confirmed_$uid",System.currentTimeMillis())
        else if(value!="Checking registration…")edit.remove("confirmed_$uid")
        edit.apply()
    }
    fun registrationStatus(context:Context,uid:String)=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
        .getString("status_$uid","Registration not checked yet")?:"Registration not checked yet"
}

class ChatPushWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result{
        val uid=inputData.getString("uid").orEmpty()
        val chat=inputData.getString("chat").orEmpty()
        val message=inputData.getString("message").orEmpty()
        val created=inputData.getLong("created",0L)
        if(!ChatPushPolicy.validJob(uid,chat,message)||System.currentTimeMillis()-created !in 0L until ChatPushPolicy.MAX_AGE_MS)return Result.failure()
        val user=Firebase.auth.currentUser?.takeIf{it.uid==uid}?:return Result.failure()
        fun retryOrStop()=if(ChatPushPolicy.canRetry(runAttemptCount,created,System.currentTimeMillis()))Result.retry() else Result.failure()
        return try{
            val code=withTimeoutOrNull(25_000L){
                var idToken=user.getIdToken(false).await().token?:error("Auth unavailable")
                if(Firebase.auth.currentUser?.uid!=uid)return@withTimeoutOrNull 403
                var result=relay(idToken,chat,message)
                if(result==401&&Firebase.auth.currentUser?.uid==uid){
                    idToken=user.getIdToken(true).await().token?:error("Auth unavailable")
                    if(Firebase.auth.currentUser?.uid!=uid)return@withTimeoutOrNull 403
                    result=relay(idToken,chat,message)
                }
                result
            }?:return retryOrStop()
            when{code in 200..299->Result.success();ChatPushPolicy.retryable(code)->retryOrStop();else->Result.failure()}
        }catch(e:CancellationException){throw e}catch(_:Exception){retryOrStop()}
    }
    private suspend fun relay(idToken:String,chat:String,message:String):Int=withContext(Dispatchers.IO){
        val conn=(URL("https://jazewxhaendzxqqnnxyb.supabase.co/functions/v1/send-chat-push").openConnection() as HttpURLConnection).apply{
            requestMethod="POST";connectTimeout=8_000;readTimeout=8_000;doOutput=true;instanceFollowRedirects=false
            setRequestProperty("Authorization","Bearer $idToken");setRequestProperty("Content-Type","application/json")
        }
        try{
            conn.outputStream.use{it.write(JSONObject().put("chatId",chat).put("messageId",message).toString().toByteArray(Charsets.UTF_8))}
            val code=conn.responseCode
            if(code in 200..299){
                // A transport success must also be an affirmative relay response.
                val body=conn.inputStream.bufferedReader().use{it.readText().take(4096)}
                if(JSONObject(body).optBoolean("ok"))code else 503
            }else{conn.errorStream?.close();code}
        }finally{conn.disconnect()}
    }
}

class PushTokenWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params){
    override suspend fun doWork():Result{
        val uid=inputData.getString("uid").orEmpty()
        val created=inputData.getLong("created",0L)
        if(!PostLinks.validId(uid)||Firebase.auth.currentUser?.uid!=uid||System.currentTimeMillis()-created !in 0L until ChatPushPolicy.MAX_AGE_MS)return Result.failure()
        fun retryOrStop():Result{
            val retry=ChatPushPolicy.canRetry(runAttemptCount,created,System.currentTimeMillis())
            ChatPushWork.status(applicationContext,uid,if(retry)"Registration not confirmed. Retrying when connected." else "Registration not confirmed. Tap Retry.")
            return if(retry)Result.retry() else Result.failure()
        }
        return try{
            ChatPushWork.status(applicationContext,uid,"Checking registration…")
            configureAppCheck(applicationContext)
            val done=withTimeoutOrNull(20_000L){
                val token=FirebaseMessaging.getInstance().token.await()
                check(token.isNotBlank()&&token.length<=4096&&Firebase.auth.currentUser?.uid==uid)
                val db=getAppFirestore(applicationContext)
                val ref=db.collection("users").document(uid)
                db.runTransaction{tx->
                    check(Firebase.auth.currentUser?.uid==uid)
                    val profile=tx.get(ref)
                    check(profile.exists()){"Profile not ready"}
                    if(profile.getString("fcmToken")!=token)tx.update(ref,mapOf("fcmToken" to token,"updatedAt" to FieldValue.serverTimestamp()))
                    Unit
                }.await()
                Firebase.auth.currentUser?.uid==uid
            }
            if(done==true){
                ChatPushWork.status(applicationContext,uid,"Last registration check: server confirmed",true)
                Result.success()
            }else retryOrStop()
        }catch(e:CancellationException){throw e}catch(_:Exception){retryOrStop()}
    }
}

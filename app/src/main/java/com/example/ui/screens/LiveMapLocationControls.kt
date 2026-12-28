package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.LiveMapPolicy
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.Date
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

private data class MapSession(val friend: String, val expires: Long, val id: String = UUID.randomUUID().toString(), val active: AtomicBoolean = AtomicBoolean(true))
private enum class MapLocationMode { OFF, OWN, FRIEND }
private fun allowedLocation(context: Context) = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
    .any { ContextCompat.checkSelfPermission(context,it) == PackageManager.PERMISSION_GRANTED }

@SuppressLint("MissingPermission")
@Composable
internal fun LiveMapLocationControls(
    ownerUid: String, db: FirebaseFirestore, friends: Map<String,String>,
    onPoint: (LiveMapPolicy.Point?) -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val manager = remember(context) { context.getSystemService(Context.LOCATION_SERVICE) as LocationManager }
    val currentOnPoint by rememberUpdatedState(onPoint)
    var selected by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf(MapLocationMode.OFF) }
    var session by remember { mutableStateOf<MapSession?>(null) }
    var fix by remember { mutableStateOf<Location?>(null) }
    var status by remember { mutableStateOf("Location sharing is off.") }
    var working by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var waitingPermission by remember { mutableStateOf<String?>(null) }
    var viewUntil by remember { mutableLongStateOf(0L) }
    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var permission by remember { mutableStateOf(allowedLocation(context)) }
    val selectedName = selected?.let { friends[it] }
    fun ref(owner:String,recipient:String) = db.collection("mapLiveShares").document(owner).collection("recipients").document(recipient)
    fun stopSharing(reason:String) {
        val previous = session
        previous?.active?.set(false)
        session = null
        working = false
        if(previous != null) {
            val document = ref(ownerUid,previous.friend)
            // Online-only transaction; do not replay a location write after returning online.
            // An in-flight update cannot survive deletion: retries check the active flag.
            db.runTransaction { tx ->
                val snapshot = tx.get(document)
                if(snapshot.getString("sessionId")==previous.id) tx.delete(document)
                null
            }
        }
        status = reason
    }
    fun stopAll(reason:String) {
        waitingPermission=null; confirm=false
        mode=MapLocationMode.OFF;fix=null;currentOnPoint(null)
        stopSharing(reason)
    }
    fun begin(target:String) {
        permission=allowedLocation(context)
        if(!permission){status="Allow location while using the app.";return}
        if(target=="own"){mode=MapLocationMode.OWN;status="Waiting for a fresh location fix.";return}
        if(target !in friends || session != null){status="Choose an accepted friend.";return}
        session=MapSession(target,System.currentTimeMillis()+LiveMapPolicy.SESSION_MS-5_000)
        status="Waiting for GPS and server confirmation…"
    }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permission=allowedLocation(context)
        val pending=waitingPermission;waitingPermission=null
        if(permission && pending!=null && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) begin(pending)
        else status="Location permission not granted. Nothing was shared."
    }
    fun request(target:String) {
        if(allowedLocation(context)) begin(target)
        else {waitingPermission=target;launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION))}
    }
    val cleanup by rememberUpdatedState<(String)->Unit>({stopAll(it)})
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver { _, event ->
            if(event==Lifecycle.Event.ON_STOP) cleanup("Location sharing stopped when the app left the foreground.")
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); cleanup("Location sharing stopped.") }
    }
    LaunchedEffect(friends, selected, session?.friend) {
        if(selected != null && selected !in friends) {selected=null;mode=MapLocationMode.OFF;currentOnPoint(null)}
        if(session?.friend?.let { it !in friends }==true) stopSharing("Friendship changed. Sharing stopped.")
    }

    val needsGps = permission && (mode==MapLocationMode.OWN || session!=null)
    DisposableEffect(needsGps,manager) {
        if(!needsGps) {fix=null;onDispose{}}
        else {
            val listener=object:LocationListener {
                override fun onLocationChanged(location:Location) {
                    if(LiveMapPolicy.Point(location.latitude,location.longitude).valid()) fix=location
                }
                override fun onProviderEnabled(provider:String) {}
                override fun onProviderDisabled(provider:String) {}
                @Deprecated("Legacy callback")
                override fun onStatusChanged(provider:String?,status:Int,extras:Bundle?) {}
            }
            var registered=false
            val precise=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
            val providers=if(precise) listOf(LocationManager.GPS_PROVIDER,LocationManager.NETWORK_PROVIDER) else listOf(LocationManager.NETWORK_PROVIDER)
            for(provider in providers) {
                try {
                    if(manager.isProviderEnabled(provider)) {
                        manager.requestLocationUpdates(provider,5_000L,0f,listener,Looper.getMainLooper())
                        registered=true
                    }
                } catch(_:Exception) {}
            }
            if(!registered) status="Turn on device location and reopen the map."
            onDispose { try {manager.removeUpdates(listener)} catch(_:Exception){};fix=null }
        }
    }
    fun freshFix(): LiveMapPolicy.Point? {
        val l=fix ?: return null
        val age=SystemClock.elapsedRealtimeNanos()-l.elapsedRealtimeNanos
        return LiveMapPolicy.Point(l.latitude,l.longitude).takeIf { it.valid() && age>=0 && age<LiveMapPolicy.FRESH_MS*1_000_000L }
    }
    LaunchedEffect(Unit) {
        while(true) {
            clock=System.currentTimeMillis()
            if(mode==MapLocationMode.FRIEND && clock>=viewUntil)currentOnPoint(null)
            permission=allowedLocation(context)
            if(!permission && (mode==MapLocationMode.OWN || session!=null)) stopAll("Location permission revoked.")
            if(session?.let { clock>=it.expires }==true) stopSharing("15-minute location share ended.")
            delay(1_000)
        }
    }
    LaunchedEffect(mode) {
        if(mode==MapLocationMode.OWN) {
            while(true) {currentOnPoint(freshFix());delay(LiveMapPolicy.POLL_MS)}
        } else if(mode==MapLocationMode.OFF) currentOnPoint(null)
    }
    LaunchedEffect(session?.id) {
        val share=session ?: return@LaunchedEffect
        while(share.active.get() && System.currentTimeMillis()<share.expires) {
            val point=freshFix()
            if(point==null) {status="Waiting for a fresh GPS fix…";delay(2_000);continue}
            working=true
            try {
                val document=ref(ownerUid,share.friend)
                withTimeout(15_000) {
                    db.runTransaction { tx ->
                        if(!share.active.get()) throw IllegalStateException("Share stopped")
                        val old=tx.get(document)
                        if(old.exists() && old.getString("sessionId")!=share.id &&
                            (old.getTimestamp("expiresAt")?.toDate()?.time ?: 0)>System.currentTimeMillis())
                            throw IllegalStateException("Another device has an active share")
                        if(!share.active.get()) throw IllegalStateException("Share stopped")
                        tx.set(document,mapOf("ownerUid" to ownerUid,"recipientUid" to share.friend,
                            "sessionId" to share.id,"latitude" to point.latitude,"longitude" to point.longitude,
                            "updatedAt" to FieldValue.serverTimestamp(),"expiresAt" to Timestamp(Date(share.expires))))
                        null
                    }.await()
                }
                if(share.active.get()) status="Live location shared with ${friends[share.friend] ?: "your friend"}."
            } catch(e:TimeoutCancellationException) {stopSharing("Server did not confirm the location. Sharing stopped.");break}
              catch(e:CancellationException) {throw e}
              catch(_:Exception) {stopSharing("Location update was not confirmed. Sharing stopped. Check connection or friendship.");break}
            finally{working=false}
            delay(LiveMapPolicy.POLL_MS)
        }
    }
    LaunchedEffect(mode,selected) {
        if(mode!=MapLocationMode.FRIEND) return@LaunchedEffect
        val sender=selected ?: return@LaunchedEffect
        while(mode==MapLocationMode.FRIEND && sender==selected) {
            // Never display Firestore's offline cache or an unconfirmed/stale share.
            try {
                val snapshot=withTimeout(10_000){ref(sender,ownerUid).get(Source.SERVER).await()}
                val latitude=snapshot.getDouble("latitude")
                val longitude=snapshot.getDouble("longitude")
                val updated=snapshot.getTimestamp("updatedAt")?.toDate()?.time ?:0L
                val expires=snapshot.getTimestamp("expiresAt")?.toDate()?.time ?:0L
                val point=if(latitude!=null&&longitude!=null)LiveMapPolicy.Point(latitude,longitude) else null
                if(!snapshot.metadata.isFromCache && snapshot.exists() && snapshot.getString("ownerUid")==sender &&
                    snapshot.getString("recipientUid")==ownerUid && point?.valid()==true &&
                    LiveMapPolicy.visible(updated,expires,System.currentTimeMillis())) {
                    viewUntil=minOf(expires,updated+LiveMapPolicy.FRESH_MS,System.currentTimeMillis()+LiveMapPolicy.POLL_MS+10_000L)
                    currentOnPoint(point)
                    if(session==null)status="Showing ${friends[sender] ?: "friend"}'s live location."
                } else {currentOnPoint(null);viewUntil=0L;if(session==null) status="No fresh location shared by this friend."}
            } catch(e:TimeoutCancellationException){currentOnPoint(null);viewUntil=0L;if(session==null)status="Location check timed out."}
              catch(e:CancellationException){throw e}
              catch(_:Exception){currentOnPoint(null);viewUntil=0L;if(session==null)status="No accessible live location. Check connection or ask your friend to share."}
            delay(LiveMapPolicy.POLL_MS)
        }
    }

    Column(Modifier.fillMaxWidth().heightIn(max=300.dp).verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick={request("own")},modifier=Modifier.weight(1f)){Text("My location")}
            OutlinedButton(onClick={mode=MapLocationMode.OFF;currentOnPoint(null)},modifier=Modifier.weight(1f)){Text("Clear map")}
        }
        Box {
            OutlinedButton(onClick={menu=true},enabled=session==null&&friends.isNotEmpty(),modifier=Modifier.fillMaxWidth()) {
                Text(selectedName ?: if(friends.isEmpty())"No accepted friends" else "Choose a friend")
            }
            DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                friends.entries.sortedBy{it.value.lowercase()}.forEach { (uid,name)->
                    DropdownMenuItem(text={Text(name)},onClick={selected=uid;menu=false;mode=MapLocationMode.OFF;currentOnPoint(null)})
                }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            if(session==null)Button(onClick={confirm=true},enabled=selectedName!=null,modifier=Modifier.weight(1f)){Text("Share live")}
            else Button(onClick={stopSharing("Sharing stopped. Unreachable copies expire within 90 seconds.")},modifier=Modifier.weight(1f)){Text("Stop sharing")}
            OutlinedButton(onClick={mode=MapLocationMode.FRIEND;currentOnPoint(null)},enabled=selectedName!=null,modifier=Modifier.weight(1f)){Text("View friend's location")}
        }
        if(working)LinearProgressIndicator(Modifier.fillMaxWidth())
        val minutes=session?.let { ((it.expires-clock).coerceAtLeast(0)+59_999)/60_000 }
        Text(status+(minutes?.let{" · ${it} min left"} ?: ""),style=MaterialTheme.typography.bodySmall)
        Text("Viewing a location sends its map position to OpenStreetMap. Sharing sends it only to your chosen friend for up to 15 min while this screen is open.",style=MaterialTheme.typography.labelSmall)
    }
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Share live location?")},
        text={Text("Share your current GPS (or approximate location) with $selectedName only. It updates while this map is open for up to 15 minutes. You can stop at any time. They may save what they see.")},
        confirmButton={TextButton(onClick={confirm=false;selected?.let{request(it)}}){Text("Start sharing")}},
        dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
}

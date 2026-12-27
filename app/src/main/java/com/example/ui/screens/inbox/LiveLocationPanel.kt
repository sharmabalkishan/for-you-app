package com.example.ui.screens.inbox

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.ChatSyncPolicy
import com.example.core.LocationSharePolicy
import com.example.core.LiveLocationPolicy
import com.example.data.repository.LiveLocationPoint
import com.example.data.repository.LiveLocationRepository
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

private class ConsentSession(val id: String = UUID.randomUUID().toString()) {
    val startedElapsed = SystemClock.elapsedRealtime()
    val allowed = AtomicBoolean(true)
}

@SuppressLint("MissingPermission")
@Composable
internal fun LiveLocationPanel(
    chatId: String, myUid: String, peerUid: String, peerName: String,
    permittedChat: Boolean, showPrompt: Boolean, dismissPrompt: () -> Unit,
    repository: LiveLocationRepository, toast: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    var session by remember(chatId, myUid) { mutableStateOf<ConsentSession?>(null) }
    var sharing by remember(chatId, myUid) { mutableStateOf(false) }
    var peerPoint by remember(chatId, peerUid) { mutableStateOf<LiveLocationPoint?>(null) }
    var ownPoint by remember(chatId, myUid) { mutableStateOf<LiveLocationPoint?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var permissionPending by remember { mutableStateOf(false) }

    fun stopLocal() { session?.allowed?.set(false); session = null; sharing = false }
    fun hasPermission() =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun startConsented() {
        if (!permittedChat || session != null || !hasPermission()) return
        if (lifecycle.currentState != Lifecycle.State.RESUMED) {
            toast("Open this chat and tap Share again to start live location.")
            return
        }
        session = ConsentSession()
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val requested = permissionPending
        permissionPending = false
        if (requested && granted) startConsented()
        else if (requested) toast("Location permission denied. Nothing was shared.")
    }

    DisposableEffect(lifecycle, chatId, myUid) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                stopLocal()
                peerPoint = null
                ownPoint = null
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); stopLocal() }
    }

    LaunchedEffect(permittedChat) { if (!permittedChat) stopLocal() }
    LaunchedEffect(Unit) { while (true) { delay(1_000L); now = System.currentTimeMillis() } }
    val state by lifecycle.currentStateFlow.collectAsState()
    LaunchedEffect(permittedChat, state, chatId, peerUid) {
        if (!permittedChat || state != Lifecycle.State.RESUMED) { peerPoint = null; return@LaunchedEffect }
        repository.observePeer(chatId, peerUid, myUid).collect { peerPoint = it }
    }
    LaunchedEffect(permittedChat, state, chatId, myUid) {
        if (!permittedChat || state != Lifecycle.State.RESUMED) { ownPoint = null; return@LaunchedEffect }
        repository.observePeer(chatId, myUid, peerUid).collect { ownPoint = it }
    }

    LaunchedEffect(session, permittedChat) {
        val consent = session ?: return@LaunchedEffect
        if (!permittedChat) return@LaunchedEffect
        val begin = consent.startedElapsed
        fun stillConsented() = consent.allowed.get() && hasPermission() &&
            SystemClock.elapsedRealtime() - begin < LiveLocationPolicy.HOUR_MS
        var writeAttempted = false
        try {
            while (isActive && consent.allowed.get() && lifecycle.currentState == Lifecycle.State.RESUMED &&
                SystemClock.elapsedRealtime() - begin < LiveLocationPolicy.HOUR_MS) {
                check(hasPermission()) { "Location permission revoked" }
                val cancel = CancellationTokenSource()
                val location = try {
                    val request = CurrentLocationRequest.Builder().setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                        .setMaxUpdateAgeMillis(LocationSharePolicy.MAX_FIX_AGE_MS)
                        .setDurationMillis(15_000L).build()
                    LocationServices.getFusedLocationProviderClient(context).getCurrentLocation(request, cancel.token).await()
                } finally { cancel.cancel() }
                val approximate = requireNotNull(location?.let { LocationSharePolicy.approximate(it.latitude, it.longitude) }) { "Location unavailable" }
                if (!stillConsented() || lifecycle.currentState != Lifecycle.State.RESUMED) break
                val first = !writeAttempted
                writeAttempted = true
                // No GPS access inside the non-cancellable network transaction.
                withContext(NonCancellable) {
                    if (first) repository.start(chatId, myUid, peerUid, consent.id, approximate.first, approximate.second, ::stillConsented)
                    else repository.update(chatId, myUid, consent.id, approximate.first, approximate.second, ::stillConsented)
                }
                if (consent.allowed.get()) sharing = true
                delay(30_000L)
            }
        } catch (error: CancellationException) { throw error }
        catch (error: Exception) { if (consent.allowed.get()) toast(ChatSyncPolicy.failure(error, "Live location")) }
        finally {
            consent.allowed.set(false)
            if (writeAttempted) withContext(NonCancellable) {
                try { repository.stop(chatId, myUid, consent.id) }
                catch (_: Exception) { /* Server freshness gate expires the point even offline. */ }
            }
            if (session === consent) { session = null; sharing = false }
        }
    }

    if (session != null) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text(if (sharing) "Sharing approximate live location" else "Starting live location…")
                if (sharing) {
                    val expiry = ownPoint?.startedAt?.toDate()?.time?.plus(LiveLocationPolicy.HOUR_MS)
                    val remaining = (expiry?.minus(now) ?: (LiveLocationPolicy.HOUR_MS - (SystemClock.elapsedRealtime() - (session?.startedElapsed ?: SystemClock.elapsedRealtime())))).coerceIn(0L, LiveLocationPolicy.HOUR_MS)
                    Text("Ends in up to " + ((remaining + 59_999L) / 60_000L) + " min · foreground only", style = MaterialTheme.typography.labelSmall)
                }
            }
            TextButton(onClick = { stopLocal() }, modifier = Modifier.testTag("stop_live_location")) { Text("Stop") }
        }
    } else if (ownPoint?.visible(now) == true) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Approximate location recently shared", Modifier.weight(1f))
            TextButton(onClick = {
                val point = ownPoint ?: return@TextButton
                scope.launch {
                    try { repository.stop(chatId, myUid, point.sessionId); ownPoint = null }
                    catch (e: CancellationException) { throw e }
                    catch (e: Exception) { toast(ChatSyncPolicy.failure(e, "Stop location")) }
                }
            }) { Text("Revoke") }
        }
    }

    peerPoint?.takeIf { permittedChat && it.visible(now) }?.let { point ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("$peerName is sharing approximate live location")
                Text("Latest point · " + LocationSharePolicy.label(point.latitude, point.longitude), style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = {
                if (!point.visible(System.currentTimeMillis())) return@TextButton
                val coords = "${point.latitude},${point.longitude}"
                try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$coords?q=$coords"))) }
                catch (_: ActivityNotFoundException) { toast("No maps app installed.") }
            }, modifier = Modifier.testTag("open_live_location")) { Text("Map") }
        }
    }

    if (showPrompt) AlertDialog(onDismissRequest = dismissPrompt,
        title = { Text("Share live location?") },
        text = { Text("Only $peerName in this accepted chat can see your approximate location. It updates about every 30 seconds while you keep this chat open, for up to one hour. Leaving the chat or app stops updates; if offline, the last point becomes unavailable within 90 seconds. You can stop anytime. The recipient could save a visible point.") },
        confirmButton = { TextButton(enabled = permittedChat && session == null, onClick = {
            dismissPrompt()
            if (hasPermission()) startConsented()
            else { permissionPending = true; permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
        }, modifier = Modifier.testTag("confirm_live_location")) { Text("Share for up to 1 hour") } },
        dismissButton = { TextButton(onClick = dismissPrompt) { Text("Cancel") } })
}

package com.example.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppUpdates
import com.example.core.AvailableUpdate
import com.example.core.StartupUpdatePolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

/** Checks metadata on normal launches/resumes; no network or installation is forced on the user. */
@Composable
fun StartupUpdatePrompt(eligible: Boolean) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val installed = remember(context) { runCatching { AppUpdates.currentVersionCode(context) }.getOrDefault(Long.MAX_VALUE) }
    var lastCheckedAt by remember { mutableStateOf<Long?>(null) }
    var offer by remember { mutableStateOf<AvailableUpdate?>(null) }
    var dismissed by rememberSaveable { mutableStateOf<Long?>(null) }

    LaunchedEffect(eligible, lifecycleState) {
        if (!StartupUpdatePolicy.shouldCheck(eligible, lifecycleState == Lifecycle.State.RESUMED,
                lastCheckedAt, SystemClock.elapsedRealtime())) return@LaunchedEffect
        try {
            offer = AppUpdates.check(context)
            lastCheckedAt = SystemClock.elapsedRealtime()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Offline, invalid website metadata or a temporary outage must never block app entry.
            offer = null
            lastCheckedAt = SystemClock.elapsedRealtime()
        }
    }

    val update = offer
    if (update != null && StartupUpdatePolicy.shouldOffer(eligible, installed, update.versionCode, dismissed)) {
        key(update.versionCode) {
            // Leaving the normal home route (including incoming calls) removes this dialog,
            // cancels an in-flight transfer, and leaves the existing route/call fully usable.
            LaunchUpdateDialog(update, onLater = { dismissed = update.versionCode })
        }
    }
}

@Composable
private fun LaunchUpdateDialog(update: AvailableUpdate, onLater: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var ready by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var installMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onLater,
        title = { Text("Update For You") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("A newer version (V${update.versionCode}) is available on the official For You website.")
                Text("Your existing account and chats stay in the app. You can update now or continue for now.",
                    style = MaterialTheme.typography.bodySmall)
                if (downloading) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Text("Downloading… ${(progress * 100).toInt()}%")
                }
                if (ready != null) Text("Download verified. Tap Install update and follow Android's confirmation.")
                installMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                modifier = Modifier.testTag("startup_update_app"),
                enabled = !downloading,
                onClick = {
                    error = null
                    installMessage = null
                    val apk = ready
                    if (apk != null) {
                        try {
                            AppUpdates.install(context, apk, update.versionCode)
                            error = "Follow Android's confirmation. If install permission opened, allow installs from For You and tap Install update again."
                        } catch (e: Exception) {
                            error = e.localizedMessage ?: "Unable to install the update."
                        }
                    } else if (!downloading) {
                        downloading = true
                        progress = 0f
                        scope.launch {
                            try {
                                ready = AppUpdates.download(context, update) { progress = it }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = e.localizedMessage ?: "Download failed. Try again."
                            } finally {
                                downloading = false
                            }
                        }
                    }
                }
            ) {
                Text(if (ready != null) "Install update" else if (downloading) "Downloading…" else "Update app")
            }
        },
        dismissButton = {
            TextButton(onClick = onLater, modifier = Modifier.testTag("startup_update_later")) {
                Text(if (downloading) "Cancel download" else "Later")
            }
        }
    )
}

package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.AppUpdates
import com.example.core.AvailableUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun AppUpdatePanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf<AvailableUpdate?>(null) }
    var downloaded by remember { mutableStateOf<File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf("") }

    Text("Installed version: ${AppUpdates.currentVersion(context)} (V${AppUpdates.currentVersionCode(context)})")
    OutlinedButton(enabled = !busy, onClick = {
        if (!busy) {
            busy = true
            progress = null
            available = null
            downloaded = null
            message = "Checking the For You website…"
            scope.launch {
                try {
                    val update = AppUpdates.check(context)
                    available = update
                    if (update == null) {
                        message = "No newer version is available on the website."
                    } else {
                        message = "Downloading V${update.versionCode} directly from the For You website…"
                        progress = 0f
                        // One tap checks the current public website release AND starts the download.
                        downloaded = AppUpdates.download(context, update) { progress = it }
                        message = "V${update.versionCode} verified. Tap Install update to keep your existing app and data."
                    }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    downloaded = null
                    message = e.localizedMessage ?: "Update failed. Tap Check for updates to try again."
                } finally {
                    busy = false
                    progress = null
                }
            }
        }
    }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Updating…" else "Check for updates") }

    val readyUpdate = available
    val readyFile = downloaded
    if (!busy && readyUpdate != null && readyFile != null) {
        Button(onClick = {
            try {
                AppUpdates.install(context, readyFile, readyUpdate.versionCode)
                message = "Follow Android's confirmation. If permission settings opened, allow installs from For You, then tap Install update again."
            } catch (e: Exception) { message = e.localizedMessage ?: "Install failed." }
        }, modifier = Modifier.fillMaxWidth()) { Text("Install update") }
    }
    progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()); Text("${(it * 100).toInt()}%") }
    if (busy && progress == null) CircularProgressIndicator(modifier = Modifier.size(24.dp))
    if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall)
    Text("Downloads from foryou.rawan.in. Only newer APKs signed with the permanent For You key are accepted. Never uninstall your current app.", style = MaterialTheme.typography.bodySmall)
}

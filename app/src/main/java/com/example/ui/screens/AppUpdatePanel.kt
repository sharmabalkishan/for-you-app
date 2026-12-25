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
    Text("Installed version: ${AppUpdates.currentVersion(context)}")
    OutlinedButton(enabled = !busy, onClick = {
        scope.launch {
            busy = true
            downloaded = null
            try {
                available = AppUpdates.check(context)
                message = if (available == null) "You're up to date." else "New update available: ${available?.versionName}."
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.localizedMessage ?: "Update check failed." }
            finally { busy = false }
        }
    }, modifier = Modifier.fillMaxWidth()) { Text("Check for updates") }
    available?.let { update ->
        if (downloaded == null) {
            Button(enabled = !busy, onClick = {
                scope.launch {
                    busy = true
                    progress = 0f
                    try {
                        downloaded = AppUpdates.download(context, update) { progress = it }
                        message = "Verified update ready to install. Your existing app and data will be retained."
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) { message = e.localizedMessage ?: "Download failed." }
                    finally { busy = false; progress = null }
                }
            }, modifier = Modifier.fillMaxWidth()) { Text("Download update") }
        } else {
            Button(onClick = {
                try {
                    AppUpdates.install(context, downloaded!!, update.versionCode)
                    message = "Follow Android's confirmation. If permission settings opened, allow installs from For You, then tap Install update again."
                } catch (e: Exception) { message = e.localizedMessage ?: "Install failed." }
            }, modifier = Modifier.fillMaxWidth()) { Text("Install update") }
        }
    }
    progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()); Text("${(it * 100).toInt()}%") }
    if (busy && progress == null) CircularProgressIndicator(modifier = Modifier.size(24.dp))
    if (message.isNotBlank()) Text(message, style = MaterialTheme.typography.bodySmall)
    Text("Only newer releases signed with the permanent For You key can be installed. Never uninstall the current app.", style = MaterialTheme.typography.bodySmall)
}

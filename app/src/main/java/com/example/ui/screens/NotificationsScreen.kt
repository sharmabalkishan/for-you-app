package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ActivityPolicy
import com.example.core.MediaUtils
import com.example.data.model.AppNotification
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.*

@Composable
fun NotificationsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onFollowRequests:()->Unit = {},
    onOpen: (AppNotification, ActivityPolicy.Destination) -> Unit
) {
    BackHandler { onBack() }
    val notifications by viewModel.notificationsState.collectAsStateWithLifecycle()
    val followRequests by viewModel.followRequestIdsState.collectAsStateWithLifecycle()
    val error by viewModel.notificationError.collectAsStateWithLifecycle()
    val loading by viewModel.notificationLoading.collectAsStateWithLifecycle()
    val refreshing by viewModel.notificationRefreshing.collectAsStateWithLifecycle()
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    var newPostsOnly by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    val bulkBusy by viewModel.activityBulkBusy.collectAsStateWithLifecycle()
    val pending by viewModel.activityPending.collectAsStateWithLifecycle()
    val ready by viewModel.notificationReady.collectAsStateWithLifecycle()
    val canBulk=ready&&!bulkBusy&&pending.isEmpty()&&!refreshing
    val unread = notifications.filter { !it.read }
    val shown = (if (unreadOnly) unread else notifications).filter { !newPostsOnly || it.type == "new_post" }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false }, title = { Text("Clear activity?") },
        text = { Text("This clears all current activity items, including new-post activity. Your posts, comments and chats are not deleted.") },
        confirmButton = { TextButton(enabled=canBulk,onClick = { confirming = false; viewModel.updateAllActivity(true) }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } }
    )
    Column(Modifier.fillMaxSize().background(AppAppearance.backgroundFor(Color.White)).windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack,"Back") }
            Text("Activity", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            IconButton(onClick = viewModel::refreshNotifications, enabled = !refreshing) {
                Icon(Icons.Filled.Refresh,"Refresh activity")
            }
            IconButton(onClick = { viewModel.updateAllActivity(false) }, enabled = canBulk && unread.isNotEmpty()) {
                Icon(Icons.Filled.DoneAll,"Mark all read", tint = AppearanceDeepPink)
            }
            IconButton(onClick = { confirming = true }, enabled = canBulk && notifications.isNotEmpty()) {
                Icon(Icons.Filled.DeleteSweep,"Clear activity")
            }
        }
        TextButton(onClick=onFollowRequests,modifier=Modifier.fillMaxWidth().padding(horizontal=12.dp)) {
            Text("Follow requests" + (followRequests?.let{" (${it.size})"}?:""),modifier=Modifier.weight(1f))
            Text("View")
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !unreadOnly && !newPostsOnly, onClick = { unreadOnly = false; newPostsOnly = false }, label = { Text("All") })
            FilterChip(selected = unreadOnly, onClick = { unreadOnly = true; newPostsOnly = false }, label = { Text(if(ready)"Unread (${unread.size})" else "Unread") })
            FilterChip(selected = newPostsOnly, onClick = { unreadOnly = false; newPostsOnly = true }, label = { Text("New posts") })
        }
        if (refreshing || loading || bulkBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { message ->
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(message, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::refreshNotifications, enabled = !refreshing) { Text("Retry") }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (shown.isEmpty() && ready && !loading && error == null) item {
                EmptyStateCard(title = if (newPostsOnly) "No recent posts" else if (unreadOnly) "No unread activity" else "All caught up",
                    subtitle = if (newPostsOnly) "New media posts from accounts you follow will appear here."
                    else "Likes, comments, follows and other updates appear here.")
            }
            items(shown, key = { it.id }) { item ->
                val isUnread = !item.read
                Row(Modifier.fillMaxWidth().background(if (isUnread) AppearanceLightPink.copy(alpha = .40f) else AppAppearance.surfaceFor(Color.White))
                    .clickable {
                        if (isUnread&&ready&&!bulkBusy&&item.id !in pending) {
                            // ViewModel scope survives navigation to the destination.
                            viewModel.markActivityRead(item)
                        }
                        onOpen(item, ActivityPolicy.destination(item))
                    }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    UserAvatar(name = item.actorName, photoUrl = item.actorPhotoUrl, size = 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.message, style = MaterialTheme.typography.bodyMedium, color = AppearanceDarkText)
                        Text(MediaUtils.formatRelativeTime(item.createdAt?.toDate()?.time ?: 0L),
                            style = MaterialTheme.typography.labelSmall, color = AppearanceSecondaryText)
                    }
                    if(item.id in pending)CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.dp)
                    else if (isUnread) Surface(Modifier.size(8.dp), shape = CircleShape, color = AppearanceDeepPink) {}
                }
            }
        }
    }
}

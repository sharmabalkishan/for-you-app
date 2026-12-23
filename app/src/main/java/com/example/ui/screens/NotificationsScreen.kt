package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.MediaUtils
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.SoftLoveBackground
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveLightPink
import com.example.ui.theme.SoftLoveSecondaryText
import kotlinx.coroutines.launch

@Composable
fun NotificationsScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    val notifications by viewModel.notificationsState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Surface(color = Color.White, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SoftLoveDarkText)
                }
                Text(
                    text = "Notifications",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SoftLoveDarkText,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    enabled = notifications.any { !it.read },
                    onClick = { scope.launch { viewModel.socialRepo.markAllNotificationsRead(notifications) } }
                ) {
                    Icon(Icons.Filled.DoneAll, contentDescription = "Mark all read", tint = SoftLoveDeepPink)
                }
                IconButton(
                    enabled = notifications.isNotEmpty(),
                    onClick = { scope.launch { viewModel.socialRepo.clearAllNotifications(notifications) } }
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear all", tint = SoftLoveSecondaryText)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (notifications.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "All caught up",
                        subtitle = "Likes, comments, friend requests, and game invites will show up right here."
                    )
                }
            } else {
                items(notifications, key = { it.id }) { notif ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (!notif.read) {
                                    scope.launch { viewModel.socialRepo.markNotificationRead(notif.id) }
                                }
                            },
                        shape = RoundedCornerShape(18.dp),
                        color = if (notif.read) Color.White else SoftLoveLightPink.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, SoftLoveBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(name = notif.actorName, photoUrl = notif.actorPhotoUrl, size = 44.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(notif.message, style = MaterialTheme.typography.bodyMedium, color = SoftLoveDarkText)
                                Text(
                                    MediaUtils.formatRelativeTime(notif.createdAt?.toDate()?.time ?: 0L),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoftLoveSecondaryText
                                )
                            }
                            if (!notif.read) {
                                Surface(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape),
                                    color = SoftLoveDeepPink
                                ) {}
                            }
                        }
                    }
                }
            }
        }
    }
}

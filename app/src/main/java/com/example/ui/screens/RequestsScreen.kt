package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FriendRequest
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.AppearanceBackground as SoftLoveBackground
import com.example.ui.theme.AppearanceBorder as SoftLoveBorder
import com.example.ui.theme.AppearanceDarkText as SoftLoveDarkText
import com.example.ui.theme.AppearanceDeepPink as SoftLoveDeepPink
import com.example.ui.theme.AppearanceSecondaryText as SoftLoveSecondaryText
import kotlinx.coroutines.launch

@Composable
fun RequestsScreen(
    viewModel: MainViewModel,
    me: UserProfile
) {
    val scope = rememberCoroutineScope()
    val allRequests by viewModel.friendRequestsState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val blockedUids = remember(blocked) { blocked.map { it.blockedUid }.toSet() }

    val received = remember(allRequests, me.userId, blockedUids) {
        allRequests.filter { it.toUid == me.userId && it.status == "pending" && it.fromUid !in blockedUids }
    }
    val sent = remember(allRequests, me.userId) {
        allRequests.filter { it.fromUid == me.userId && it.status == "pending" }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var rejectTarget by remember { mutableStateOf<FriendRequest?>(null) }
    var cancelTarget by remember { mutableStateOf<FriendRequest?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
        ) {
            Text(
                text = "Friend Requests",
                style = MaterialTheme.typography.headlineLarge,
                color = SoftLoveDarkText,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = SoftLoveBackground,
                contentColor = SoftLoveDeepPink
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Received (${received.size})", fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Sent (${sent.size})", fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium) }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (selectedTab == 0) {
                    if (received.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No incoming requests",
                                subtitle = "Share your Friend Code (${me.friendCode}) so friends can connect with you."
                            )
                        }
                    } else {
                        items(received, key = { it.id }) { req ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, SoftLoveBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(name = req.fromName, photoUrl = req.fromPhotoUrl, size = 48.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(req.fromName, style = MaterialTheme.typography.titleMedium, color = SoftLoveDarkText)
                                        Text("@${req.fromUsername}", style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        viewModel.socialRepo.respondFriendRequest(req, true, me)
                                                            .onSuccess { viewModel.showToast("Now friends with ${req.fromName}!") }
                                                    }
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = SoftLoveDeepPink)
                                            ) { Text("Accept") }
                                            OutlinedButton(
                                                onClick = { rejectTarget = req },
                                                shape = RoundedCornerShape(12.dp)
                                            ) { Text("Reject", color = SoftLoveDarkText) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (sent.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No pending sent requests",
                                subtitle = "Requests you send from Friends Search will appear here until accepted."
                            )
                        }
                    } else {
                        items(sent, key = { it.id }) { req ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, SoftLoveBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    UserAvatar(name = req.toName, photoUrl = req.toPhotoUrl, size = 48.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(req.toName, style = MaterialTheme.typography.titleMedium, color = SoftLoveDarkText)
                                        Text("@${req.toUsername} • Pending", style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                                    }
                                    OutlinedButton(
                                        onClick = { cancelTarget = req },
                                        shape = RoundedCornerShape(12.dp)
                                    ) { Text("Cancel", color = SoftLoveDeepPink) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    rejectTarget?.let { req ->
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            containerColor = Color.White,
            title = { Text("Reject request?") },
            text = { Text("Reject friend request from ${req.fromName}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        rejectTarget = null
                        scope.launch {
                            viewModel.socialRepo.respondFriendRequest(req, false, me)
                                .onSuccess { viewModel.showToast("Request rejected.") }
                        }
                    }
                ) { Text("Reject", color = SoftLoveDeepPink) }
            },
            dismissButton = { TextButton(onClick = { rejectTarget = null }) { Text("Cancel") } }
        )
    }

    cancelTarget?.let { req ->
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            containerColor = Color.White,
            title = { Text("Cancel sent request?") },
            text = { Text("Withdraw your request to ${req.toName}?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        cancelTarget = null
                        scope.launch {
                            viewModel.socialRepo.cancelFriendRequest(req.id)
                                .onSuccess { viewModel.showToast("Request cancelled.") }
                        }
                    }
                ) { Text("Yes, cancel", color = SoftLoveDeepPink) }
            },
            dismissButton = { TextButton(onClick = { cancelTarget = null }) { Text("Keep") } }
        )
    }
}

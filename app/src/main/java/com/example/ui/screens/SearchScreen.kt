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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UserProfile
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
fun SearchScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    embedded: Boolean = false,
    onOpenFriends: (() -> Unit)? = null,
    onOpenRequests: (() -> Unit)? = null
) {
    BackHandler(enabled = !embedded) { onBack() }
    val scope = rememberCoroutineScope()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val requests by viewModel.friendRequestsState.collectAsStateWithLifecycle()
    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0=All, 1=People, 2=Friend Code

    val friendUids = remember(friendships) { viewModel.friendUidsFrom(friendships) }
    val blockedUids = remember(blocked) { blocked.map { it.blockedUid }.toSet() }

    val results = remember(directory, query, selectedTab, blockedUids, me.userId) {
        val q = query.trim().lowercase()
        directory.filter { entry ->
            entry.userId != me.userId && entry.userId !in blockedUids && when {
                q.isBlank() -> selectedTab != 2
                selectedTab == 2 -> entry.friendCode.lowercase().contains(q)
                selectedTab == 1 -> entry.fullNameLower.contains(q) || entry.usernameLower.contains(q) || entry.fullName.lowercase().contains(q)
                else -> entry.fullName.lowercase().contains(q) ||
                    entry.username.lowercase().contains(q) ||
                    entry.friendCode.lowercase().contains(q)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground)
            .then(if (embedded) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing))
    ) {
        Surface(color = Color.White, shadowElevation = 2.dp) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!embedded) IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SoftLoveDarkText)
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search by name, username or Friend Code") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = SoftLoveDeepPink) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SoftLoveDeepPink,
                            unfocusedBorderColor = SoftLoveBorder,
                            focusedContainerColor = SoftLoveBackground,
                            unfocusedContainerColor = SoftLoveBackground
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                            .testTag("search_input")
                    )
                }
                if (onOpenFriends != null || onOpenRequests != null) Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    onOpenFriends?.let { action -> OutlinedButton(onClick = action, modifier = Modifier.weight(1f)) { Text("Friends") } }
                    onOpenRequests?.let { action -> OutlinedButton(onClick = action, modifier = Modifier.weight(1f)) { Text("Requests") } }
                }
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.White,
                    contentColor = SoftLoveDeepPink
                ) {
                    listOf("All", "People", "Friend Code").forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(label, fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium) }
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (results.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No matching people yet",
                        subtitle = "Try another name, username, or exact Friend Code like FY-ABC123."
                    )
                }
            } else {
                items(results, key = { it.userId }) { entry ->
                    val isFriend = entry.userId in friendUids
                    val sentPending = requests.firstOrNull { it.fromUid == me.userId && it.toUid == entry.userId && it.status == "pending" }
                    val receivedPending = requests.firstOrNull { it.toUid == me.userId && it.fromUid == entry.userId && it.status == "pending" }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(entry.userId) },
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, SoftLoveBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(name = entry.fullName, photoUrl = entry.photoUrl, size = 48.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.fullName, style = MaterialTheme.typography.titleMedium, color = SoftLoveDarkText)
                                Text("@${entry.username}", style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                                Text(entry.friendCode, style = MaterialTheme.typography.labelSmall, color = SoftLoveDeepPink)
                            }
                            when {
                                isFriend -> {
                                    OutlinedButton(onClick = { onOpenProfile(entry.userId) }, shape = RoundedCornerShape(12.dp)) {
                                        Text("Friends", color = SoftLoveDeepPink)
                                    }
                                }
                                receivedPending != null -> {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                viewModel.socialRepo.respondFriendRequest(receivedPending, accept = true, me = me)
                                                    .onSuccess { viewModel.showToast("Friend request accepted!") }
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = SoftLoveDeepPink)
                                    ) { Text("Accept") }
                                }
                                sentPending != null -> {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                viewModel.socialRepo.cancelFriendRequest(sentPending.id)
                                                    .onSuccess { viewModel.showToast("Request cancelled.") }
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(containerColor = SoftLoveLightPink)
                                    ) { Text("Sent", color = SoftLoveDarkText) }
                                }
                                else -> {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                viewModel.socialRepo.sendFriendRequest(me, entry)
                                                    .onSuccess { viewModel.showToast("Friend request sent!") }
                                                    .onFailure { viewModel.showToast(it.localizedMessage ?: "Could not send request.") }
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = SoftLoveDeepPink)
                                    ) { Text("Add Friend") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

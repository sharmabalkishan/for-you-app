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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.MediaUtils
import com.example.data.model.AiCompanions
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.AiBotBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UnreadBadge
import com.example.ui.components.UserAvatar
import com.example.ui.theme.SoftLoveBackground
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveSecondaryText
import kotlinx.coroutines.launch

@Composable
fun ChatInboxScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    onBack: () -> Unit,
    onOpenAiChat: (String) -> Unit,
    onOpenDirectChat: (String, String) -> Unit,
    onOpenSettings: () -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()
    val chats by viewModel.chatsState.collectAsStateWithLifecycle()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()
    val blockedUids = remember(blocked) { blocked.map { it.blockedUid }.toSet() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }

    val activeChats = remember(chats, blockedUids, searchQuery, directory) {
        chats.filter { chat ->
            val otherUid = chat.participantUids.firstOrNull { it != me.userId } ?: return@filter false
            val other = directory.firstOrNull { it.userId == otherUid }
            val matchesQuery = searchQuery.isBlank() ||
                (other?.fullName?.contains(searchQuery, ignoreCase = true) == true) ||
                chat.lastMessage.contains(searchQuery, ignoreCase = true)
            chat.status == "active" && otherUid !in blockedUids && matchesQuery
        }
    }
    val requestChats = remember(chats, blockedUids) {
        chats.filter { chat ->
            val otherUid = chat.participantUids.firstOrNull { it != me.userId } ?: return@filter false
            chat.status == "request" && chat.requestedBy != me.userId && otherUid !in blockedUids
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Surface(color = Color.White, shadowElevation = 2.dp) {
            Column {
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
                        text = "Messages",
                        style = MaterialTheme.typography.headlineMedium,
                        color = SoftLoveDarkText,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { searching = !searching }) {
                        Icon(Icons.Filled.Search, contentDescription = "Search chats", tint = SoftLoveDarkText)
                    }
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Menu", tint = SoftLoveDarkText)
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }, containerColor = Color.White) {
                        DropdownMenuItem(
                            text = { Text("Message Settings") },
                            onClick = { menuExpanded = false; onOpenSettings() }
                        )
                    }
                }

                if (searching) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search conversations...") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SoftLoveDeepPink,
                            unfocusedBorderColor = SoftLoveBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = Color.White,
                    contentColor = SoftLoveDeepPink
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Messages", fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Requests (${requestChats.size})", fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium) }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectedTab == 0) {
                // Pinned AI companions: Sanvi & Jordan
                items(
                    AiCompanions.ALL.filter { searchQuery.isBlank() || it.name.contains(searchQuery, true) },
                    key = { "ai_${it.id}" }
                ) { bot ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenAiChat(bot.id) },
                        shape = RoundedCornerShape(18.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, SoftLoveBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(name = bot.name, drawableRes = bot.avatarRes, size = 50.dp, showOnline = true, online = true)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(bot.name, style = MaterialTheme.typography.titleMedium, color = SoftLoveDarkText)
                                    AiBotBadge()
                                }
                                Text(
                                    text = "Private AI chat • Roman Hinglish",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftLoveSecondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Direct human conversations
                if (activeChats.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "Start a conversation",
                            subtitle = "Chat with Sanvi or Jordan above, or tap Message on any friend."
                        )
                    }
                } else {
                    items(activeChats, key = { it.id }) { chat ->
                        val otherUid = chat.participantUids.firstOrNull { it != me.userId }.orEmpty()
                        val other = directory.firstOrNull { it.userId == otherUid }
                        val unreadCount = (chat.unreadCounts[me.userId]?.toInt() ?: 0).let {
                            if (it > 0) it else if (me.userId in chat.unreadBy) 1 else 0
                        }
                        val isUnread = unreadCount > 0
                        val isMuted = me.userId in chat.mutedBy

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenDirectChat(chat.id, otherUid) },
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, SoftLoveBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                UserAvatar(
                                    name = other?.fullName ?: "Friend",
                                    photoUrl = other?.photoUrl.orEmpty(),
                                    size = 50.dp,
                                    showOnline = true,
                                    online = other?.online == true
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = other?.fullName ?: "Friend",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = if (isUnread) FontWeight.Bold else FontWeight.SemiBold,
                                            color = SoftLoveDarkText,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = MediaUtils.formatClockTime(chat.updatedAt?.toDate()?.time ?: 0L),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SoftLoveSecondaryText
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = chat.lastMessage.ifBlank { "Say hi!" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isUnread) SoftLoveDarkText else SoftLoveSecondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isMuted) {
                                            Icon(
                                                Icons.Filled.NotificationsOff,
                                                contentDescription = "Muted",
                                                tint = SoftLoveSecondaryText,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                        if (isUnread) {
                                            UnreadBadge(count = unreadCount)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (requestChats.isEmpty()) {
                    item {
                        EmptyStateCard(
                            title = "No message requests",
                            subtitle = "Messages from people outside your friends list appear here."
                        )
                    }
                } else {
                    items(requestChats, key = { it.id }) { chat ->
                        val otherUid = chat.participantUids.firstOrNull { it != me.userId }.orEmpty()
                        val other = directory.firstOrNull { it.userId == otherUid }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, SoftLoveBorder)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    UserAvatar(name = other?.fullName ?: "User", photoUrl = other?.photoUrl.orEmpty(), size = 44.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(other?.fullName ?: "User", style = MaterialTheme.typography.titleMedium)
                                        Text(chat.lastMessage, style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { scope.launch { viewModel.chatRepo.acceptMessageRequest(chat.id) } },
                                        colors = ButtonDefaults.buttonColors(containerColor = SoftLoveDeepPink),
                                        shape = RoundedCornerShape(12.dp)
                                    ) { Text("Accept") }
                                    OutlinedButton(
                                        onClick = { scope.launch { viewModel.chatRepo.deleteChat(chat.id) } },
                                        shape = RoundedCornerShape(12.dp)
                                    ) { Text("Delete", color = SoftLoveDarkText) }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                viewModel.socialRepo.blockUser(otherUid, other?.fullName.orEmpty())
                                                viewModel.chatRepo.deleteChat(chat.id)
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp)
                                    ) { Text("Block", color = SoftLoveDeepPink) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

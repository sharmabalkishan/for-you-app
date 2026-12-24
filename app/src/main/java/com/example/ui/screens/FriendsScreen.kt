package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AiCompanions
import com.example.data.model.DirectoryEntry
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.AiBotBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.theme.SoftLoveBackground
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveLightPink
import com.example.ui.theme.SoftLovePrimaryPink
import com.example.ui.theme.SoftLoveSecondaryText
import kotlinx.coroutines.launch

@Composable
fun FriendsScreen(
    viewModel: MainViewModel,
    me: UserProfile,
    onOpenSearch: () -> Unit,
    onOpenAiChat: (String) -> Unit,
    onOpenFriendChat: (DirectoryEntry) -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenShayariFeed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val friendships by viewModel.friendshipsState.collectAsStateWithLifecycle()
    val directory by viewModel.directoryState.collectAsStateWithLifecycle()
    val blocked by viewModel.blockedUsersState.collectAsStateWithLifecycle()

    val blockedUids = remember(blocked) { blocked.map { it.blockedUid }.toSet() }
    val friendsList = remember(friendships, directory, blockedUids) {
        val uids = viewModel.friendUidsFrom(friendships)
        directory.filter { it.userId in uids && it.userId !in blockedUids }
    }

    var removeTarget by remember { mutableStateOf<DirectoryEntry?>(null) }
    var blockTarget by remember { mutableStateOf<DirectoryEntry?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Friends header with Search icon at top-right (EXACT placement!)
            item(key = "friends_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Friends",
                        style = MaterialTheme.typography.headlineLarge,
                        color = SoftLoveDarkText,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("friends_search_button")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, SoftLoveBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Search friends",
                                tint = SoftLoveDeepPink,
                                modifier = Modifier.padding(6.dp).size(20.dp)
                            )
                        }
                    }
                }
            }

            // My Friend Code card
            item(key = "friend_code_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SoftLoveLightPink.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, SoftLovePrimaryPink.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "My Referral Link",
                                style = MaterialTheme.typography.labelMedium,
                                color = SoftLoveSecondaryText
                            )
                            Text(
                                text = "foryou://invite?ref=${me.friendCode}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SoftLoveDarkText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Friend Code: ${me.friendCode.ifBlank { "FY-NEW" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftLoveSecondaryText
                            )
                        }
                        IconButton(
                            onClick = {
                                val inviteLink = "foryou://invite?ref=${me.friendCode}"
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("FOR YOU referral link", inviteLink))
                                viewModel.showToast("Referral link copied!")
                            }
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy Friend Code", tint = SoftLoveDeepPink)
                        }
                        IconButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        Intent.EXTRA_TEXT,
                                        "Join me on FOR YOU!\n" +
                                            "My referral code: ${me.friendCode}\n" +
                                            "Open invite in FOR YOU: foryou://invite?ref=${me.friendCode}\n" +
                                            "If you don't have the app yet, download it here: https://github.com/sharmabalkishan/for-you-app/releases/tag/beta"
                                    )
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Friend Code"))
                            }
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share Friend Code", tint = SoftLoveDeepPink)
                        }
                    }
                }
            }

            // Shayari Feed entry card (keeps Home Screen & bottom nav completely untouched!)
            item(key = "shayari_feed_entry") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_shayari_feed_card")
                        .clickable { onOpenShayariFeed() },
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SoftLovePrimaryPink.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "Shayari Feed",
                            tint = SoftLoveDeepPink,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Shayari Feed",
                                style = MaterialTheme.typography.titleMedium,
                                color = SoftLoveDarkText
                            )
                            Text(
                                text = "Daily Shayari by Sanvi & Jordan • 11 categories",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftLoveSecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "Open",
                            style = MaterialTheme.typography.labelMedium,
                            color = SoftLoveDeepPink,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // AI Friends: Sanvi & Jordan (automatically included, never duplicated)
            item(key = "ai_friends_label") {
                Text(
                    text = "AI Friends (2)",
                    style = MaterialTheme.typography.titleMedium,
                    color = SoftLoveDarkText,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(AiCompanions.ALL, key = { "ai_${it.id}" }) { companion ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_friend_${companion.id}")
                        .clickable { onOpenAiChat(companion.id) },
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SoftLoveBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatar(
                            name = companion.name,
                            drawableRes = companion.avatarRes,
                            size = 50.dp,
                            showOnline = true,
                            online = true
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = companion.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SoftLoveDarkText
                                )
                                AiBotBadge()
                            }
                            Text(
                                text = companion.tagline,
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftLoveSecondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onOpenAiChat(companion.id) }) {
                            Icon(
                                Icons.Filled.ChatBubbleOutline,
                                contentDescription = "Chat with ${companion.name}",
                                tint = SoftLoveDeepPink
                            )
                        }
                    }
                }
            }

            // Real Friends section
            item(key = "my_friends_label") {
                Text(
                    text = "My Friends (${friendsList.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = SoftLoveDarkText,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            if (friendsList.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Find your circle",
                        subtitle = "Search friends by name, username, or Friend Code to start chatting and playing live games.",
                        actionLabel = "Search People",
                        onAction = onOpenSearch
                    )
                }
            } else {
                items(friendsList, key = { it.userId }) { friend ->
                    FriendRowCard(
                        friend = friend,
                        onOpenProfile = { onOpenProfile(friend.userId) },
                        onMessage = { onOpenFriendChat(friend) },
                        onRemove = { removeTarget = friend },
                        onBlock = { blockTarget = friend },
                        onReport = {
                            scope.launch {
                                viewModel.socialRepo.submitReport("user", friend.userId, "Reported from Friends")
                                viewModel.showToast("Report submitted.")
                            }
                        }
                    )
                }
            }
        }
    }

    removeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            containerColor = Color.White,
            title = { Text("Remove ${target.fullName}?") },
            text = { Text("You can always send a new friend request later.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        removeTarget = null
                        scope.launch {
                            viewModel.socialRepo.removeFriend(target.userId)
                                .onSuccess { viewModel.showToast("Removed from friends.") }
                        }
                    }
                ) { Text("Remove", color = SoftLoveDeepPink) }
            },
            dismissButton = { TextButton(onClick = { removeTarget = null }) { Text("Cancel") } }
        )
    }

    blockTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { blockTarget = null },
            containerColor = Color.White,
            title = { Text("Block ${target.fullName}?") },
            text = { Text("They will be removed from your friends and hidden from your feed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        blockTarget = null
                        scope.launch {
                            viewModel.socialRepo.blockUser(target.userId, target.fullName)
                                .onSuccess { viewModel.showToast("User blocked.") }
                        }
                    }
                ) { Text("Block", color = SoftLoveDeepPink) }
            },
            dismissButton = { TextButton(onClick = { blockTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun FriendRowCard(
    friend: DirectoryEntry,
    onOpenProfile: () -> Unit,
    onMessage: () -> Unit,
    onRemove: () -> Unit,
    onBlock: () -> Unit,
    onReport: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenProfile() },
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        border = BorderStroke(1.dp, SoftLoveBorder)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatar(
                name = friend.fullName,
                photoUrl = friend.photoUrl,
                size = 48.dp,
                showOnline = true,
                online = friend.online
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = friend.fullName,
                    style = MaterialTheme.typography.titleMedium,
                    color = SoftLoveDarkText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "@${friend.username} • ${if (friend.online) "Online" else "Offline"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SoftLoveSecondaryText,
                    maxLines = 1
                )
            }
            IconButton(onClick = onMessage) {
                Icon(Icons.Filled.ChatBubbleOutline, contentDescription = "Message", tint = SoftLoveDeepPink)
            }
            Box {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Friend options", tint = SoftLoveSecondaryText)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = Color.White) {
                    DropdownMenuItem(text = { Text("View Profile") }, onClick = { expanded = false; onOpenProfile() })
                    DropdownMenuItem(text = { Text("Message") }, onClick = { expanded = false; onMessage() })
                    DropdownMenuItem(text = { Text("Remove Friend") }, onClick = { expanded = false; onRemove() })
                    DropdownMenuItem(text = { Text("Block", color = SoftLoveDeepPink) }, onClick = { expanded = false; onBlock() })
                    DropdownMenuItem(text = { Text("Report") }, onClick = { expanded = false; onReport() })
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AiCompanions
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.AiBotBadge
import com.example.ui.components.UserAvatar
import com.example.ui.theme.SoftLoveBackground
import com.example.ui.theme.SoftLoveBorder
import com.example.ui.theme.SoftLoveDarkText
import com.example.ui.theme.SoftLoveDeepPink
import com.example.ui.theme.SoftLoveSecondaryText
import kotlinx.coroutines.launch

@Composable
fun AiChatScreen(
    botId: String,
    me: UserProfile,
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val bot = remember(botId) { AiCompanions.byId(botId) }
    val scope = rememberCoroutineScope()
    val messagesFlow = remember(me.userId, bot.id) { viewModel.aiRepo.observeAiMessages(me.userId, bot.id) }
    val messages by messagesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var input by remember { mutableStateOf("") }
    var isStreaming by remember { mutableStateOf(false) }
    var streamingText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, streamingText.length) {
        val total = messages.size + if (streamingText.isNotEmpty()) 1 else 0
        if (total > 0) listState.animateScrollToItem(total - 1)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftLoveBackground)
            .imePadding()
    ) {
        Surface(color = Color.White, shadowElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .height(60.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SoftLoveDarkText)
                }
                UserAvatar(name = bot.name, drawableRes = bot.avatarRes, size = 40.dp, showOnline = true, online = true)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(bot.name, style = MaterialTheme.typography.titleMedium, color = SoftLoveDarkText)
                        AiBotBadge()
                    }
                    Text("Replies in Roman Hinglish • Private", style = MaterialTheme.typography.labelSmall, color = SoftLoveSecondaryText)
                }
                IconButton(
                    enabled = messages.isNotEmpty() && !isStreaming,
                    onClick = {
                        scope.launch {
                            viewModel.aiRepo.clearAiHistory(me.userId, bot.id, messages)
                            viewModel.showToast("Chat cleared.")
                        }
                    }
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear AI chat", tint = SoftLoveSecondaryText)
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        modifier = Modifier.widthIn(max = 290.dp),
                        shape = RoundedCornerShape(
                            topStart = 18.dp, topEnd = 18.dp,
                            bottomStart = if (isUser) 18.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 18.dp
                        ),
                        color = if (isUser) SoftLoveDeepPink else Color.White,
                        border = if (isUser) null else BorderStroke(1.dp, SoftLoveBorder)
                    ) {
                        Text(
                            text = msg.text,
                            color = if (isUser) Color.White else SoftLoveDarkText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            if (isStreaming) {
                item(key = "streaming_bubble") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                        Surface(
                            modifier = Modifier.widthIn(max = 290.dp),
                            shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, SoftLoveBorder)
                        ) {
                            if (streamingText.isBlank()) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), color = SoftLoveDeepPink, strokeWidth = 2.dp)
                                    Text("${bot.name} soch raha hai...", style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                                }
                            } else {
                                Text(
                                    text = streamingText,
                                    color = SoftLoveDarkText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                item(key = "error_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFFE5EC),
                        border = BorderStroke(1.dp, SoftLoveDeepPink.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = errorMsg.orEmpty(),
                            color = SoftLoveDeepPink,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        Surface(color = Color.White, shadowElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Message ${bot.name} in English or Hinglish...") },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SoftLoveDeepPink,
                        unfocusedBorderColor = SoftLoveBorder
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input")
                )
                IconButton(
                    enabled = input.isNotBlank() && !isStreaming,
                    onClick = {
                        val txt = input.trim()
                        input = ""
                        errorMsg = null
                        streamingText = ""
                        isStreaming = true
                        val snapshotHistory = messages
                        scope.launch {
                            val res = viewModel.aiRepo.sendMessageAndStreamReply(
                                userId = me.userId,
                                botId = bot.id,
                                userName = me.fullName,
                                history = snapshotHistory,
                                userText = txt,
                                onPartialReply = { partial -> streamingText = partial }
                            )
                            isStreaming = false
                            streamingText = ""
                            res.onFailure {
                                errorMsg = it.localizedMessage ?: "Failed to get response from ${bot.name}."
                            }
                        }
                    },
                    modifier = Modifier.testTag("ai_chat_send")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send to ${bot.name}",
                        tint = if (input.isNotBlank() && !isStreaming) SoftLoveDeepPink else SoftLoveSecondaryText
                    )
                }
            }
        }
    }
}

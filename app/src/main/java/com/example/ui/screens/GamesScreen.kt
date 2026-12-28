package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.GameEngine
import com.example.data.model.GameSession
import com.example.data.model.UserProfile
import com.example.ui.MainViewModel
import com.example.ui.components.PrimaryGradientButton
import com.example.ui.theme.AppearanceBackground as SoftLoveBackground
import com.example.ui.theme.AppearanceBorder as SoftLoveBorder
import com.example.ui.theme.AppearanceDarkText as SoftLoveDarkText
import com.example.ui.theme.AppearanceDeepPink as SoftLoveDeepPink
import com.example.ui.theme.AppearanceLightPink as SoftLoveLightPink
import com.example.ui.theme.AppearanceSecondaryText as SoftLoveSecondaryText
import kotlinx.coroutines.launch

private data class GameCatalogItem(
    val type: String,
    val title: String,
    val description: String,
    val icon: ImageVector
)

private val gameCatalog = listOf(
    GameCatalogItem("tic_tac_toe", "Tic-Tac-Toe", "Classic 3x3 showdown — first to 3 in a row wins!", Icons.Filled.GridOn),
    GameCatalogItem("ludo", "Ludo", "Roll the dice to race to 20! Land on your friend to send them back.", Icons.Filled.Casino),
    GameCatalogItem("rock_paper_scissors", "Rock Paper Scissors", "Pick secretly! Both choices reveal together.", Icons.Filled.SportsEsports),
    GameCatalogItem("connect_four", "Connect Four", "Drop discs down 7 columns to align 4 in a row!", Icons.Filled.ViewColumn)
)

@Composable
fun GamesPickerScreen(
    chatId: String,
    friendUid: String,
    friendName: String,
    me: UserProfile,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onGameCreated: (String) -> Unit
) {
    BackHandler { onBack() }
    val scope = rememberCoroutineScope()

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
                Text("Play With $friendName", style = MaterialTheme.typography.headlineMedium, color = SoftLoveDarkText)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(gameCatalog, key = { it.type }) { item ->
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, SoftLoveBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SoftLoveLightPink),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(item.icon, contentDescription = item.title, tint = SoftLoveDeepPink, modifier = Modifier.size(26.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleLarge, color = SoftLoveDarkText)
                                Text(item.description, style = MaterialTheme.typography.bodySmall, color = SoftLoveSecondaryText)
                            }
                        }
                        PrimaryGradientButton(
                            text = "Play With Friend",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                scope.launch {
                                    val res = viewModel.gameRepo.createGameSession(
                                        chatId = chatId,
                                        gameType = item.type,
                                        myName = me.fullName,
                                        friendUid = friendUid,
                                        friendName = friendName
                                    )
                                    res.onSuccess { sessionId ->
                                        viewModel.chatRepo.sendMessage(
                                            chatId = chatId,
                                            otherUid = friendUid,
                                            type = "game_invite",
                                            text = item.title,
                                            gameType = item.type,
                                            gameSessionId = sessionId,
                                            gameStatus = "invited"
                                        )
                                        onGameCreated(sessionId)
                                    }.onFailure {
                                        viewModel.showToast(it.localizedMessage ?: "Failed to invite friend.")
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiveGameScreen(
    sessionId: String,
    me: UserProfile,
    viewModel: MainViewModel,
    onExit: () -> Unit
) {
    BackHandler { onExit() }
    val scope = rememberCoroutineScope()
    val gameFlow = remember(sessionId) { viewModel.gameRepo.observeGame(sessionId) }
    val game by gameFlow.collectAsStateWithLifecycle(initialValue = null)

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
                IconButton(onClick = onExit) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Exit", tint = SoftLoveDarkText)
                }
                Text(
                    text = game?.let { gameCatalog.firstOrNull { c -> c.type == it.gameType }?.title } ?: "Multiplayer Game",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SoftLoveDarkText
                )
            }
        }

        val current = game
        if (current == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Loading live session...", color = SoftLoveSecondaryText)
            }
            return@Column
        }

        val p0 = current.playerUids.getOrNull(0).orEmpty()
        val p1 = current.playerUids.getOrNull(1).orEmpty()
        val name0 = current.playerNames[p0] ?: "Player 1"
        val name1 = current.playerNames[p1] ?: "Player 2"
        val myTurn = current.currentTurnUid == me.userId && current.status == "active"

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Scoreboard
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                border = BorderStroke(1.dp, SoftLoveBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(name0, style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
                        Text("${current.scores[p0] ?: 0L}", style = MaterialTheme.typography.headlineMedium, color = SoftLoveDeepPink)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Round ${current.round}", style = MaterialTheme.typography.labelSmall, color = SoftLoveSecondaryText)
                        Text("vs", style = MaterialTheme.typography.bodyMedium, color = SoftLoveSecondaryText)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(name1, style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
                        Text("${current.scores[p1] ?: 0L}", style = MaterialTheme.typography.headlineMedium, color = SoftLoveDeepPink)
                    }
                }
            }

            // Status Banner
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (myTurn) SoftLoveLightPink else Color.White,
                border = BorderStroke(1.dp, SoftLoveBorder)
            ) {
                val statusLabel = when {
                    current.status == "invited" -> "Waiting for friend to accept invite..."
                    current.status == "declined" -> "Game invite was declined"
                    current.status == "finished" && current.drawGame -> "It's a Draw!"
                    current.status == "finished" -> "Winner: ${current.playerNames[current.winnerUid] ?: "Player"}"
                    current.gameType == "rock_paper_scissors" -> "Both players pick secretly!"
                    myTurn -> "Your Turn!"
                    else -> "${current.playerNames[current.currentTurnUid] ?: "Friend"}'s Turn"
                }
                Text(
                    text = statusLabel,
                    fontWeight = FontWeight.Bold,
                    color = SoftLoveDeepPink,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }

            // Board by game type
            when (current.gameType) {
                "tic_tac_toe" -> TicTacToeBoard(current, myTurn) { idx ->
                    GameEngine.applyTicTacToeMove(current, me.userId, idx)?.let { out ->
                        scope.launch { viewModel.gameRepo.commitOutcome(current, out) }
                    }
                }
                "connect_four" -> ConnectFourBoard(current, myTurn) { col ->
                    GameEngine.applyConnectFourMove(current, me.userId, col)?.let { out ->
                        scope.launch { viewModel.gameRepo.commitOutcome(current, out) }
                    }
                }
                "rock_paper_scissors" -> RpsBoard(current, me.userId) { choice ->
                    GameEngine.applyRpsMove(current, me.userId, choice)?.let { out ->
                        scope.launch { viewModel.gameRepo.commitOutcome(current, out) }
                    }
                }
                "ludo" -> LudoExpressBoard(current, myTurn) {
                    GameEngine.applyLudoRoll(current, me.userId)?.let { out ->
                        scope.launch { viewModel.gameRepo.commitOutcome(current, out) }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (current.status == "finished") {
                    PrimaryGradientButton(
                        text = "Rematch",
                        modifier = Modifier.weight(1f),
                        onClick = { scope.launch { viewModel.gameRepo.requestRematch(current) } }
                    )
                }
                OutlinedButton(
                    onClick = onExit,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Exit", color = SoftLoveDarkText, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TicTacToeBoard(game: GameSession, myTurn: Boolean, onCellClick: (Int) -> Unit) {
    val cells = game.boardState.padEnd(9, '-')
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth(0.86f)) {
        for (r in 0..2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                for (c in 0..2) {
                    val idx = r * 3 + c
                    val ch = cells[idx]
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clickable(enabled = myTurn && ch == '-') { onCellClick(idx) },
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        border = BorderStroke(1.5.dp, SoftLoveBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (ch == '-') "" else ch.toString(),
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (ch == 'X') SoftLoveDeepPink else Color(0xFF6A5ACD)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectFourBoard(game: GameSession, myTurn: Boolean, onDropColumn: (Int) -> Unit) {
    val board = game.boardState.padEnd(GameEngine.C4_ROWS * GameEngine.C4_COLS, '-')
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFFFFD6E4),
        border = BorderStroke(1.5.dp, SoftLoveDeepPink),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (r in 0 until GameEngine.C4_ROWS) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in 0 until GameEngine.C4_COLS) {
                        val ch = board[r * GameEngine.C4_COLS + c]
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(
                                    when (ch) {
                                        'R' -> SoftLoveDeepPink
                                        'Y' -> Color(0xFFFFB703)
                                        else -> Color.White
                                    }
                                )
                                .border(1.dp, SoftLoveBorder, CircleShape)
                                .clickable(enabled = myTurn) { onDropColumn(c) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RpsBoard(game: GameSession, myUid: String, onPick: (String) -> Unit) {
    val p0 = game.playerUids.getOrNull(0).orEmpty()
    val parts = game.boardState.split(":").let { if (it.size == 2) it else listOf("?", "?") }
    val myIdx = if (myUid == p0) 0 else 1
    val oppIdx = 1 - myIdx
    val myPick = parts[myIdx]
    val oppPick = parts[oppIdx]
    val reveal = game.status == "finished"

    fun label(code: String) = when (code) {
        "R" -> "🪨 Rock"
        "P" -> "📄 Paper"
        "S" -> "✂️ Scissors"
        else -> "Waiting..."
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Surface(shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, SoftLoveBorder)) {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("You", style = MaterialTheme.typography.labelSmall, color = SoftLoveSecondaryText)
                    Text(label(myPick), style = MaterialTheme.typography.titleMedium, color = SoftLoveDarkText)
                }
            }
            Surface(shape = RoundedCornerShape(16.dp), color = Color.White, border = BorderStroke(1.dp, SoftLoveBorder)) {
                Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Friend", style = MaterialTheme.typography.labelSmall, color = SoftLoveSecondaryText)
                    Text(
                        if (reveal) label(oppPick) else if (oppPick == "?") "Thinking..." else "Ready!",
                        style = MaterialTheme.typography.titleMedium,
                        color = SoftLoveDarkText
                    )
                }
            }
        }
        if (game.status == "active" && myPick == "?") {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("R" to "Rock", "P" to "Paper", "S" to "Scissors").forEach { (code, text) ->
                    Button(
                        onClick = { onPick(code) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SoftLoveDeepPink),
                        modifier = Modifier.weight(1f)
                    ) { Text(text) }
                }
            }
        }
    }
}

@Composable
private fun LudoExpressBoard(game: GameSession, myTurn: Boolean, onRoll: () -> Unit) {
    val p0 = game.playerUids.getOrNull(0).orEmpty()
    val p1 = game.playerUids.getOrNull(1).orEmpty()
    val pos = game.boardState.split(":").map { it.toIntOrNull() ?: 0 }.let { if (it.size == 2) it else listOf(0, 0) }
    val name0 = game.playerNames[p0] ?: "Player 1"
    val name1 = game.playerNames[p1] ?: "Player 2"

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.White,
        border = BorderStroke(1.dp, SoftLoveBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text("$name0 (${pos[0]}/${GameEngine.LUDO_FINISH})", style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
                LinearProgressIndicator(
                    progress = { (pos[0].toFloat() / GameEngine.LUDO_FINISH).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(8.dp)),
                    color = SoftLoveDeepPink,
                    trackColor = SoftLoveLightPink
                )
            }
            Column {
                Text("$name1 (${pos[1]}/${GameEngine.LUDO_FINISH})", style = MaterialTheme.typography.titleSmall, color = SoftLoveDarkText)
                LinearProgressIndicator(
                    progress = { (pos[1].toFloat() / GameEngine.LUDO_FINISH).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(8.dp)),
                    color = Color(0xFF6A5ACD),
                    trackColor = Color(0xFFE7E2FF)
                )
            }
            if (game.lastDice > 0) {
                Text(
                    text = "Last roll: 🎲 ${game.lastDice}" + if (game.lastDice == 6L) " (Bonus turn!)" else "",
                    style = MaterialTheme.typography.titleMedium,
                    color = SoftLoveDeepPink
                )
            }
            PrimaryGradientButton(
                text = if (myTurn) "Roll Dice" else "Waiting for Friend...",
                enabled = myTurn,
                modifier = Modifier.fillMaxWidth(),
                onClick = onRoll
            )
        }
    }
}

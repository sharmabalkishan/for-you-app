package com.example.core

import com.example.data.model.GameSession
import kotlin.random.Random

object GameEngine {
    const val TTT_EMPTY = "---------"
    const val C4_ROWS = 6
    const val C4_COLS = 7
    const val C4_EMPTY = "------------------------------------------" // 42 dashes
    const val LUDO_FINISH = 20

    data class MoveOutcome(
        val boardState: String,
        val status: String,
        val nextTurnUid: String,
        val winnerUid: String? = null,
        val drawGame: Boolean = false,
        val lastDice: Int? = null,
        val updatedScores: Map<String, Long>
    )

    fun initialBoard(gameType: String): String = when (gameType) {
        "tic_tac_toe" -> TTT_EMPTY
        "connect_four" -> C4_EMPTY
        "rock_paper_scissors" -> "?:?"
        "ludo" -> "0:0"
        else -> ""
    }

    fun applyTicTacToeMove(game: GameSession, playerUid: String, cellIndex: Int): MoveOutcome? {
        if (game.status != "active" || game.currentTurnUid != playerUid) return null
        if (cellIndex !in 0..8) return null
        val board = game.boardState.padEnd(9, '-').toCharArray()
        if (board[cellIndex] != '-') return null

        val p0 = game.playerUids.getOrNull(0) ?: return null
        val p1 = game.playerUids.getOrNull(1) ?: return null
        val mark = if (playerUid == p0) 'X' else 'O'
        board[cellIndex] = mark
        val newBoard = String(board)

        val winLines = listOf(
            listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
            listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
            listOf(0, 4, 8), listOf(2, 4, 6)
        )
        val won = winLines.any { (a, b, c) ->
            board[a] == mark && board[b] == mark && board[c] == mark
        }
        val draw = !won && board.none { it == '-' }
        val other = if (playerUid == p0) p1 else p0
        val scores = game.scores.toMutableMap()
        if (won) scores[playerUid] = (scores[playerUid] ?: 0L) + 1L

        return MoveOutcome(
            boardState = newBoard,
            status = if (won || draw) "finished" else "active",
            nextTurnUid = if (won || draw) playerUid else other,
            winnerUid = if (won) playerUid else null,
            drawGame = draw,
            updatedScores = scores
        )
    }

    fun applyConnectFourMove(game: GameSession, playerUid: String, col: Int): MoveOutcome? {
        if (game.status != "active" || game.currentTurnUid != playerUid) return null
        if (col !in 0 until C4_COLS) return null
        val board = game.boardState.padEnd(C4_ROWS * C4_COLS, '-').toCharArray()
        val p0 = game.playerUids.getOrNull(0) ?: return null
        val p1 = game.playerUids.getOrNull(1) ?: return null
        val mark = if (playerUid == p0) 'R' else 'Y'

        var landedRow = -1
        for (r in C4_ROWS - 1 downTo 0) {
            if (board[r * C4_COLS + col] == '-') {
                board[r * C4_COLS + col] = mark
                landedRow = r
                break
            }
        }
        if (landedRow == -1) return null

        val won = checkConnectFourWin(board, landedRow, col, mark)
        val draw = !won && board.none { it == '-' }
        val other = if (playerUid == p0) p1 else p0
        val scores = game.scores.toMutableMap()
        if (won) scores[playerUid] = (scores[playerUid] ?: 0L) + 1L

        return MoveOutcome(
            boardState = String(board),
            status = if (won || draw) "finished" else "active",
            nextTurnUid = if (won || draw) playerUid else other,
            winnerUid = if (won) playerUid else null,
            drawGame = draw,
            updatedScores = scores
        )
    }

    private fun checkConnectFourWin(board: CharArray, row: Int, col: Int, mark: Char): Boolean {
        val dirs = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
        for ((dr, dc) in dirs) {
            var count = 1
            for (step in listOf(-1, 1)) {
                var r = row + dr * step
                var c = col + dc * step
                while (r in 0 until C4_ROWS && c in 0 until C4_COLS && board[r * C4_COLS + c] == mark) {
                    count++
                    r += dr * step
                    c += dc * step
                }
            }
            if (count >= 4) return true
        }
        return false
    }

    fun applyRpsMove(game: GameSession, playerUid: String, choice: String): MoveOutcome? {
        if (game.status != "active") return null
        if (choice !in listOf("R", "P", "S")) return null
        val p0 = game.playerUids.getOrNull(0) ?: return null
        val p1 = game.playerUids.getOrNull(1) ?: return null
        val parts = game.boardState.split(":").let {
            if (it.size == 2) it.toMutableList() else mutableListOf("?", "?")
        }
        val idx = if (playerUid == p0) 0 else if (playerUid == p1) 1 else return null
        if (parts[idx] != "?") return null // Already chose this round
        parts[idx] = choice

        val other = if (idx == 0) p1 else p0
        val newBoard = "${parts[0]}:${parts[1]}"
        val scores = game.scores.toMutableMap()

        if (parts[0] != "?" && parts[1] != "?") {
            val c0 = parts[0]
            val c1 = parts[1]
            val winner: String? = when {
                c0 == c1 -> null
                (c0 == "R" && c1 == "S") || (c0 == "P" && c1 == "R") || (c0 == "S" && c1 == "P") -> p0
                else -> p1
            }
            if (winner != null) {
                scores[winner] = (scores[winner] ?: 0L) + 1L
            }
            return MoveOutcome(
                boardState = newBoard,
                status = "finished",
                nextTurnUid = other,
                winnerUid = winner,
                drawGame = winner == null,
                updatedScores = scores
            )
        }
        return MoveOutcome(
            boardState = newBoard,
            status = "active",
            nextTurnUid = other,
            winnerUid = null,
            drawGame = false,
            updatedScores = scores
        )
    }

    fun applyLudoRoll(game: GameSession, playerUid: String): MoveOutcome? {
        if (game.status != "active" || game.currentTurnUid != playerUid) return null
        val p0 = game.playerUids.getOrNull(0) ?: return null
        val p1 = game.playerUids.getOrNull(1) ?: return null
        val idx = if (playerUid == p0) 0 else if (playerUid == p1) 1 else return null
        val oppIdx = 1 - idx
        val other = if (idx == 0) p1 else p0

        val pos = game.boardState.split(":").map { it.toIntOrNull() ?: 0 }.let {
            if (it.size == 2) it.toMutableList() else mutableListOf(0, 0)
        }
        val dice = Random.nextInt(1, 7)
        val candidate = pos[idx] + dice
        if (candidate <= LUDO_FINISH) {
            pos[idx] = candidate
            // Landing on opponent sends them back to start (classic Ludo capture!)
            if (pos[idx] in 1 until LUDO_FINISH && pos[idx] == pos[oppIdx]) {
                pos[oppIdx] = 0
            }
        }
        val won = pos[idx] == LUDO_FINISH
        val scores = game.scores.toMutableMap()
        if (won) scores[playerUid] = (scores[playerUid] ?: 0L) + 1L
        // Rolling a 6 gives an extra turn!
        val nextTurn = if (won || dice == 6) playerUid else other

        return MoveOutcome(
            boardState = "${pos[0]}:${pos[1]}",
            status = if (won) "finished" else "active",
            nextTurnUid = nextTurn,
            winnerUid = if (won) playerUid else null,
            drawGame = false,
            lastDice = dice,
            updatedScores = scores
        )
    }
}

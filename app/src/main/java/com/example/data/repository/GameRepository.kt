package com.example.data.repository

import com.example.core.GameEngine
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.GameSession
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in to play.")

    fun observeGame(sessionId: String): Flow<GameSession?> =
        db.collection("games").document(sessionId)
            .snapshots()
            .map { snap ->
                snap.toObject(GameSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }

    suspend fun createGameSession(
        chatId: String,
        gameType: String,
        myName: String,
        friendUid: String,
        friendName: String
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val ref = db.collection("games").document()
            val payload = mapOf(
                "chatId" to chatId,
                "gameType" to gameType,
                "playerUids" to listOf(uid, friendUid),
                "playerNames" to mapOf(uid to myName.take(60), friendUid to friendName.take(60)),
                "status" to "invited",
                "currentTurnUid" to uid,
                "drawGame" to false,
                "boardState" to GameEngine.initialBoard(gameType),
                "scores" to mapOf(uid to 0L, friendUid to 0L),
                "round" to 1L,
                "movesCount" to 0L,
                "lastDice" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "games")
            Result.failure(e)
        }
    }

    suspend fun respondToInvite(sessionId: String, accept: Boolean): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("games").document(sessionId).update(
                mapOf(
                    "status" to if (accept) "active" else "declined",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "games/$sessionId")
            Result.failure(e)
        }
    }

    suspend fun commitOutcome(game: GameSession, outcome: GameEngine.MoveOutcome): Result<Unit> {
        try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val updates = mutableMapOf<String, Any>(
                "boardState" to outcome.boardState,
                "status" to outcome.status,
                "currentTurnUid" to outcome.nextTurnUid,
                "drawGame" to outcome.drawGame,
                "scores" to outcome.updatedScores,
                "movesCount" to (game.movesCount + 1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (outcome.winnerUid != null) updates["winnerUid"] = outcome.winnerUid
            if (outcome.lastDice != null) updates["lastDice"] = outcome.lastDice.toLong()
            db.collection("games").document(game.id).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "games/${game.id}")
            Result.failure(e)
        }
    }

    suspend fun requestRematch(game: GameSession): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            db.collection("games").document(game.id).update(
                mapOf(
                    "boardState" to GameEngine.initialBoard(game.gameType),
                    "status" to "active",
                    "currentTurnUid" to uid,
                    "winnerUid" to "",
                    "drawGame" to false,
                    "round" to (game.round + 1L),
                    "movesCount" to 0L,
                    "lastDice" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "games/${game.id}")
            Result.failure(e)
        }
    }
}

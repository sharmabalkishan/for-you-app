package com.example.core

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException

enum class OperationType(val value: String) {
    CREATE("create"), UPDATE("update"), DELETE("delete"), LIST("list"), GET("get"), WRITE("write")
}

/** Never put a user's UID, email, document IDs, tokens or the raw exception in diagnostic logs. */
internal fun sanitizedFirestoreCollection(path: String?): String {
    val collection = path?.trim()?.substringBefore('/')
    return when (collection) {
    "users", "directory", "profileHandles", "chats", "posts", "stories", "storiesV2", "friendRequests",
    "friendships", "notifications", "reports", "games", "inboxNotes", "profilePins" -> collection ?: "other"
        else -> "other"
    }
}

fun firestoreFailureMessage(code: FirebaseFirestoreException.Code?, fallback: String): String = when (code) {
    FirebaseFirestoreException.Code.PERMISSION_DENIED -> "This action isn't allowed right now. Try again after the app or service is updated."
    FirebaseFirestoreException.Code.UNAUTHENTICATED -> "Your sign-in needs attention. Please reopen the app and try again."
    FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> "Connection interrupted. Please retry."
    FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> "The service has reached a temporary limit. Please try later."
    FirebaseFirestoreException.Code.FAILED_PRECONDITION -> "This feature isn't ready yet. Please update the app or try again later."
    else -> fallback
}

private fun Throwable.firestoreCode(): FirebaseFirestoreException.Code? = generateSequence(this) { it.cause }
    .filterIsInstance<FirebaseFirestoreException>().firstOrNull()?.code

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    if (exception is CancellationException) throw exception
    val code = exception.firestoreCode()
    // The top-level collection, enum operation and public error code are sufficient for troubleshooting.
    Log.w("FirestoreError", "operation=${operationType.value} collection=${sanitizedFirestoreCollection(path)} code=${code?.name ?: "OTHER"}")
    return firestoreFailureMessage(code, "Couldn't complete this action. Please retry.")
}

fun Throwable.unwrapFirestoreMessage(fallback: String): String = firestoreFailureMessage(firestoreCode(), fallback)

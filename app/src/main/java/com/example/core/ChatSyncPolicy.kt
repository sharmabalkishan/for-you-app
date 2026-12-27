package com.example.core

import com.google.firebase.firestore.FirebaseFirestoreException

/** Separate optional inbox settings from authoritative chat access, without exposing SDK details. */
object ChatSyncPolicy {
    fun code(error: Throwable): FirebaseFirestoreException.Code? =
        generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()?.code

    fun accessDenied(error: Throwable): Boolean = when (code(error)) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED,
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> true
        else -> false
    }

    fun failure(error: Throwable, subject: String): String = when (code(error)) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "$subject access denied. Try again later."
        FirebaseFirestoreException.Code.UNAUTHENTICATED -> "Your session expired. Sign in again."
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> "$subject unavailable. Check your connection."
        else -> "Could not sync $subject. Retry."
    }

    fun preferenceFailure(error: Throwable): String = when (code(error)) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
            "Inbox settings are unavailable. Messages can still sync."
        else -> failure(error, "inbox settings")
    }
}

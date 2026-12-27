package com.example.core

import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.*
import org.junit.Test

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Firebase's error-code implementation uses Android SparseArray at initialization.
@RunWith(RobolectricTestRunner::class)
class ChatSyncPolicyTest {
    private fun error(code: FirebaseFirestoreException.Code) =
        IllegalStateException("wrapper", FirebaseFirestoreException("private SDK detail", code))

    @Test fun optionalSettingsDenialDoesNotClaimConnectionFailure() {
        val denied = error(FirebaseFirestoreException.Code.PERMISSION_DENIED)
        assertTrue(ChatSyncPolicy.preferenceFailure(denied).contains("Messages can still sync"))
        assertFalse(ChatSyncPolicy.preferenceFailure(denied).contains("connection"))
        assertTrue(ChatSyncPolicy.failure(denied, "Messages").contains("access denied"))
        assertTrue(ChatSyncPolicy.accessDenied(denied))
    }

    @Test fun unavailableRetainsCacheAndAuthenticationDoesNot() {
        val unavailable = error(FirebaseFirestoreException.Code.UNAVAILABLE)
        assertFalse(ChatSyncPolicy.accessDenied(unavailable))
        assertTrue(ChatSyncPolicy.failure(unavailable, "Messages").contains("connection"))
        val auth = error(FirebaseFirestoreException.Code.UNAUTHENTICATED)
        assertTrue(ChatSyncPolicy.accessDenied(auth))
        assertTrue(ChatSyncPolicy.failure(auth, "Messages").contains("Sign in"))
    }

    @Test fun sdkDetailsAreNotExposed() {
        assertFalse(ChatSyncPolicy.failure(error(FirebaseFirestoreException.Code.INTERNAL), "Messages")
            .contains("private SDK detail"))
    }
}

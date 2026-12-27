package com.example.core

import com.google.firebase.firestore.FirebaseFirestoreException.Code
import org.junit.Assert.*
import org.junit.Test

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Firebase's error-code implementation uses Android SparseArray at initialization.
@RunWith(RobolectricTestRunner::class)
class FirestoreErrorPrivacyTest {
    @Test fun permissionIsNotMisreportedAsNetworkFailure() {
        val message = firestoreFailureMessage(Code.PERMISSION_DENIED, "Connection")
        assertTrue(message.contains("isn't allowed"))
        assertFalse(message.contains("Connection"))
        assertTrue(firestoreFailureMessage(Code.UNAVAILABLE, "Error").contains("Connection"))
    }
    @Test fun collectionDiagnosticsDoNotIncludeDocumentIdsOrEmail() {
        assertEquals("users", sanitizedFirestoreCollection("users/private-uid/inboxPreferences/chat-id"))
        assertEquals("chats", sanitizedFirestoreCollection("chats/private-chat/messages/private-message"))
        assertEquals("other", sanitizedFirestoreCollection("alice@example.com"))
        assertEquals("other", sanitizedFirestoreCollection(null))
    }
}

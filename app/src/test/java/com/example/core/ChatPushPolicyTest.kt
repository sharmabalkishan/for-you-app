package com.example.core

import com.example.data.model.pairDocId
import org.junit.Assert.*
import org.junit.Test

class ChatPushPolicyTest {
    @Test fun explicitRecipientAndLegacyFallback() {
        val chat=pairDocId("alice","bob")
        assertTrue(ChatPushPolicy.acceptsRecipient("alice","bob",chat,"alice","msg1"))
        assertFalse(ChatPushPolicy.acceptsRecipient("alice","bob",chat,"charlie","msg1"))
        assertTrue(ChatPushPolicy.acceptsRecipient("alice","bob",chat,null,"msg1"))
        assertFalse(ChatPushPolicy.acceptsRecipient("charlie","bob",chat,null,"msg1"))
        assertFalse(ChatPushPolicy.acceptsRecipient("alice","alice",chat,"alice","msg1"))
        assertFalse(ChatPushPolicy.acceptsRecipient("alice","bob",chat,"alice","../bad"))
    }
    @Test fun retryAndDedupBoundaries() {
        val key=ChatPushPolicy.key("alice","chat","message")
        assertEquals(key,ChatPushPolicy.key("alice","chat","message"))
        assertNotEquals(key,ChatPushPolicy.key("bob","chat","message"))
        assertTrue(ChatPushPolicy.retryable(429))
        assertTrue(ChatPushPolicy.retryable(503))
        assertFalse(ChatPushPolicy.retryable(403))
        assertTrue(ChatPushPolicy.canRetry(0,100L,200L))
        assertFalse(ChatPushPolicy.canRetry(5,100L,200L))
        assertFalse(ChatPushPolicy.canRetry(0,100L,100L+ChatPushPolicy.MAX_AGE_MS))
    }
}

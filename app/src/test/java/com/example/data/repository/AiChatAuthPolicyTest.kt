package com.example.data.repository

import org.junit.Assert.*
import org.junit.Test

class AiChatAuthPolicyTest {
    @Test fun distinguishesTokenFailureFromServiceRejection() {
        assertEquals("AC-TOKEN", AiChatAuthPolicy.category(AiChatAttestationException(Exception("network unavailable"))))
        assertEquals("AI-403", AiChatAuthPolicy.category(Exception("403 PERMISSION_DENIED")))
        assertEquals("AI-403", AiChatAuthPolicy.category(Exception("outer", Exception("invalid App Check token"))))
        assertEquals("AI-OTHER", AiChatAuthPolicy.category(Exception("network disconnected")))
    }

    @Test fun quotaFailuresDoNotTriggerAuthenticationRetry() {
        assertTrue(AiChatAuthPolicy.isRateLimited(Exception("HTTP 429 RESOURCE_EXHAUSTED")))
        assertEquals("AI-429", AiChatAuthPolicy.category(AiChatAttestationException(Exception("Too many attempts"))))
        assertFalse(AiChatAuthPolicy.isRateLimited(Exception("403 PERMISSION_DENIED")))
    }
}

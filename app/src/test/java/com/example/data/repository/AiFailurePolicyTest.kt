package com.example.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiFailurePolicyTest {
    @Test fun retryIsLimitedToRecoverableAuthentication() {
        val app = AiFailurePolicy.classify(Exception("403: Invalid App Check token"))
        assertEquals(AiFailureKind.APP_CHECK, app)
        assertTrue(app.canRefreshAuth)
        assertTrue(AiFailurePolicy.classify(Exception("403 PERMISSION_DENIED")).canRefreshAuth)
        listOf("API_KEY_SERVICE_BLOCKED", "billing required", "429 quota exceeded", "SERVICE_DISABLED", "service agent missing").forEach {
            assertFalse(AiFailurePolicy.classify(Exception(it)).canRefreshAuth)
        }
    }
    @Test fun keyAndPlanFailuresDoNotMasqueradeAsDeviceAuth() {
        assertEquals(AiFailureKind.API_KEY, AiFailurePolicy.classify(Exception("403", Exception("API_KEY_ANDROID_APP_BLOCKED"))))
        assertEquals(AiFailureKind.BILLING, AiFailurePolicy.classify(Exception("403 billing required")))
        assertEquals(AiFailureKind.APP_CHECK, AiFailurePolicy.classify(Exception("Firebase AI Logic has been deactivated")))
        assertEquals(AiFailureKind.QUOTA, AiFailurePolicy.classify(Exception("429")))
    }
    @Test fun limitedUseOnlyWhenReplayIsRequired() {
        assertTrue(AiFailurePolicy.requiresLimitedUse(Exception("Replay protection: limited-use token required")))
        assertFalse(AiFailurePolicy.requiresLimitedUse(Exception("403 invalid app check token")))
    }
    @Test fun safeLabelsDoNotRevealProviderErrorText() {
        assertEquals(AiFailureKind.APP_CHECK, AiFailurePolicy.classify(AiVerificationException()))
        val error = AiFailurePolicy.classify(Exception("403 raw test credential: example-token"))
        assertFalse(error.display.contains("example-token"))
        assertTrue(error.display.contains("AI-AUTH"))
    }
}

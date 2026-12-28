package com.example.core

import org.junit.Assert.*
import org.junit.Test

class StartupUpdatePolicyTest {
    @Test fun normalHomeChecksButCallsLinksAndOtherRoutesNeverBlock() {
        assertTrue(StartupUpdatePolicy.eligible(true, false, false, false, false))
        assertFalse(StartupUpdatePolicy.eligible(false, false, false, false, false))
        assertFalse(StartupUpdatePolicy.eligible(true, true, false, false, false))
        assertFalse(StartupUpdatePolicy.eligible(true, false, true, false, false))
        assertFalse(StartupUpdatePolicy.eligible(true, false, false, true, false))
        assertFalse(StartupUpdatePolicy.eligible(true, false, false, false, true))
    }

    @Test fun onlyResumedHomeRechecksWithBoundedFrequency() {
        assertTrue(StartupUpdatePolicy.shouldCheck(true, true, null, 0))
        assertFalse(StartupUpdatePolicy.shouldCheck(false, true, null, 0))
        assertFalse(StartupUpdatePolicy.shouldCheck(true, false, null, 0))
        assertFalse(StartupUpdatePolicy.shouldCheck(true, true, 1000, 60999))
        assertTrue(StartupUpdatePolicy.shouldCheck(true, true, 1000, 61000))
    }

    @Test fun offersOnlyNewerUndismissedRelease() {
        assertTrue(StartupUpdatePolicy.shouldOffer(true, 31, 32, null))
        assertFalse(StartupUpdatePolicy.shouldOffer(true, 32, 32, null))
        assertFalse(StartupUpdatePolicy.shouldOffer(true, 32, 29, null))
        assertFalse(StartupUpdatePolicy.shouldOffer(true, 31, null, null))
        assertFalse(StartupUpdatePolicy.shouldOffer(true, 31, 32, 32))
        assertTrue(StartupUpdatePolicy.shouldOffer(true, 31, 33, 32))
        assertFalse(StartupUpdatePolicy.shouldOffer(false, 31, 32, null))
    }
}

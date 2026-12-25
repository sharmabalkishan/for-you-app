package com.example

import com.example.core.setAndVerifyMicrophoneEnabled
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class MicrophoneTrackStateTest {
    @Test fun alreadyEnabledMicrophoneIsNotUnavailable() {
        var setterCalls = 0
        assertTrue(setAndVerifyMicrophoneEnabled(true, { setterCalls++; false }, { true }))
        assertEquals(0, setterCalls)
    }

    @Test fun disabledMicrophoneCanBeEnabled() {
        var actual = false
        assertTrue(setAndVerifyMicrophoneEnabled(true, { actual = it; true }, { actual }))
        assertTrue(actual)
    }

    @Test fun muteDisablesMicrophoneAndIsIdempotent() {
        var actual = true
        val set: (Boolean) -> Boolean = { val changed = actual != it; actual = it; changed }
        assertTrue(setAndVerifyMicrophoneEnabled(false, set, { actual }))
        assertTrue(setAndVerifyMicrophoneEnabled(false, set, { actual }))
        assertFalse(actual)
    }

    @Test fun actualStateFailureIsDetected() {
        assertFalse(setAndVerifyMicrophoneEnabled(true, { false }, { false }))
        assertFalse(setAndVerifyMicrophoneEnabled(false, { true }, { true }))
    }
}

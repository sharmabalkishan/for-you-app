package com.example.core

/**
 * The WebRTC setter reports a state change, not the resulting enabled state.
 * Accept an idempotent operation and verify the actual microphone track state.
 */
internal fun setAndVerifyMicrophoneEnabled(
    enabled: Boolean,
    setEnabled: (Boolean) -> Boolean,
    readEnabled: () -> Boolean
): Boolean {
    if (readEnabled() != enabled) setEnabled(enabled)
    return readEnabled() == enabled
}

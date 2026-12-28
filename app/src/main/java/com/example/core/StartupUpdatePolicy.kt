package com.example.core

/** Startup checks are non-blocking and must stay out of incoming calls and notification/deep-link routes. */
object StartupUpdatePolicy {
    const val RECHECK_INTERVAL_MS = 60_000L
    fun eligible(home: Boolean, overlayOpen: Boolean, deepLinkPending: Boolean,
                 incomingCall: Boolean, createPickerOpen: Boolean): Boolean =
        home && !overlayOpen && !deepLinkPending && !incomingCall && !createPickerOpen

    fun shouldCheck(eligible: Boolean, resumed: Boolean, lastCheckedAt: Long?, now: Long): Boolean =
        eligible && resumed && (lastCheckedAt == null || now - lastCheckedAt >= RECHECK_INTERVAL_MS)

    fun shouldOffer(eligible: Boolean, installed: Long, offered: Long?, dismissed: Long?): Boolean =
        eligible && offered != null && offered > installed && offered != dismissed
}

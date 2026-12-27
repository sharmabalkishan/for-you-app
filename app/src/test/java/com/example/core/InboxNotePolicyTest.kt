package com.example.core

import com.example.data.model.InboxNote
import com.example.data.model.InboxNotePolicy
import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test

class InboxNotePolicyTest {
    @Test fun noteFieldsMatchServerValidation() {
        val draft = InboxNotePolicy.draft(" x ".repeat(100), " title ", " artist ", "friends")
        assertEquals(60, draft.text.length)
        assertEquals("title", draft.track)
        assertEquals("artist", draft.artist)
        assertThrows(IllegalArgumentException::class.java) {
            InboxNotePolicy.draft("", "", "", "friends")
        }
        assertThrows(IllegalArgumentException::class.java) {
            InboxNotePolicy.draft("Hello", "", "", "public")
        }
    }

    @Test fun expiryIsExactlyTwentyFourHoursAndDraftIsPrivate() {
        val created = Timestamp(100, 25)
        val expiry = InboxNotePolicy.expiry(created)
        assertEquals(Timestamp(86500, 25), expiry)
        assertTrue(InboxNotePolicy.canResume(created, Timestamp(86500, 24)))
        assertFalse(InboxNotePolicy.canResume(created, expiry))
        val draft = InboxNote(state="draft", createdAt=created, expiresAt=expiry)
        assertFalse(draft.active(100_000))
        assertTrue(draft.copy(state="active").active(100_000))
        assertFalse(draft.copy(state="active").active(86_500_001))
    }

    @Test fun privateDraftCanBePublishedForTenMinutesButPublicNoteLastsTwentyFourHours() {
        val created = Timestamp(100, 25)
        assertTrue(InboxNotePolicy.canResumePrivateDraft(created, Timestamp(700, 24)))
        assertFalse(InboxNotePolicy.canResumePrivateDraft(created, Timestamp(700, 25)))
        assertFalse(InboxNotePolicy.canResumePrivateDraft(null, created))
        assertTrue(InboxNotePolicy.canResume(created, Timestamp(700, 25)))
        assertEquals(Timestamp(86500, 25), InboxNotePolicy.expiry(created))
    }
}

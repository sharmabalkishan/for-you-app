package com.example.data.model

import com.google.firebase.Timestamp
import org.junit.Assert.*
import org.junit.Test

class InboxNotePolicyTest {
    private val note=InboxNote(id="peer",text="Hello",state="active",createdAt=Timestamp(1,0),expiresAt=Timestamp(100,0))
    @Test fun cacheAndFailureCannotExposeNote(){
        assertNull(InboxNotePolicy.read(false,note).visible(2_000))
        assertFalse(InboxNotePolicy.read(false,null).confirmed)
        assertNull(NoteRead(NoteReadStatus.FAILED,note).visible(2_000))
        assertTrue(InboxNotePolicy.read(true,null).confirmed)
        assertEquals(note,InboxNotePolicy.read(true,note).visible(2_000))
        assertNull(InboxNotePolicy.read(true,note).visible(100_000))
    }
    @Test fun audienceAndBlocksAreRequired(){
        assertTrue(InboxNotePolicy.accessible(note,"viewer",setOf("peer"),emptySet(),emptySet(),2_000))
        assertFalse(InboxNotePolicy.accessible(note,"viewer",emptySet(),setOf("peer"),emptySet(),2_000))
        assertTrue(InboxNotePolicy.accessible(note.copy(audience="mutual_followers"),"viewer",emptySet(),setOf("peer"),emptySet(),2_000))
        assertFalse(InboxNotePolicy.accessible(note,"viewer",setOf("peer"),emptySet(),setOf("peer"),2_000))
    }
    @Test fun versionGuardRejectsOtherDeviceEditOrDraftActivation(){
        assertTrue(InboxNotePolicy.sameVersion(null,null))
        assertTrue(InboxNotePolicy.sameVersion(note,note))
        assertFalse(InboxNotePolicy.sameVersion(null,note))
        assertFalse(InboxNotePolicy.sameVersion(note,note.copy(createdAt=Timestamp(3,0))))
        assertFalse(InboxNotePolicy.sameVersion(note,note.copy(state="draft")))
        assertFalse(InboxNotePolicy.sameVersion(note.copy(createdAt=null),note.copy(createdAt=null)))
    }
}

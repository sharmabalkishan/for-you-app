package com.example.core

import org.junit.Assert.*
import org.junit.Test

class PhotoReelPolicyTest {
    @Test fun galleryRoutesPhotoAndVideoDifferently() {
        assertEquals("reel_photo", ReelEditPolicy.sourceType("image/jpeg"))
        assertEquals("reel_photo", ReelEditPolicy.sourceType("image/png"))
        assertEquals("video", ReelEditPolicy.sourceType("video/mp4"))
        assertNull(ReelEditPolicy.sourceType("audio/mp3"))
        assertNull(ReelEditPolicy.sourceType(null))
    }
    @Test fun stillStartsSilentWithFiveSecondsAndSupportsDurationBounds() {
        val initial=ReelEditPolicy.photoSettings()
        assertEquals(ReelAudioMode.MUTED, initial.audioMode)
        assertEquals(5000L, ReelEditPolicy.window(15_000L,initial.startMs,initial.lengthMs,initial.speed).outputMs)
        val short=ReelEditPolicy.photoEdits(initial.copy(startMs=500L,lengthMs=50L,speed=2f,audioMode=ReelAudioMode.ORIGINAL))
        assertEquals(0L,short.startMs)
        assertEquals(1f,short.speed,0f)
        assertEquals(1000L,short.lengthMs)
        assertEquals(ReelAudioMode.MUTED,short.audioMode)
        assertEquals(15_000L,ReelEditPolicy.photoDuration(20_000L))
    }
    @Test fun photoCanAddAuthorizedAudioAndExistingVisualEdits() {
        val edit=ReelEditPolicy.photoEdits(ReelEditPolicy.photoSettings().copy(
            lengthMs=7_000L,tone=3,text="Hello",fill=false,
            audioMode=ReelAudioMode.REPLACE,audioUri="content://audio"))
        assertEquals(3,edit.tone)
        assertEquals("Hello",edit.text)
        assertFalse(edit.fill)
        assertFalse(ReelEditPolicy.ready(15_000L,6_000L,edit))
        assertTrue(ReelEditPolicy.ready(15_000L,7_000L,edit))
    }
}

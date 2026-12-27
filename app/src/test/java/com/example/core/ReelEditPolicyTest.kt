package com.example.core

import org.junit.Assert.*
import org.junit.Test

class ReelEditPolicyTest {
    @Test fun speedBoundariesMatchRenderedDuration() {
        val slow=ReelEditPolicy.window(60_000,5_000,60_000,.5f)
        assertEquals(5_000L,slow.startMs);assertEquals(12_500L,slow.endMs);assertEquals(15_000L,slow.outputMs)
        val fast=ReelEditPolicy.window(90_000,10_000,60_000,2f)
        assertEquals(40_000L,fast.endMs);assertEquals(15_000L,fast.outputMs)
        assertEquals(14_999L,ReelEditPolicy.window(25_000,0,22_498,1.5f).outputMs)
    }
    @Test fun nearEndAndShortSource() {
        val result=ReelEditPolicy.window(500,99_000,0,1f)
        assertEquals(0L,result.startMs);assertEquals(500L,result.outputMs)
        val tail=ReelEditPolicy.window(50_000,99_999,12_000,2f)
        assertEquals(48_000L,tail.startMs);assertEquals(1_000L,tail.outputMs)
    }
    @Test fun replacementAudioMustCoverTheOutputAndClampsStart() {
        assertNull(ReelEditPolicy.audioWindow(8_000,0,10_000))
        assertEquals(10_000L to 20_000L,ReelEditPolicy.audioWindow(20_000,99_000,10_000))
        val edit=ReelEditSettings(audioMode=ReelAudioMode.REPLACE,audioUri="content://audio",speed=2f)
        assertFalse(ReelEditPolicy.ready(30_000,7_000,edit))
        assertTrue(ReelEditPolicy.ready(30_000,8_000,edit))
        assertTrue(ReelEditPolicy.ready(30_000,0,edit.copy(audioMode=ReelAudioMode.ORIGINAL)))
    }
    @Test fun gainAndSpeedGuard() {
        assertEquals(0f,ReelEditPolicy.gain(-1f),0f)
        assertEquals(1f,ReelEditPolicy.gain(2f),0f)
        assertFalse(ReelEditPolicy.supportedSpeed(Float.NaN))
    }
    @Test fun localSoundtrackPreviewUsesClippedOutputTimeline(){
        assertEquals(LocalAudioPreview("content://audio",10_000,20_000),ReelEditPolicy.localAudioPreview("content://audio",20_000,99_000,10_000))
        assertNull(ReelEditPolicy.localAudioPreview("https://example.com/audio",20_000,0,10_000))
        assertNull(ReelEditPolicy.localAudioPreview("content://short",900,0,1_000))
        assertEquals(6_000L,ReelEditPolicy.previewAudioPosition(3_000,.5f,10_000))
        assertEquals(4_000L,ReelEditPolicy.previewAudioPosition(8_000,2f,10_000))
        assertEquals(9_999L,ReelEditPolicy.previewAudioPosition(99_000,1f,10_000))
        assertEquals(0L,ReelEditPolicy.previewAudioPosition(-100,1f,10_000))
    }
}

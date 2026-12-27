package com.example.core

import org.junit.Assert.*
import org.junit.Test

class PostPhotoEditPolicyTest {
    @Test fun rotationCyclesAndResetIsOriginal() {
        val original = PostPhotoEdits()
        assertTrue(original.isOriginal)
        val warm = original.copy(tone = PostPhotoTone.WARM)
        assertEquals(90f, warm.rotateClockwise().rotationDegrees, 0f)
        assertEquals(PostPhotoTone.WARM, warm.rotateClockwise().tone)
        var edited = original
        repeat(4) { edited = edited.rotateClockwise() }
        assertEquals(original, edited)
        assertFalse(warm.isOriginal)
    }

    @Test fun filtersActuallyTransformChannelsAndPreserveAlpha() {
        val input = 0x7f786450
        assertEquals(input, PostPhotoTonePolicy.apply(input, PostPhotoTone.ORIGINAL))
        val warm = PostPhotoTonePolicy.apply(input, PostPhotoTone.WARM)
        val cool = PostPhotoTonePolicy.apply(input, PostPhotoTone.COOL)
        val fade = PostPhotoTonePolicy.apply(input, PostPhotoTone.FADE)
        val mono = PostPhotoTonePolicy.apply(input, PostPhotoTone.MONO)
        assertEquals(0x7f, warm ushr 24)
        assertEquals(0x7f, cool ushr 24)
        assertEquals(0x7f, fade ushr 24)
        assertEquals(0x7f, mono ushr 24)
        assertNotEquals(input, warm)
        assertNotEquals(input, cool)
        assertNotEquals(input, fade)
        assertEquals((mono ushr 16) and 255, mono and 255)
        assertEquals((mono ushr 8) and 255, mono and 255)
        assertTrue(((warm ushr 16) and 255) > ((cool ushr 16) and 255))
        assertTrue((cool and 255) > (warm and 255))
    }

    @Test fun extremeChannelsClampAndWholeImageUsesChosenTone() {
        assertEquals(0xffff_ff_e3.toInt(), PostPhotoTonePolicy.apply(-1, PostPhotoTone.WARM))
        val pixels = intArrayOf(0xff00ff00.toInt(), 0xff123456.toInt())
        val expected = pixels.map { PostPhotoTonePolicy.apply(it, PostPhotoTone.MONO) }.toIntArray()
        PostPhotoTonePolicy.applyInPlace(pixels, PostPhotoTone.MONO)
        assertArrayEquals(expected, pixels)
    }
}

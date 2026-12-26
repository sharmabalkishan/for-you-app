package com.example.core

import com.example.data.model.StoryInteractiveSticker
import com.example.data.model.StoryStickerResponse
import com.example.data.model.StoryStickerStats
import org.junit.Assert.*
import org.junit.Test

class StoryStickerPolicyTest {
    @Test fun validatesStickerAndSafeLink() {
        val poll=StoryInteractiveSticker("poll","Choose",listOf("Yes","No"))
        assertTrue(StoryStickerPolicy.valid(poll))
        assertFalse(StoryStickerPolicy.valid(poll.copy(options=listOf("Same","Same"))))
        assertFalse(StoryStickerPolicy.valid(poll.copy(kind="quiz",correctIndex=5)))
        assertEquals("https://example.com/a",StoryStickerPolicy.safeHttps("https://example.com/a"))
        assertNull(StoryStickerPolicy.safeHttps("javascript:alert(1)"))
        assertNull(StoryStickerPolicy.safeHttps("https://trusted.example@evil.example"))
        assertFalse(StoryStickerPolicy.valid(StoryInteractiveSticker("countdown","Event",endsAtMillis=999L),1000L))
    }
    @Test fun countsOnlyValidatedChoiceAndValidSlider() {
        val poll=StoryInteractiveSticker("poll","Choose",listOf("Yes","No"))
        val vote=StoryStickerResponse(kind="poll",optionIndex=1)
        assertTrue(StoryStickerPolicy.validResponse(poll,vote))
        assertFalse(StoryStickerPolicy.validResponse(poll,vote.copy(optionIndex=2)))
        val stats=StoryStickerPolicy.nextStats(StoryStickerStats(),vote)
        assertEquals(1L,stats.total)
        assertEquals(1L,stats.option1)
        assertEquals(100,StoryStickerPolicy.percentage(stats,1))
        val slider=StoryInteractiveSticker("slider","Rate")
        assertFalse(StoryStickerPolicy.validResponse(slider,StoryStickerResponse(kind="slider",sliderValue=101)))
        assertEquals(75L,StoryStickerPolicy.nextStats(StoryStickerStats(),StoryStickerResponse(kind="slider",sliderValue=75)).sliderSum)
    }
}

package com.example.core

import org.junit.Assert.*
import org.junit.Test

class StoryEditorPolicyTest {
    @Test fun cameraCaptureStartsOnCanvas() {
        assertEquals("",StoryEditorPolicy.initialPanel(false,true,false))
        assertEquals("text",StoryEditorPolicy.initialPanel(true,false,false))
        assertEquals("media",StoryEditorPolicy.initialPanel(false,false,false))
        assertEquals("",StoryEditorPolicy.initialPanel(false,false,true))
    }
    @Test fun trimOnlyAppliesToVideo() {
        assertFalse("trim" in StoryEditorPolicy.panels(false))
        assertTrue("trim" in StoryEditorPolicy.panels(true))
        assertFalse("sound" in StoryEditorPolicy.panels(false))
        assertTrue("sound" in StoryEditorPolicy.panels(true))
        assertEquals("",StoryEditorPolicy.toggle("draw","trim",false))
        assertEquals("trim",StoryEditorPolicy.toggle("draw","trim",true))
    }
    @Test fun toolReselectClosesAndOtherToolReplacesPanel() {
        assertEquals("",StoryEditorPolicy.toggle("text","text",false))
        assertEquals("privacy",StoryEditorPolicy.toggle("text","privacy",false))
        assertEquals("",StoryEditorPolicy.toggle("","unknown",true))
    }
    @Test fun previewAndExportShareBoundedTrim() {
        assertEquals(4_000L to 19_000L,StoryClipTrim.window(30_000,4_000,26_000))
        assertEquals(500L to 1_500L,StoryClipTrim.window(1_500,999_999,15_000))
    }
}

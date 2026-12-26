package com.example.ui.screens.stories
import org.junit.Assert.*
import org.junit.Test
class StoryCameraPolicyTest {
    @Test fun feedEdgeDoesNotStealVerticalOrCarouselSwipes(){
        assertEquals(StoryCameraGesture.OPEN_CAMERA,StoryCameraPolicy.feedSwipe(10f,100f,8f,32f,84f))
        assertEquals(StoryCameraGesture.NONE,StoryCameraPolicy.feedSwipe(60f,100f,8f,32f,84f))
        assertEquals(StoryCameraGesture.NONE,StoryCameraPolicy.feedSwipe(10f,100f,100f,32f,84f))
        assertEquals(StoryCameraGesture.NONE,StoryCameraPolicy.feedSwipe(10f,-100f,3f,32f,84f))
    }
    @Test fun cameraGesturesChooseOneAxis(){
        assertEquals(StoryCameraGesture.OPEN_GALLERY,StoryCameraPolicy.cameraSwipe(8f,-95f,82f))
        assertEquals(StoryCameraGesture.CLOSE_CAMERA,StoryCameraPolicy.cameraSwipe(-95f,4f,82f))
        assertEquals(StoryCameraGesture.NONE,StoryCameraPolicy.cameraSwipe(-95f,-95f,82f))
    }
    @Test fun modesClampAndLimitsAreBounded(){
        assertEquals(StoryCaptureMode.REELS,StoryCameraPolicy.nextMode(StoryCaptureMode.STORY,-50f))
        assertEquals(StoryCaptureMode.POST,StoryCameraPolicy.nextMode(StoryCaptureMode.POST,50f))
        assertEquals(StoryCaptureMode.LIVE,StoryCameraPolicy.nextMode(StoryCaptureMode.LIVE,-50f))
        assertEquals(15_000L,StoryCameraPolicy.MAX_CLIP_MS)
        assertEquals(1_000L,StoryCameraPolicy.LOOP_CAPTURE_MS)
        assertEquals(4,StoryCameraPolicy.gridCells(2,2))
    }
}

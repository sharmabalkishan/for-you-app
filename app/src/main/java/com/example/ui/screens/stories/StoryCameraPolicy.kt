package com.example.ui.screens.stories

import kotlin.math.abs

internal enum class StoryCaptureMode { POST, STORY, REELS, LIVE }
internal enum class StoryCaptureTool { CAMERA, LOOP, HANDS_FREE, GRID, FRONT_REAR }
internal enum class StoryFlash { OFF, AUTO, ON, TORCH }
internal enum class StoryCameraGesture { NONE, OPEN_CAMERA, CLOSE_CAMERA, OPEN_GALLERY }

internal object StoryCameraPolicy {
    const val MAX_CLIP_MS = 15_000L
    const val LOOP_CAPTURE_MS = 1_000L
    fun feedSwipe(startX: Float, dx: Float, dy: Float, edge: Float, threshold: Float): StoryCameraGesture =
        if (startX <= edge && dx >= threshold && dx > abs(dy) * 1.6f) StoryCameraGesture.OPEN_CAMERA else StoryCameraGesture.NONE
    fun cameraSwipe(dx: Float, dy: Float, threshold: Float): StoryCameraGesture = when {
        -dy >= threshold && -dy > abs(dx)*1.4f -> StoryCameraGesture.OPEN_GALLERY
        -dx >= threshold && -dx > abs(dy)*1.4f -> StoryCameraGesture.CLOSE_CAMERA
        else -> StoryCameraGesture.NONE
    }
    fun nextMode(mode: StoryCaptureMode, dx: Float): StoryCaptureMode =
        StoryCaptureMode.entries[(mode.ordinal + if(dx < 0) 1 else -1).coerceIn(0, StoryCaptureMode.entries.lastIndex)]
    /** Use the bound lens' actual limits rather than pretending every device has the same zoom. */
    fun zoomRatio(current:Float,factor:Float,min:Float,max:Float):Float {
        if(!current.isFinite()||!factor.isFinite()||factor<=0f||!min.isFinite()||!max.isFinite()||min<=0f||max<min)return current
        return (current*factor).coerceIn(min,max)
    }
    fun isFocusTap(dx:Float,dy:Float,elapsedMs:Long,slop:Float):Boolean =
        elapsedMs in 0L..350L && abs(dx)<=slop && abs(dy)<=slop
    fun gridCells(columns: Int, rows: Int): Int = columns*rows
}

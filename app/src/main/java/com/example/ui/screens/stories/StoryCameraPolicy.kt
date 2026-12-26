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
    fun gridCells(columns: Int, rows: Int): Int = columns*rows
}

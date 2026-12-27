package com.example.core

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PostPhotoEditorTest {
    @Test fun previewAndUploadBytesAreRotatedAndFiltered() = runBlocking {
        val source = Bitmap.createBitmap(48, 24, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(180, 80, 20))
        val original = try {
            val bytes = ByteArrayOutputStream()
            assertTrue(source.compress(Bitmap.CompressFormat.JPEG, 92, bytes))
            "data:image/jpeg;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
        } finally { source.recycle() }

        val edited = PostPhotoEditor.render(
            original,
            PostPhotoEdits(quarterTurns = 1, tone = PostPhotoTone.MONO)
        )
        assertNotEquals(original, edited)
        val bitmap = requireNotNull(MediaUtils.decodeDataUri(edited))
        try {
            assertEquals(24, bitmap.width)
            assertEquals(48, bitmap.height)
            val color = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
            // JPEG rounding may differ by one channel code.
            assertTrue(abs(Color.red(color) - Color.green(color)) <= 2)
            assertTrue(abs(Color.green(color) - Color.blue(color)) <= 2)
        } finally { bitmap.recycle() }
        assertEquals(original, PostPhotoEditor.render(original, PostPhotoEdits()))
        assertTrue(Base64.decode(edited.substringAfter(','), Base64.NO_WRAP).size <= 140_000)
    }
}

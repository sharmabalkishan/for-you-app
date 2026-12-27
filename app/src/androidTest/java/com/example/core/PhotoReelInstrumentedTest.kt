package com.example.core

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on a real encoder-equipped Android device. Uses only a synthetic test image. */
@RunWith(AndroidJUnit4::class)
class PhotoReelInstrumentedTest {
    @Test fun aJpegBecomesAnActualPortraitSilentMp4()= runBlocking {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val source=File.createTempFile("photo_reel_test_",".jpg",ctx.cacheDir)
        try {
            val bitmap=Bitmap.createBitmap(160,100,Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.RED)
            try { source.outputStream().use{assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,95,it))} }
            finally { bitmap.recycle() }
            val original=source.readBytes()
            val result=StoryMediaProcessor.photoReel(ctx,Uri.fromFile(source),
                ReelEditPolicy.photoSettings().copy(lengthMs=2_000L,tone=3),emptyList())
            try {
                assertEquals("video",result.type)
                assertTrue(result.media.length()>0)
                assertArrayEquals(original,source.readBytes())
                val r=MediaMetadataRetriever()
                try{
                    r.setDataSource(result.media.absolutePath)
                    val duration=r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                    assertTrue(duration in 1400L..2600L)
                    assertEquals("yes",r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO))
                    assertFalse("yes".equals(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO),true))
                    assertEquals(720,result.width)
                    assertEquals(1280,result.height)
                    val frame=r.getFrameAtTime(0)!!
                    try {
                        val rgb=frame.getPixel(frame.width/2,frame.height/2)
                        assertTrue(kotlin.math.abs(Color.red(rgb)-Color.blue(rgb))<15)
                    } finally{frame.recycle()}
                } finally {r.release()}
            } finally{result.clear()}
        } finally{source.delete()}
    }
}

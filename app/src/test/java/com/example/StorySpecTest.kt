package com.example

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.core.StoryMediaProcessor
import com.example.core.StoryOverlay
import com.example.data.model.StorySpec
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlinx.coroutines.runBlocking

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StorySpecTest {
    @Test fun safeAreaClampsCoordinates() {
        val leftTop=StorySpec.clampOverlay(-1f,-1f)
        val rightBottom=StorySpec.clampOverlay(2f,2f)
        assertEquals(.055f,leftTop.first,.0001f);assertEquals(.14f,leftTop.second,.0001f)
        assertEquals(.945f,rightBottom.first,.0001f);assertEquals(.82f,rightBottom.second,.0001f)
        assertEquals(86400000L,StorySpec.TTL_MILLIS)
    }
    @Test fun textStoryUsesExactVerticalJpegCanvas() = runBlocking {
        val ctx=ApplicationProvider.getApplicationContext<Context>()
        for(hd in listOf(false,true)){
            val story=StoryMediaProcessor.photo(ctx,null,false,listOf(StoryOverlay("Story")),Color.RED to Color.BLUE,1f,0f,0f,hd)
            try{
                val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                BitmapFactory.decodeFile(story.media.absolutePath,opts)
                assertEquals(if(hd)1080 else 720,opts.outWidth)
                assertEquals(if(hd)1920 else 1280,opts.outHeight)
                assertEquals(5,story.seconds)
                assertTrue(story.media.length() in 1..StorySpec.MAX_PHOTO_BYTES)
                val thumb=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                BitmapFactory.decodeFile(story.thumbnail.absolutePath,thumb)
                assertEquals(360,thumb.outWidth);assertEquals(640,thumb.outHeight)
            }finally{story.clear()}
        }
    }
}

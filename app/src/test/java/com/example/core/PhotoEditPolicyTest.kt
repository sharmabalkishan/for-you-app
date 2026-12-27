package com.example.core
import org.junit.Assert.assertEquals
import org.junit.Test
class PhotoEditPolicyTest {
    @Test fun cropPreservesAspectAndNeverExceedsInput(){
        assertEquals(720 to 480,PhotoEditPolicy.crop(720,480,0))
        assertEquals(480 to 480,PhotoEditPolicy.crop(720,480,1))
        assertEquals(384 to 480,PhotoEditPolicy.crop(720,480,2))
        assertEquals(720 to 405,PhotoEditPolicy.crop(720,480,3))
        assertEquals(1 to 1,PhotoEditPolicy.crop(1,1,3))
        assertEquals(270 to 480,PhotoEditPolicy.crop(720,480,4))
    }
    @Test fun boundsAndRotationAreStable(){
        val n=PhotoEditPolicy.normalized(PhotoEditSpec(-90,8,8,1f,3f,-2f))
        assertEquals(PhotoEditSpec(270,4,3,.35f,1.5f,0f),n)
    }
    @Test fun cropWindowUsesRealZoomAndPosition(){
        val base=PhotoEditSpec(ratio=1,cropZoom=2f)
        assertEquals(PhotoCropWindow(240,120,240,240),PhotoEditPolicy.cropWindow(720,480,base))
        assertEquals(PhotoCropWindow(0,240,240,240),PhotoEditPolicy.cropWindow(720,480,base.copy(cropX=-1f,cropY=1f)))
        assertEquals(PhotoCropWindow(480,0,240,240),PhotoEditPolicy.cropWindow(720,480,base.copy(cropX=1f,cropY=-1f)))
    }
    @Test fun boundedCropRemainsInsideEverySource(){
        for(w in listOf(1,19,720))for(h in listOf(1,37,480))for(r in PhotoEditPolicy.ratios.indices){
            val c=PhotoEditPolicy.cropWindow(w,h,PhotoEditSpec(ratio=r,cropZoom=9f,cropX=4f,cropY=-4f))
            org.junit.Assert.assertTrue(c.left>=0&&c.top>=0&&c.width>0&&c.height>0&&c.left+c.width<=w&&c.top+c.height<=h)
        }
        val s=PhotoEditPolicy.normalized(PhotoEditSpec(cropZoom=Float.NaN,cropX=Float.POSITIVE_INFINITY,temperature=9f))
        assertEquals(1f,s.cropZoom,.001f)
        assertEquals(0f,s.cropX,.001f)
        assertEquals(1f,s.temperature,.001f)
    }
}

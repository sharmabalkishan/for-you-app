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
    }
    @Test fun boundsAndRotationAreStable(){
        val n=PhotoEditPolicy.normalized(PhotoEditSpec(-90,8,8,1f,3f,-2f))
        assertEquals(PhotoEditSpec(270,3,3,.35f,1.5f,0f),n)
    }
}

package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Test

class MapLoadPolicyTest {
    @Test fun lateFinishCannotClearFailure(){
        val failed=MapLoadPolicy.failed(MapLoadStatus.LOADING)
        assertEquals(MapLoadStatus.FAILED,MapLoadPolicy.finished(failed))
        assertEquals(MapLoadStatus.FAILED,MapLoadPolicy.finished(MapLoadPolicy.timeout(MapLoadStatus.LOADING)))
    }
    @Test fun readyMapDoesNotTimeOut(){
        assertEquals(MapLoadStatus.READY,MapLoadPolicy.timeout(MapLoadPolicy.finished(MapLoadStatus.LOADING)))
    }
}

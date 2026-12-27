package com.example.core

/** A late WebView callback must not erase a failed/expired attempt. */
enum class MapLoadStatus { LOADING, READY, FAILED }
object MapLoadPolicy {
    const val TIMEOUT_MS=18_000L
    fun finished(status:MapLoadStatus)=if(status==MapLoadStatus.LOADING)MapLoadStatus.READY else status
    fun failed(status:MapLoadStatus)=if(status==MapLoadStatus.LOADING||status==MapLoadStatus.READY)MapLoadStatus.FAILED else status
    fun timeout(status:MapLoadStatus)=if(status==MapLoadStatus.LOADING)MapLoadStatus.FAILED else status
}

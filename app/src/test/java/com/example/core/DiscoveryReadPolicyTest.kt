package com.example.core

import com.example.data.model.DirectoryEntry
import com.example.data.model.Post
import org.junit.Assert.*
import org.junit.Test

class DiscoveryReadPolicyTest {
    private val people=DiscoveryRead.Confirmed(listOf(DirectoryEntry(userId="alice")))
    private val posts=DiscoveryRead.Confirmed(emptyList<Post>())
    private val ids=DiscoveryRead.Confirmed(emptySet<String>())

    @Test fun cachedAndPendingReadCannotDecodeOrBecomeEmptySuccess() {
        var decoded=false
        val cached=DiscoveryReadPolicy.snapshot(true,false){decoded=true; emptyList<String>()}
        val pending=DiscoveryReadPolicy.snapshot(false,true){decoded=true; emptyList<String>()}
        assertEquals(DiscoveryRead.Loading,cached)
        assertEquals(DiscoveryRead.Loading,pending)
        assertFalse(decoded)
        assertEquals(DiscoveryRead.Confirmed(emptyList<String>()),DiscoveryReadPolicy.snapshot(false,false){emptyList<String>()})
    }
    @Test fun allRequiredStreamsMustBeConfirmed() {
        assertEquals(DiscoveryRead.Loading,DiscoveryReadPolicy.catalog(people,posts,DiscoveryRead.Loading,ids))
        assertEquals(DiscoveryRead.Failed,DiscoveryReadPolicy.catalog(people,posts,ids,DiscoveryRead.Failed))
        assertTrue(DiscoveryReadPolicy.catalog(people,posts,ids,ids) is DiscoveryRead.Confirmed)
    }
    @Test fun publicCatalogRequiresAnUnambiguousKnownPublicAuthorAndCurrentPreferences() {
        fun post(id:String, author:String, audience:String="public")=Post(id=id,authorId=author,audience=audience,
            mediaType="video",mediaUrls=listOf("https://example.com/video"))
        val directory=listOf(DirectoryEntry(userId="alice"),DirectoryEntry(userId="locked",privateProfile=true),
            DirectoryEntry(userId="blocked"),DirectoryEntry(userId="ambiguous"),DirectoryEntry(userId="ambiguous",privateProfile=true))
        val values=listOf(post("ok","alice"),post("hidden","alice"),post("locked","locked"),
            post("unknown","unknown"),post("blocked","blocked"),post("ambiguous","ambiguous"),post("friends","alice","friends"),post("own","me"))
        assertEquals(listOf("ok"),DiscoveryReadPolicy.publicMedia(DiscoveryCatalog(directory,values,setOf("blocked"),setOf("hidden")),"me").map{it.id})
    }
}

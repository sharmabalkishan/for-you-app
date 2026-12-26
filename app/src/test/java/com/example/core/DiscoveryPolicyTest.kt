package com.example.core

import com.example.data.model.DirectoryEntry
import com.example.data.model.Post
import org.junit.Assert.*
import org.junit.Test

class DiscoveryPolicyTest {
    private fun post(id:String,author:String="other",audience:String="public",type:String="video",caption:String="",likes:Long=0)=
        Post(id=id,authorId=author,authorName="Example Name",authorUsername="example",audience=audience,mediaType=type,
            mediaUrls=if(type=="text")emptyList()else listOf("https://example.com/media"),caption=caption,likesCount=likes)
    @Test fun discoveryNeverIncludesPrivateHiddenBlockedCorruptOrOwnPosts(){
        val list=listOf(post("ok"),post("private",audience="private"),post("friends",audience="friends"),
            post("hidden"),post("blocked","blocked"),post("own","me"),post("privateAuthor","locked"),post("bad",type="text"))
        assertEquals(listOf("ok"),list.filter{DiscoveryPolicy.discoverable(it,"me",setOf("other"),setOf("hidden"),setOf("blocked"),setOf("locked"))}.map{it.id})
    }
    @Test fun followingIsNotAnAudienceAuthorization(){
        val list=listOf(post("public"),post("friends",audience="friends"),post("private",audience="private"),post("image",type="photo"),post("unknown","new"))
        assertEquals(listOf("public"),DiscoveryPolicy.clips(list,DiscoveryPolicy.ClipMode.FOLLOWING,"me",emptySet(),emptySet(),emptySet(),emptySet(),setOf("other")).map{it.id})
        assertEquals(listOf("public","friends"),DiscoveryPolicy.clips(list,DiscoveryPolicy.ClipMode.FOLLOWING,"me",setOf("other"),emptySet(),emptySet(),emptySet(),setOf("other")).map{it.id})
    }
    @Test fun unicodeTopicsAndSearch(){
        val first=post("first",caption="Morning #शायरी #Shayari #shayari")
        val second=post("second",caption="#शायरी #Music")
        assertTrue(DiscoveryPolicy.matches(first,"#शायरी @exam morning"))
        assertFalse(DiscoveryPolicy.matches(first,"#music"))
        assertEquals(listOf(DiscoveryPolicy.Topic("#शायरी",2)),DiscoveryPolicy.topics(listOf(first,second),"शा"))
        assertEquals(1,DiscoveryPolicy.topics(listOf(first),"shayari").single().count)
    }
    @Test fun listsRemainStableAndDiversified(){
        val posts=listOf(post("a1","a",likes=1000),post("a2","a",likes=900),post("a3","a",likes=800),post("b","b"))
        val rank=DiscoveryPolicy.ranked(posts,emptySet(),1_000L)
        assertEquals(listOf("a1","a2","b","a3"),rank.map{it.id})
        assertEquals(listOf("b","a1","a3"),DiscoveryPolicy.ordered(listOf("b","a1","gone"),rank.filter{it.id!="a2"}))
    }
    @Test fun exactFriendCodeAndBlockedPeople(){
        val entries=listOf(DirectoryEntry(userId="a",username="alice",fullName="Alice",friendCode="FY-123"),
            DirectoryEntry(userId="b",username="alicia",friendCode="FY-1234"),DirectoryEntry(userId="me",username="alice"))
        assertEquals(listOf("a"),DiscoveryPolicy.people(entries,"me",emptySet(),"FY-123",true).map{it.userId})
        assertTrue(DiscoveryPolicy.people(entries,"me",setOf("a"),"FY-123",true).isEmpty())
        assertEquals(listOf("a","b"),DiscoveryPolicy.people(entries,"me",emptySet(),"@ali",false).map{it.userId})
    }
}

package com.example.core

import org.junit.Assert.*
import org.junit.Test

class CommentThreadPolicyTest {
    @Test fun nestedThreadsExpandAndCollapseIndependently(){
        val rows=CommentThreadPolicy.rows(listOf(
            CommentThreadNode("a"),CommentThreadNode("b","a"),CommentThreadNode("c","b"),
            CommentThreadNode("d"),CommentThreadNode("e","a")))
        assertEquals(listOf("a","b","c","e","d"),rows.map{it.id})
        assertEquals(2,rows.first().directReplies)
        assertEquals(listOf("a","d"),CommentThreadPolicy.visible(rows,emptySet()).map{it.id})
        assertEquals(listOf("a","b","e","d"),CommentThreadPolicy.visible(rows,setOf("a")).map{it.id})
        assertEquals(listOf("a","b","c","e","d"),CommentThreadPolicy.visible(rows,setOf("a","b")).map{it.id})
        assertEquals(listOf("a","d"),CommentThreadPolicy.visible(rows,setOf("b")).map{it.id})
    }
    @Test fun orphanCyclesAndDuplicatesNeverHideOrRepeatRecords(){
        val rows=CommentThreadPolicy.rows(listOf(
            CommentThreadNode("orphan","deleted"),CommentThreadNode("a","b"),CommentThreadNode("b","a"),
            CommentThreadNode("b","a"),CommentThreadNode("self","self"),CommentThreadNode("child","self")))
        assertEquals(5,rows.size)
        assertEquals(5,rows.map{it.id}.distinct().size)
        assertEquals(setOf("orphan","self","a"),rows.filter{it.parentId==null}.map{it.id}.toSet())
        assertEquals(5,CommentThreadPolicy.visible(rows,rows.map{it.id}.toSet()).size)
    }
    @Test fun deepRepliesUseBoundedIndentAndAllRowsRemainReachable(){
        val rows=CommentThreadPolicy.rows(List(200){i->CommentThreadNode("n"+i,if(i==0)"" else "n"+(i-1))})
        assertEquals(200,rows.size)
        assertEquals(3,rows.last().depth)
        assertEquals(200,CommentThreadPolicy.visible(rows,rows.map{it.id}.toSet()).size)
    }
}

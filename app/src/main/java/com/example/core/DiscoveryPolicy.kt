package com.example.core

import com.example.data.model.DirectoryEntry
import com.example.data.model.Post
import java.util.Locale
import kotlin.math.ln

/** Local recommendations over the already-authorized feed. No extra database reads or tracking. */
object DiscoveryPolicy {
    private const val DAY_MS = 86_400_000L
    private val hashtagPattern=Regex("#[\\p{L}\\p{M}\\p{N}_]+")
    enum class ClipMode { FOR_YOU, FOLLOWING, RECENT }
    data class Topic(val tag:String,val count:Int)

    fun normalized(value:String)=value.trim().lowercase(Locale.ROOT).take(100)
    fun hashtags(caption:String):Set<String> =
        hashtagPattern.findAll(caption).map{normalized(it.value)}.filter{it.length>1}.toSet()

    fun visible(post:Post,viewer:String,friends:Set<String>,hidden:Set<String>,blocked:Set<String>):Boolean =
        post.id.isNotBlank()&&post.authorId.isNotBlank()&&post.id !in hidden&&post.authorId !in blocked&&
            FeedMediaPolicy.hasSupportedMedia(post.mediaType,post.mediaUrls)&&
            (post.authorId==viewer||post.audience=="public"||(post.audience=="friends"&&post.authorId in friends))

    fun discoverable(post:Post,viewer:String,friends:Set<String>,hidden:Set<String>,blocked:Set<String>,privateAuthors:Set<String>):Boolean =
        visible(post,viewer,friends,hidden,blocked)&&post.audience=="public"&&
            post.authorId!=viewer&&post.authorId !in privateAuthors

    fun matches(post:Post,query:String):Boolean {
        val q=normalized(query)
        if(q.isBlank())return true
        val tags=hashtags(post.caption)
        val handle=normalized(post.authorUsername)
        val haystack=normalizedMatchText(listOf(post.caption,post.authorName,post.authorUsername,post.category,post.audioTitle,post.audioArtist).joinToString(" "))
        return q.split(Regex("\\s+")).all{term->
            when {
                term.startsWith("#")->tags.any{it.startsWith(term)}
                term.startsWith("@")->handle.startsWith(term.removePrefix("@"))
                else->haystack.contains(term)
            }
        }
    }

    private fun normalizedMatchText(value:String)=value.lowercase(Locale.ROOT)

    fun people(entries:List<DirectoryEntry>,viewer:String,blocked:Set<String>,query:String,codeOnly:Boolean):List<DirectoryEntry>{
        val q=normalized(query)
        if(codeOnly&&q.isBlank())return emptyList()
        val term=q.removePrefix("@")
        return entries.asSequence().filter{it.userId.isNotBlank()&&it.userId!=viewer&&it.userId !in blocked}
            .distinctBy{it.userId}.filter{e->
                if(codeOnly)normalized(e.friendCode)==q else
                    term.isBlank()||normalized(e.username).contains(term)||normalized(e.fullName).contains(term)
            }.sortedWith(compareByDescending<DirectoryEntry>{term.isNotBlank()&&normalized(it.username)==term}
                .thenByDescending{term.isNotBlank()&&normalized(it.username).startsWith(term)}
                .thenByDescending{term.isNotBlank()&&normalized(it.fullName).startsWith(term)}
                .thenBy{normalized(it.username)}.thenBy{it.userId}).toList()
    }

    fun topics(posts:List<Post>,query:String):List<Topic>{
        val q=normalized(query).removePrefix("#")
        return posts.asSequence().distinctBy{it.id}.flatMap{hashtags(it.caption).asSequence()}
            .filter{q.isBlank()||it.removePrefix("#").contains(q)}
            .groupingBy{it}.eachCount().map{Topic(it.key,it.value)}
            .sortedWith(compareByDescending<Topic>{it.count}.thenBy{it.tag}).take(50)
    }

    private fun createdMs(post:Post)=post.createdAt?.toDate()?.time?:0L
    fun recent(posts:List<Post>):List<Post> = posts.distinctBy{it.id}
        .sortedWith(compareByDescending<Post>{createdMs(it)}.thenBy{it.id})

    private fun score(post:Post,following:Set<String>,now:Long):Double{
        val ageDays=((now-createdMs(post).coerceIn(0L,now.coerceAtLeast(0L))).coerceAtLeast(0L)).toDouble()/DAY_MS
        val freshness=6.0/(1.0+ageDays)
        val engagement=ln(1.0+post.likesCount.coerceIn(0,1000))+1.4*ln(1.0+post.commentsCount.coerceIn(0,500))+
            .7*ln(1.0+post.shareCount.coerceIn(0,500))+.5*ln(1.0+post.repostCount.coerceIn(0,500))
        return freshness+engagement.coerceAtMost(14.0)+(if(post.authorId in following)2.5 else 0.0)
    }

    /** Interleave authors when possible; no paid model, private signals or unbounded counter boosts. */
    fun ranked(posts:List<Post>,following:Set<String>,now:Long):List<Post>{
        val remaining=posts.distinctBy{it.id}.sortedWith(compareByDescending<Post>{score(it,following,now)}
            .thenByDescending{createdMs(it)}.thenBy{it.id}).toMutableList()
        val result=mutableListOf<Post>()
        // Do not allow a single author to occupy three consecutive results if an alternative remains.
        while(remaining.isNotEmpty()){
            val last=result.lastOrNull()?.authorId
            val avoid=result.size>=2&&last==result[result.lastIndex-1].authorId
            val next=if(avoid)remaining.indexOfFirst{it.authorId!=last}.takeIf{it>=0}?:0 else 0
            result.add(remaining.removeAt(next))
        }
        return result
    }

    fun clips(posts:List<Post>,mode:ClipMode,viewer:String,friends:Set<String>,hidden:Set<String>,blocked:Set<String>,
              privateAuthors:Set<String>,following:Set<String>):List<Post> =
        posts.filter{it.mediaType=="video"&&visible(it,viewer,friends,hidden,blocked)&&when(mode){
            ClipMode.FOR_YOU->discoverable(it,viewer,friends,hidden,blocked,privateAuthors)
            ClipMode.FOLLOWING->it.authorId!=viewer&&it.authorId in following
            ClipMode.RECENT->true
        }}.distinctBy{it.id}

    /** Retain positions across engagement updates; deleted/ineligible items disappear immediately. */
    fun ordered(previous:List<String>,ranked:List<Post>):List<String>{
        val ids=ranked.map{it.id}
        val available=ids.toSet()
        val retained=previous.filter{it in available}.distinct()
        val old=retained.toSet()
        return retained + ids.filter{it !in old}.distinct()
    }
}

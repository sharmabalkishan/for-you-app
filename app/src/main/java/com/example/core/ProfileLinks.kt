package com.example.core
import com.example.BuildConfig
import java.net.URI

object ProfileLinks {
    fun url(uid:String,base:String=BuildConfig.SHARE_BASE_URL):String =
        SocialLinks.url(SocialLinkKind.PROFILE,uid,base)
    fun parse(raw:String,base:String=BuildConfig.SHARE_BASE_URL):String? =
        SocialLinks.parse(raw,base)?.takeIf{it.kind==SocialLinkKind.PROFILE}?.id
    fun phone(raw:String):String?{
        val value=raw.trim()
        if(value.isEmpty())return ""
        val candidate=if(value.startsWith("https://wa.me/"))value.removePrefix("https://wa.me/") else value.replace(Regex("[ +()-]"),"")
        return candidate.takeIf{it.matches(Regex("[1-9][0-9]{6,14}"))}
    }
    fun safeLink(raw:String):String?=runCatching{
        val s=raw.trim();val u=URI(s)
        s.takeIf{s.length<=250&&u.scheme=="https"&&!u.host.isNullOrBlank()&&u.userInfo==null&&u.port==-1}
    }.getOrNull()
    fun handle(raw:String):String=raw.trim().lowercase()
    fun validHandle(raw:String)=raw.matches(Regex("[a-z0-9._]{2,40}"))&&raw !in setOf(".","..")
}

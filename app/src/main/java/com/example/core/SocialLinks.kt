package com.example.core

import com.example.BuildConfig
import java.net.URI
import java.util.Locale

enum class SocialLinkKind(val path: String, val appHost: String) {
    POST("p", "post"), STORY("story", "story"), PROFILE("profile", "profile")
}
data class SocialLink(val kind: SocialLinkKind, val id: String)

/** One strict resolver for configured HTTPS and existing For You links. */
object SocialLinks {
    private const val LEGACY_HOST = "for-you-f6027.web.app"
    private val idPattern = Regex("[A-Za-z0-9_-]{1,128}")
    fun validId(id: String) = idPattern.matches(id)
    fun url(kind: SocialLinkKind, id: String, base: String = BuildConfig.SHARE_BASE_URL): String {
        require(validId(id))
        return "${base.trimEnd('/')}/${kind.path}/$id"
    }
    fun parse(raw: String, base: String = BuildConfig.SHARE_BASE_URL): SocialLink? = runCatching {
        val uri = URI(raw)
        val host = uri.host?.lowercase(Locale.ROOT)
        val path = uri.rawPath.orEmpty().split('/')
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (uri.userInfo != null || uri.port != -1 || host == null || path.firstOrNull() != "") return@runCatching null
        val kind = when {
            scheme == "foryou" && path.size == 2 -> SocialLinkKind.entries.firstOrNull { it.appHost == host }
            scheme == "https" && host in setOf(URI(base).host?.lowercase(Locale.ROOT), LEGACY_HOST) && path.size == 3 ->
                when (path[1]) { "post", "p" -> SocialLinkKind.POST; "story" -> SocialLinkKind.STORY; "profile" -> SocialLinkKind.PROFILE; else -> null }
            else -> null
        } ?: return@runCatching null
        val id = path.last()
        if (validId(id)) SocialLink(kind, id) else null
    }.getOrNull()
}

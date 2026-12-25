package com.example.core

import com.example.BuildConfig
import java.net.URI

/** Stable canonical links, including existing installed-client links. */
object PostLinks {
    private const val LEGACY_HOST = "for-you-f6027.web.app"
    private val idPattern = Regex("[A-Za-z0-9_-]{1,128}")
    fun validId(id: String) = idPattern.matches(id)
    fun url(id: String, base: String = BuildConfig.SHARE_BASE_URL): String {
        require(validId(id))
        return "${base.trimEnd('/')}/p/$id"
    }
    fun parse(raw: String, base: String = BuildConfig.SHARE_BASE_URL): String? = runCatching {
        val uri = URI(raw)
        val path = uri.rawPath.orEmpty().split('/')
        when {
            uri.userInfo != null || uri.port != -1 -> null
            uri.scheme == "foryou" && uri.host == "post" && path.size == 2 -> path[1]
            uri.scheme == "https" && uri.host in setOf(URI(base).host, LEGACY_HOST) &&
                path.size == 3 && path[1] in setOf("p", "post") -> path[2]
            else -> null
        }?.takeIf(::validId)
    }.getOrNull()
}

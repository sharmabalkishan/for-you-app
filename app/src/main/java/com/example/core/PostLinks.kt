package com.example.core

import com.example.BuildConfig

/** Stable canonical post links, including existing installed-client links. */
object PostLinks {
    fun validId(id: String) = SocialLinks.validId(id)
    fun url(id: String, base: String = BuildConfig.SHARE_BASE_URL): String =
        SocialLinks.url(SocialLinkKind.POST, id, base)
    fun parse(raw: String, base: String = BuildConfig.SHARE_BASE_URL): String? =
        SocialLinks.parse(raw, base)?.takeIf { it.kind == SocialLinkKind.POST }?.id
}

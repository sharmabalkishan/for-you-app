package com.example.core

import java.util.Locale

/** The public For You download page is the release authority. Never accept arbitrary APK URLs. */
object WebsiteUpdatePolicy {
    const val PAGE_URL = "https://foryou.rawan.in/app"
    const val APK_URL = "https://foryou.rawan.in/download/for-you.apk"
    const val MAX_PAGE_BYTES = 256 * 1024
    const val MAX_APK_BYTES = 200L * 1024 * 1024
    private const val APK_MIME = "application/vnd.android.package-archive"
    private val versionSpan = Regex("""<span(?:\s+[^>]{0,240})?>\s*Version\s+([A-Za-z0-9][A-Za-z0-9._+ -]{0,59}?)\s+\(V([1-9][0-9]{0,8})\)\s*</span\s*>""")
    private val downloadLink = Regex("""<a\b[^>]*\bhref\s*=\s*["'](?:https://foryou\.rawan\.in)?/download/for-you\.apk["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val versionedTag = Regex("""^"for-you-android-v([1-9][0-9]{0,8})-release"$""")

    data class SiteVersion(val code: Long, val name: String)
    data class Asset(val size: Long, val etag: String?)

    fun parsePage(html: String): SiteVersion {
        check(html.length <= MAX_PAGE_BYTES) { "Update page is too large." }
        check(downloadLink.containsMatchIn(html)) { "The official website download link is missing." }
        val matches = versionSpan.findAll(html).map {
            SiteVersion(it.groupValues[2].toLong(), it.groupValues[1].trim())
        }.toList()
        return matches.singleOrNull() ?: error("The website update version is missing or ambiguous.")
    }

    fun isNewer(version: SiteVersion, installedCode: Long): Boolean = version.code > installedCode

    fun asset(version: Long, contentType: String?, contentLength: String?, etag: String?): Asset {
        check(contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) == APK_MIME) {
            "The website did not return an Android APK."
        }
        val size = contentLength?.trim()?.toLongOrNull()
        check(size != null && size in 1..MAX_APK_BYTES) { "Invalid website APK size." }
        // The website currently provides a release-specific strong ETag. Support another
        // strong opaque ETag (or no ETag) without relaxing the APK package/certificate/version check.
        val tag = etag?.trim()?.takeIf { it.isNotEmpty() }
        if (tag != null) {
            check(tag.length in 3..160 && tag.first() == '"' && tag.last() == '"' &&
                tag.drop(1).dropLast(1).all { it.code in 33..126 && it != '"' }) { "Invalid website download tag." }
            val declared = versionedTag.matchEntire(tag)?.groupValues?.get(1)?.toLong()
            check(declared == null || declared == version) { "The website is publishing an update. Please check again shortly." }
        }
        return Asset(size, tag)
    }

    fun verifyDownload(expected: Asset, response: Asset) {
        check(expected.size == response.size && (expected.etag == null || expected.etag == response.etag)) {
            "The website changed the APK during the check. Please check for updates again."
        }
    }
}

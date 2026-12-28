package com.example.core

import org.junit.Assert.*
import org.junit.Test

class WebsiteUpdatePolicyTest {
    private fun page(code: Long = 29, name: String = "1.4.9-test", href: String = "/download/for-you.apk") =
        """<html><body><div class="info"><span>Version $name (V$code)</span><span>73.5 MB</span><span>Signed APK</span></div><a class="download" href="$href">Download Android APK</a></body></html>"""

    @Test fun readsCurrentWebsiteMarkupAndRejectsOldVersions() {
        val version = WebsiteUpdatePolicy.parsePage(page())
        assertEquals(29L, version.code)
        assertEquals("1.4.9-test", version.name)
        assertTrue(WebsiteUpdatePolicy.isNewer(version, 28))
        assertFalse(WebsiteUpdatePolicy.isNewer(version, 29))
        assertFalse(WebsiteUpdatePolicy.isNewer(version, 30))
        assertEquals("https://foryou.rawan.in/download/for-you.apk", WebsiteUpdatePolicy.APK_URL)
        val next = WebsiteUpdatePolicy.parsePage(page(32, "1.5.2", WebsiteUpdatePolicy.APK_URL))
        assertTrue(WebsiteUpdatePolicy.isNewer(next, 31))
    }

    @Test fun refusesUntrustedLinkAndMissingOrAmbiguousVersion() {
        for (bad in listOf(page(href="https://example.com/download/for-you.apk"),page(href="http://foryou.rawan.in/download/for-you.apk"),
            page().replace("(V29)", "unknown"), page().replace("</body>", "<span>Version 1.5.0 (V30)</span></body>"))) {
            assertThrows(IllegalStateException::class.java) { WebsiteUpdatePolicy.parsePage(bad) }
        }
    }

    @Test fun verifiesCurrentWebsiteHeadAndRejectsPublishingRace() {
        val mime = "application/vnd.android.package-archive"
        val tag = "\"for-you-android-v29-release\""
        val advertised = WebsiteUpdatePolicy.asset(29,mime,"73490557",tag)
        assertEquals(73490557L,advertised.size)
        assertEquals(tag,advertised.etag)
        WebsiteUpdatePolicy.verifyDownload(advertised, WebsiteUpdatePolicy.asset(29,mime,"73490557",tag))
        assertThrows(IllegalStateException::class.java) { WebsiteUpdatePolicy.asset(30,mime,"73490557",tag) }
        assertThrows(IllegalStateException::class.java) { WebsiteUpdatePolicy.asset(29,"text/html","73490557",tag) }
        assertThrows(IllegalStateException::class.java) { WebsiteUpdatePolicy.asset(29,mime,"300000000",tag) }
        assertThrows(IllegalStateException::class.java) { WebsiteUpdatePolicy.verifyDownload(advertised,WebsiteUpdatePolicy.asset(29,mime,"73490558",tag)) }
        assertThrows(IllegalStateException::class.java) { WebsiteUpdatePolicy.verifyDownload(advertised,WebsiteUpdatePolicy.asset(29,mime,"73490557","\"different\"")) }
    }
}

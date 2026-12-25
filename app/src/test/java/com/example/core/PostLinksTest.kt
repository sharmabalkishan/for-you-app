package com.example.core
import org.junit.Assert.*
import org.junit.Test

class PostLinksTest {
    @Test fun canonicalAndLegacyLinks() {
        val base = "https://for-you-f6027.web.app"
        assertEquals("$base/p/abc_123", PostLinks.url("abc_123", base))
        listOf("$base/p/abc_123", "$base/post/abc_123", "foryou://post/abc_123").forEach {
            assertEquals("abc_123", PostLinks.parse(it, base))
        }
        listOf("https://evil.example/p/abc", "$base/p/a/b", "$base/p/%2F", "$base/p/", "foryou://post/a/b").forEach {
            assertNull(PostLinks.parse(it, base))
        }
    }
}

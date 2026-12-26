package com.example.core
import org.junit.Assert.*
import org.junit.Test
class ProfileLinksTest {
 @Test fun profileLinkRoundTrip(){assertEquals("abc_123",ProfileLinks.parse(ProfileLinks.url("abc_123","https://example.com"),"https://example.com"));assertEquals("abc_123",ProfileLinks.parse("foryou://profile/abc_123"));assertNull(ProfileLinks.parse("https://evil.example/profile/abc_123","https://example.com"));assertNull(ProfileLinks.parse("foryou://profile/../abc"))}
 @Test fun safeWhatsAppAndLinks(){assertEquals("919876543210",ProfileLinks.phone("+91 98765 43210"));assertEquals("919876543210",ProfileLinks.phone("https://wa.me/919876543210"));assertNull(ProfileLinks.phone("https://evil.example/123"));assertNull(ProfileLinks.phone("https://wa.me/123?text=hi"));assertNull(ProfileLinks.safeLink("javascript:alert(1)"));assertEquals("https://example.com/path",ProfileLinks.safeLink("https://example.com/path"))}
}

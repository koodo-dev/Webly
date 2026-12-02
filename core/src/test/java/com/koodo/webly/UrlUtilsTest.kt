package com.koodo.webly

import com.koodo.webly.data.UrlUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlUtilsTest {
    @Test fun addsHttpsWhenMissing() {
        assertEquals("https://example.com", UrlUtils.normalize("example.com"))
        assertEquals("https://example.com/path?q=1", UrlUtils.normalize("  example.com/path?q=1 "))
    }

    @Test fun keepsExistingScheme() {
        assertEquals("http://example.com", UrlUtils.normalize("http://example.com"))
        assertEquals("https://m.example.com", UrlUtils.normalize("https://m.example.com"))
    }

    @Test fun acceptsAnyDomainEnding() {
        for (d in listOf("example.sy", "site.co.uk", "my-site.app", "news.gov.sy", "example.technology", "t.me/abc", "example.xn--p1ai", "x.io")) {
            assertEquals("https://$d", UrlUtils.normalize(d))
        }
        assertEquals("https://192.168.1.1:8080", UrlUtils.normalize("192.168.1.1:8080"))
        assertEquals("http://localhost:3000/a", UrlUtils.normalize("http://localhost:3000/a"))
        assertEquals("https://sub_domain.example.org", UrlUtils.normalize("sub_domain.example.org"))
        assertEquals("https://example.org", UrlUtils.normalize("Example.ORG"))
        assertEquals("https://x.io", UrlUtils.normalize("HTTPS://x.io"))
    }

    @Test fun acceptsArabicDomainsAndArabicKeyboardInput() {
        assertEquals("https://مثال.السعودية", UrlUtils.normalize("مثال.السعودية"))
        assertEquals("https://موقع.com", UrlUtils.normalize("موقع.com"))
        assertEquals("https://example.net", UrlUtils.normalize("\u200Fexample.net\u200E"))
        assertEquals("https://example.net", UrlUtils.normalize("example٫net"))
        assertEquals("https://example.sy:8080", UrlUtils.normalize("example.sy:٨٠٨٠"))
        assertEquals("xn--4gbrim.com", UrlUtils.host("https://موقع.com"))
        assertTrue(UrlUtils.isAllowed("https://www.موقع.com/x", "https://موقع.com", emptyList()))
        assertEquals(listOf("xn--4gbrim.com"), UrlUtils.parseDomains("موقع.com"))
        assertEquals("https://xn--4gbrim.com/a?b=1", UrlUtils.toAscii("https://موقع.com/a?b=1"))
    }

    @Test fun rejectsInvalid() {
        assertNull(UrlUtils.normalize(""))
        assertNull(UrlUtils.normalize("not a url"))
        assertNull(UrlUtils.normalize("ftp://example.com"))
        assertNull(UrlUtils.normalize("javascript:alert(1)"))
        assertNull(UrlUtils.normalize("hello"))
        assertNull(UrlUtils.normalize("example.123"))
        assertNull(UrlUtils.normalize("-bad-.com"))
        assertNull(UrlUtils.normalize("example.com:99999"))
        assertNull(UrlUtils.normalize("999.1.1.1"))
    }

    @Test fun domainMatching() {
        val site = "https://www.example.com/app"
        assertTrue(UrlUtils.isAllowed("https://example.com/x", site, emptyList()))
        assertTrue(UrlUtils.isAllowed("https://cdn.example.com/x", site, emptyList()))
        assertFalse(UrlUtils.isAllowed("https://other.com/", site, emptyList()))
        assertTrue(UrlUtils.isAllowed("https://accounts.google.com/", site, listOf("google.com")))
        assertFalse(UrlUtils.isAllowed("https://notexample.com/", site, emptyList()))
    }

    @Test fun parsesDomainList() {
        assertEquals(listOf("google.com", "cdn.x.org"), UrlUtils.parseDomains("https://www.google.com/, *.cdn.x.org\n google.com"))
    }

    @Test fun desktopUserAgentKeepsChromeVersion() {
        val ua = UrlUtils.desktopUserAgent("Mozilla/5.0 (Linux; Android 14; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.39 Mobile Safari/537.36")
        assertTrue(ua.contains("Chrome/131.0.6778.39"))
        assertFalse(ua.contains("Mobile"))
        assertFalse(ua.contains("wv"))
    }

    @Test fun firstLetter() {
        assertEquals("G", UrlUtils.firstLetter("  gmail"))
        assertEquals("ي", UrlUtils.firstLetter("يوتيوب"))
        assertEquals("?", UrlUtils.firstLetter("  "))
    }
}

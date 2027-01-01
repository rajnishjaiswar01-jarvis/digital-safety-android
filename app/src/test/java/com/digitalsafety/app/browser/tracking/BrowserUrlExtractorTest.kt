package com.digitalsafety.app.browser.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserUrlExtractorTest {

    @Test
    fun sanitizeDomain_stripsSchemeUserinfoPortPathQueryAndFragment() {
        val raw = "https://user:secret@WWW.Example.COM:8443/account/settings?token=abc123#section"
        assertEquals("example.com", BrowserUrlExtractor.sanitizeDomain(raw))
    }

    @Test
    fun sanitizeDomain_normalisesCaseAndCommonPrefixes() {
        assertEquals("youtube.com", BrowserUrlExtractor.sanitizeDomain("YOUTUBE.COM"))
        assertEquals("youtube.com", BrowserUrlExtractor.sanitizeDomain("www.youtube.com/watch?v=123"))
        assertEquals("youtube.com", BrowserUrlExtractor.sanitizeDomain("m.youtube.com/feed"))
        assertEquals("x.com", BrowserUrlExtractor.sanitizeDomain("mobile.x.com/home"))
        assertEquals("example.org", BrowserUrlExtractor.sanitizeDomain("amp.example.org/article"))
        assertEquals("example.com", BrowserUrlExtractor.sanitizeDomain("example.com."))
    }

    @Test
    fun sanitizeDomain_preservesShortDomainsAndMeaningfulSubdomains() {
        assertEquals("m.me", BrowserUrlExtractor.sanitizeDomain("m.me/someuser"))
        assertEquals("mail.google.com", BrowserUrlExtractor.sanitizeDomain("https://mail.google.com/mail/u/0/"))
        assertEquals("sub-domain.example.co.in", BrowserUrlExtractor.sanitizeDomain("sub-domain.example.co.in:443/page"))
    }

    @Test
    fun sanitizeDomain_rejectsPlaceholdersAndSearchQueries() {
        assertNull(BrowserUrlExtractor.sanitizeDomain("Search or type URL"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("Search or type web address"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("search or enter address"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("kotlin 2.1 release notes"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("how to fix v1.2 error"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("hello world"))
    }

    @Test
    fun sanitizeDomain_rejectsBrowserInternalAndNonHttpSchemes() {
        val rejected = listOf(
            "chrome://settings",
            "chrome-extension://abcdef/popup.html",
            "chrome-search://local-ntp",
            "edge://flags",
            "opera://settings",
            "samsunginternet://history",
            "brave://rewards",
            "about:blank",
            "file:///sdcard/Download/document.pdf",
            "content://media/external/file/1",
            "javascript:alert(1)",
            "data:text/html,<h1>hi</h1>",
            "blob:https://example.com/1234",
            "view-source:https://example.com",
            "devtools://devtools/bundled/inspector.html",
            "intent://example.com/#Intent;end",
            "android-app://com.example.app",
            "mailto:user@example.com",
            "sip:user@example.com",
            "xmpp:user@jabber.org",
            "irc:user@example.com",
            "tel:+1234567890",
            "ftp://example.com/file"
        )
        rejected.forEach { input ->
            assertNull("Expected rejection for $input", BrowserUrlExtractor.sanitizeDomain(input))
        }
    }

    @Test
    fun sanitizeDomain_handlesIpv4AndRejectsLoopbackOrIpv6() {
        assertEquals("8.8.8.8", BrowserUrlExtractor.sanitizeDomain("8.8.8.8/dns"))
        assertEquals("192.168.1.1", BrowserUrlExtractor.sanitizeDomain("http://192.168.1.1:8080/login"))
        assertEquals("192.168.1.1", BrowserUrlExtractor.sanitizeDomain("192.168.1.1"))
        assertEquals("10.0.0.1", BrowserUrlExtractor.sanitizeDomain("10.0.0.1"))

        assertNull(BrowserUrlExtractor.sanitizeDomain("127.0.0.1"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("http://127.0.0.1:3000/"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("0.0.0.0"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("999.1.1.1"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("192.168.1"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("http://[::1]:8080/"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("[2001:db8::1]"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("localhost"))
        assertNull(BrowserUrlExtractor.sanitizeDomain("dev.localhost"))
    }

    @Test
    fun sanitizeDomain_handlesInternationalizedDomains() {
        assertEquals("xn--mnchen-3ya.de", BrowserUrlExtractor.sanitizeDomain("https://münchen.de/rathaus"))
        assertEquals("xn--mnchen-3ya.de", BrowserUrlExtractor.sanitizeDomain("WWW.MÜNCHEN.DE/test?a=1"))
    }

    @Test
    fun sanitizeDomain_rejectsMalformedInputs() {
        val malformed = listOf(
            null,
            "",
            "   ",
            "/relative/path",
            "?query=value",
            "#fragment",
            "intranet",
            ".example.com",
            "foo..bar.com",
            "example.-com",
            "-example.com",
            "example.com:",
            "example.com:/path",
            "example.com:0",
            "example.com:99999",
            "example.com:abc",
            "https://example.com\npath",
            "a".repeat(2_049)
        )
        malformed.forEach { input ->
            assertNull("Expected rejection for malformed input", BrowserUrlExtractor.sanitizeDomain(input))
        }
    }

    @Test
    fun sanitizeDomain_acceptsMaxValidPort() {
        assertEquals("example.com", BrowserUrlExtractor.sanitizeDomain("example.com:65535"))
        assertEquals("example.com", BrowserUrlExtractor.sanitizeDomain("https://user:pass@example.com:65535/path"))
    }

    @Test
    fun normalizeDomain_matchesSanitizeDomain() {
        val input = "https://M.Example.COM/page?secret=123#top"
        assertEquals(
            BrowserUrlExtractor.sanitizeDomain(input),
            BrowserHistoryRepository.normalizeDomain(input)
        )
    }
}

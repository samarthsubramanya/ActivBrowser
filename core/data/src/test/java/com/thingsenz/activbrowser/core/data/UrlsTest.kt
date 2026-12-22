package com.thingsenz.activbrowser.core.data

import com.thingsenz.activbrowser.core.data.SearchEngine.DUCKDUCKGO
import org.junit.Assert.assertEquals
import org.junit.Test

class UrlsTest {
    private fun go(text: String) = resolveInput(text, DUCKDUCKGO)

    @Test
    fun addressesAndSearches() {
        assertEquals("https://example.com", go(" example.com "))
        assertEquals("https://example.com/a?b=c", go("example.com/a?b=c"))
        assertEquals("http://localhost:8080/x", go("localhost:8080/x"))
        assertEquals("http://192.168.1.1", go("192.168.1.1"))
        assertEquals("http://example.com", go("http://example.com"))
        assertEquals("https://duckduckgo.com/?q=what+is+node.js", go("what is node.js"))
        assertEquals("https://duckduckgo.com/?q=3.14", go("3.14"))
        // Must never run as code.
        assertEquals("https://duckduckgo.com/?q=javascript%3Aalert%281%29", go("javascript:alert(1)"))
    }

    @Test
    fun hostCannotBeSpoofed() {
        assertEquals("example.com", hostOf("https://user:pass@Example.com:443/path"))
        assertEquals("evil.com", hostOf("https://evil.com\\@bank.com/"))
        assertEquals("evil.com", hostOf("https://evil.com/@bank.com"))
        assertEquals("evil.com", hostOf("https://a@bank.com@evil.com/"))
        assertEquals(null, hostOf("about:blank"))
    }

    @Test
    fun httpsUpgrade() {
        assertEquals("https://example.com/a", upgradeToHttps("http://example.com/a", emptySet()))
        assertEquals("http://example.com/a", upgradeToHttps("http://example.com/a", setOf("example.com")))
        assertEquals("http://192.168.0.1/", upgradeToHttps("http://192.168.0.1/", emptySet()))
    }
}
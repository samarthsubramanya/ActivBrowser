package com.thingsenz.activbrowser.core.adblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HostListTest {
    private val list = HostList.parse(
        sequenceOf("# comment", "ads.com", "0.0.0.0 tracker.net # note", "||Pixel.org^", "", "localhost", "<html>")
    )

    @Test
    fun parsesEveryFormat() = assertEquals(setOf("ads.com", "tracker.net", "pixel.org"), list.hosts)

    @Test
    fun matchesSubdomainsOnly() {
        assertTrue(list.matches("ads.com"))
        assertTrue(list.matches("a.b.ads.com"))
        assertFalse(list.matches("notads.com"))
        assertFalse(list.matches("com"))
    }
}
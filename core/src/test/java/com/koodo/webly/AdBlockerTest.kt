package com.koodo.webly

import com.koodo.webly.data.AdBlocker
import com.koodo.webly.data.Site
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockerTest {
    @Test fun blocksKnownAdHostsAndSubdomains() {
        assertTrue(AdBlocker.isBlocked("securepubads.g.doubleclick.net", emptyList()))
        assertTrue(AdBlocker.isBlocked("www.google-analytics.com", emptyList()))
        assertTrue(AdBlocker.isBlocked("cdn.tracker.example", listOf("tracker.example")))
    }

    @Test fun keepsNormalHosts() {
        assertFalse(AdBlocker.isBlocked("www.youtube.com", emptyList()))
        assertFalse(AdBlocker.isBlocked("notdoubleclick.net.example.com", emptyList()))
        assertFalse(AdBlocker.isBlocked(null, emptyList()))
    }

    @Test fun configHashIgnoresBuildBookkeeping() {
        val s = Site(id = "1", name = "A", url = "https://a.com")
        assertEquals(s.configHash(), s.copy(lastBuiltAt = 5, builtHash = "x", openCount = 9).configHash())
        assertNotEquals(s.configHash(), s.copy(name = "B").configHash())
        val built = s.copy(lastBuiltAt = 1, builtHash = s.configHash())
        assertFalse(built.needsRebuild)
        assertTrue(built.copy(adBlock = true).needsRebuild)
    }
}

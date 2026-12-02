package com.koodo.webly

import com.koodo.webly.data.CacheMode
import com.koodo.webly.data.DarkMode
import com.koodo.webly.data.PermissionDecision
import com.koodo.webly.data.Site
import com.koodo.webly.data.SitePermission
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SiteJsonTest {
    @Test fun roundTrip() {
        val site = Site(
            id = "abc", name = "Mail", url = "https://mail.example.com",
            darkMode = DarkMode.DARK, cacheMode = CacheMode.NO_CACHE,
            allowedDomains = listOf("accounts.example.com"),
            permissions = mapOf(SitePermission.CAMERA to PermissionDecision.ALLOW),
            customCss = "body{color:red}", isolatedSession = true, openCount = 3,
        )
        val restored = Site.listFromJson(JSONObject(Site.listToJson(listOf(site)).toString()))
        assertEquals(listOf(site), restored)
    }

    @Test fun oldFilesWithMissingFieldsStillLoad() {
        val json = JSONObject("""{"sites":[{"id":"1","name":"Old","url":"https://old.example","darkMode":"UNKNOWN"}]}""")
        val s = Site.listFromJson(json).single()
        assertEquals("Old", s.name)
        assertEquals(DarkMode.FOLLOW_SYSTEM, s.darkMode)
        assertEquals(PermissionDecision.ASK, s.permission(SitePermission.LOCATION))
    }
}

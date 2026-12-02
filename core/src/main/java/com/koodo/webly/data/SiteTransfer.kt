package com.koodo.webly.data

import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Share a site's settings as text ("Webly site: <data>") — paste it into another Webly
 * or share it to Webly to import. Icons are not included (letter icon or fetch again).
 */
object SiteTransfer {
    private const val PREFIX = "webly-site:"

    fun encode(site: Site): String {
        val clean = site.copy(
            openCount = 0, lastOpened = 0, lastBuiltAt = 0, builtHash = "", builtVersionName = "",
            iconType = IconType.LETTER, permissions = emptyMap(),
        )
        val bytes = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(clean.toJson().toString().toByteArray()) } }.toByteArray()
        return PREFIX + Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE)
    }

    fun decode(text: String): Site? = runCatching {
        val start = text.indexOf(PREFIX)
        if (start < 0) return null
        val data = text.substring(start + PREFIX.length).trim().takeWhile { !it.isWhitespace() }
        val json = GZIPInputStream(ByteArrayInputStream(Base64.decode(data, Base64.URL_SAFE))).use { String(it.readBytes()) }
        Site.fromJson(JSONObject(json)).takeIf { UrlUtils.normalize(it.url) != null }
    }.getOrNull()
}

package com.koodo.webly.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Finds the best icon for a website: looks at <link rel=icon/apple-touch-icon>, the web app
 * manifest icons and /favicon.ico, downloads the candidates and returns the largest one.
 */
object FaviconFetcher {
    private const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"

    fun fetch(url: String): Bitmap? {
        val pageUrl = UrlUtils.toAscii(url)
        val candidates = linkedSetOf<String>()
        var base = pageUrl
        runCatching {
            val (finalUrl, html) = download(pageUrl, 1_500_000)?.let { it.first to String(it.second, Charsets.UTF_8) } ?: return@runCatching
            base = finalUrl
            val links = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html).map { it.value }.toList()
            for (tag in links) {
                val rel = attr(tag, "rel")?.lowercase() ?: continue
                val href = attr(tag, "href") ?: continue
                if (rel.contains("icon")) resolve(base, href)?.let { candidates.add(it) }
                if (rel.contains("manifest")) resolve(base, href)?.let { m -> manifestIcons(m).forEach { candidates.add(it) } }
            }
        }
        resolve(base, "/apple-touch-icon.png")?.let { candidates.add(it) }
        resolve(base, "/favicon.ico")?.let { candidates.add(it) }

        var best: Bitmap? = null
        for (c in candidates.take(12)) {
            if (c.endsWith(".svg", ignoreCase = true)) continue
            val bytes = download(c, 3_000_000)?.second ?: continue
            val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() ?: continue
            if (best == null || bmp.width * bmp.height > best.width * best.height) best = bmp
            if (best.width >= 512) break
        }
        return best
    }

    private fun manifestIcons(url: String): List<String> = runCatching {
        val json = JSONObject(String(download(url, 500_000)!!.second, Charsets.UTF_8))
        val arr = json.optJSONArray("icons") ?: return emptyList()
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .sortedByDescending { o -> o.optString("sizes").split(' ', 'x', 'X').firstOrNull()?.toIntOrNull() ?: 0 }
            .mapNotNull { resolve(url, it.optString("src")) }
    }.getOrDefault(emptyList())

    private fun attr(tag: String, name: String): String? =
        Regex("\\b$name\\s*=\\s*(\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE).find(tag)?.let { m ->
            m.groupValues.drop(2).firstOrNull { it.isNotEmpty() }
        }?.replace("&amp;", "&")

    private fun resolve(base: String, href: String): String? = runCatching {
        if (href.isBlank() || href.startsWith("data:")) null else URL(URL(base), href).toString()
    }.getOrNull()

    /** Returns (final url after redirects, body) or null. */
    private fun download(url: String, maxBytes: Int): Pair<String, ByteArray>? = runCatching {
        var current = url
        repeat(5) {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", UA)
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    current = URL(URL(current), conn.getHeaderField("Location") ?: return null).toString()
                    return@repeat
                }
                if (code !in 200..299) return null
                val bytes = conn.inputStream.use { input ->
                    val buf = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(16384)
                    while (true) {
                        val n = input.read(chunk)
                        if (n < 0 || buf.size() > maxBytes) break
                        buf.write(chunk, 0, n)
                    }
                    buf.toByteArray()
                }
                return current to bytes
            } finally {
                conn.disconnect()
            }
        }
        null
    }.getOrNull()
}

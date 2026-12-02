package com.koodo.webly.data

import java.net.HttpURLConnection
import java.net.URL

data class HealthResult(val ok: Boolean, val code: Int, val millis: Long, val error: String?)

/** Checks whether a site answers (follows redirects, HEAD then GET). */
object HealthCheck {
    fun check(siteUrl: String): HealthResult {
        val url = UrlUtils.toAscii(siteUrl)
        val start = System.currentTimeMillis()
        return try {
            var code = request(url, "HEAD")
            if (code == 405 || code == 403 || code == 501) code = request(url, "GET")
            HealthResult(code in 200..399, code, System.currentTimeMillis() - start, null)
        } catch (e: Exception) {
            HealthResult(false, 0, System.currentTimeMillis() - start, e.javaClass.simpleName)
        }
    }

    private fun request(url: String, method: String): Int {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.instanceFollowRedirects = true
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) Webly")
        return try { c.responseCode } finally { c.disconnect() }
    }
}

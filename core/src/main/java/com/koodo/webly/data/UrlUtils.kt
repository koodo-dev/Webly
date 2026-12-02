package com.koodo.webly.data


object UrlUtils {
    /** Invisible direction marks / zero-width chars that Arabic keyboards and copy-paste often add. */
    private val INVISIBLE = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF\\u00AD]")

    /** Cleans what people type: invisible marks, Arabic/Persian digits, look-alike dots. */
    fun clean(input: String): String {
        val sb = StringBuilder()
        for (c in INVISIBLE.replace(input, "").trim()) {
            sb.append(
                when (c) {
                    in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                    in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                    '\u066B', '\u06D4', '\u3002', '\uFF0E', '\uFF61' -> '.' // ٫ ۔ 。 ． ｡
                    '\u060C' -> ','
                    else -> c
                },
            )
        }
        return sb.toString()
    }

    private class Parts(val scheme: String, val userInfo: String?, val host: String, val port: Int?, val rest: String)

    /** Lenient URL split that accepts any TLD, IDN (Arabic) hosts, underscores, IPv4/IPv6 and ports. */
    private fun split(raw: String): Parts? {
        val m = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://([^/?#]*)(.*)$").find(raw) ?: return null
        val scheme = m.groupValues[1].lowercase()
        var authority = m.groupValues[2]
        val rest = m.groupValues[3]
        var userInfo: String? = null
        val at = authority.lastIndexOf('@')
        if (at >= 0) { userInfo = authority.substring(0, at); authority = authority.substring(at + 1) }
        var port: Int? = null
        val host: String
        if (authority.startsWith("[")) { // IPv6
            val end = authority.indexOf(']')
            if (end < 0) return null
            host = authority.substring(0, end + 1)
            val after = authority.substring(end + 1)
            if (after.startsWith(":")) port = after.drop(1).toIntOrNull() ?: return null else if (after.isNotEmpty()) return null
        } else {
            val colon = authority.lastIndexOf(':')
            if (colon >= 0) {
                port = authority.substring(colon + 1).toIntOrNull() ?: return null
                host = authority.substring(0, colon)
            } else host = authority
        }
        if (host.isEmpty() || (port != null && port !in 1..65535)) return null
        return Parts(scheme, userInfo, host.trimEnd('.'), port, rest)
    }

    /** Host in ASCII (punycode for Arabic/other scripts), lowercase; null if it can't be a host. */
    private fun asciiHost(host: String): String? {
        if (host.startsWith("[")) return host.lowercase()
        val ascii = runCatching { java.net.IDN.toASCII(host, java.net.IDN.ALLOW_UNASSIGNED) }.getOrNull()?.lowercase() ?: return null
        if (ascii == "localhost") return ascii
        if (Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(ascii)) {
            return ascii.takeIf { it.split('.').all { p -> p.toInt() in 0..255 } }
        }
        val labels = ascii.split('.')
        if (labels.size < 2) return null
        if (labels.any { it.isEmpty() || it.length > 63 || !Regex("^[a-z0-9_]([a-z0-9_-]*[a-z0-9_])?$").matches(it) }) return null
        val tld = labels.last()
        if (tld.all { it.isDigit() }) return null
        return ascii
    }

    /**
     * Trims input and adds https:// when no scheme is given. Accepts every domain ending
     * (.com, .net, .sy, .co.uk, .app, Arabic domains like موقع.السعودية …), IPs and ports.
     * Returns null when it can't be a web URL.
     */
    fun normalize(input: String): String? {
        var s = clean(input)
        if (s.isEmpty() || s.any { it.isWhitespace() }) return null
        if (!Regex("^[a-zA-Z][a-zA-Z0-9+.-]*://").containsMatchIn(s)) s = "https://$s"
        val p = split(s) ?: return null
        if (p.scheme != "http" && p.scheme != "https") return null
        asciiHost(p.host) ?: return null
        return buildString {
            append(p.scheme).append("://")
            if (p.userInfo != null) append(p.userInfo).append('@')
            append(p.host.lowercase()) // keep Arabic domains readable; WebView handles them
            if (p.port != null) append(':').append(p.port)
            append(p.rest)
        }
    }

    /** Same URL with the host in ASCII (punycode), for Java networking which can't resolve Arabic hosts. */
    fun toAscii(url: String): String {
        val p = split(clean(url)) ?: return url
        val host = asciiHost(p.host) ?: return url
        return buildString {
            append(p.scheme).append("://")
            if (p.userInfo != null) append(p.userInfo).append('@')
            append(host)
            if (p.port != null) append(':').append(p.port)
            append(p.rest)
        }
    }

    fun host(url: String?): String? {
        if (url == null) return null
        val p = split(clean(url)) ?: return null
        return (asciiHost(p.host) ?: p.host.lowercase()).removePrefix("www.")
    }

    /** Parses the editor's free-text domain list (commas, spaces or new lines). */
    fun parseDomains(text: String): List<String> = clean(text).split(',', '\n', ' ', ';')
        .map { it.trim().lowercase().removePrefix("https://").removePrefix("http://").removePrefix("*.").removePrefix("www.").trimEnd('/') }
        .filter { it.isNotEmpty() }
        .map { d -> runCatching { java.net.IDN.toASCII(d, java.net.IDN.ALLOW_UNASSIGNED).lowercase() }.getOrDefault(d) }
        .distinct()

    /** True if [url] belongs to the site's own domain or one of its allowed domains (subdomains included). */
    fun isAllowed(url: String, siteUrl: String, allowed: List<String>): Boolean {
        val h = host(url) ?: return true
        val domains = buildList {
            host(siteUrl)?.let { add(it) }
            addAll(allowed)
        }
        return domains.any { d -> h == d || h.endsWith(".$d") }
    }

    /** Desktop Chrome user agent built from the WebView's own version so sites still get a modern engine string. */
    fun desktopUserAgent(defaultUa: String): String {
        val chrome = Regex("Chrome/([0-9.]+)").find(defaultUa)?.groupValues?.get(1) ?: "130.0.0.0"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chrome Safari/537.36"
    }

    fun firstLetter(name: String): String =
        name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "?"
}

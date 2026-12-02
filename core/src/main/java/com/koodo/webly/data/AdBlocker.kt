package com.koodo.webly.data

/** Small built-in list of ad / tracker hosts (subdomains included) plus the site's own extra list. */
object AdBlocker {
    val DEFAULT_HOSTS: Set<String> = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "google-analytics.com",
        "googletagservices.com", "adservice.google.com", "pagead2.googlesyndication.com", "ads.google.com",
        "googletagmanager.com", "app-measurement.com", "adnxs.com", "adsrvr.org", "advertising.com",
        "amazon-adsystem.com", "criteo.com", "criteo.net", "taboola.com", "outbrain.com", "scorecardresearch.com",
        "quantserve.com", "moatads.com", "rubiconproject.com", "pubmatic.com", "openx.net", "casalemedia.com",
        "smartadserver.com", "adform.net", "yieldmo.com", "zedo.com", "media.net", "bidswitch.net",
        "hotjar.com", "mixpanel.com", "segment.io", "fullstory.com", "mouseflow.com", "crazyegg.com",
        "facebook.net", "connect.facebook.net", "ads-twitter.com", "analytics.twitter.com", "ads.linkedin.com",
        "analytics.tiktok.com", "ads.tiktok.com", "branch.io", "appsflyer.com", "adjust.com", "onesignal.com",
        "popads.net", "popcash.net", "propellerads.com", "adsterra.com", "exoclick.com", "trafficjunky.net",
        "mgid.com", "revcontent.com", "sharethrough.com", "teads.tv", "spotxchange.com", "springserve.com",
        "yandex.ru/ads", "an.yandex.ru", "mc.yandex.ru", "adfox.ru", "clarity.ms", "bat.bing.com",
    )

    fun isBlocked(host: String?, extra: List<String>): Boolean {
        if (host == null) return false
        val h = host.lowercase()
        fun match(d: String) = h == d || h.endsWith(".$d")
        return DEFAULT_HOSTS.any { !it.contains('/') && match(it) } || extra.any { match(it) }
    }
}

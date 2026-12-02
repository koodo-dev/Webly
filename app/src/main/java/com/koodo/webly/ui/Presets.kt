package com.koodo.webly.ui

import com.koodo.webly.data.Site

/** One-tap starting points for popular sites (recommended settings included). */
data class SitePreset(val name: String, val url: String, val color: Int, val category: String, val tweak: (Site) -> Site = { it })

val SITE_PRESETS = listOf(
    SitePreset("YouTube", "https://m.youtube.com", 0xFFE53935.toInt(), "Media"),
    SitePreset("WhatsApp", "https://web.whatsapp.com", 0xFF25D366.toInt(), "Social") { it.copy(desktopMode = true, enableZoom = true) },
    SitePreset("Gmail", "https://mail.google.com", 0xFFD93025.toInt(), "Work"),
    SitePreset("Google Maps", "https://www.google.com/maps", 0xFF34A853.toInt(), "Tools"),
    SitePreset("ChatGPT", "https://chatgpt.com", 0xFF10A37F.toInt(), "Tools"),
    SitePreset("Claude", "https://claude.ai", 0xFFD97757.toInt(), "Tools"),
    SitePreset("X", "https://x.com", 0xFF000000.toInt(), "Social"),
    SitePreset("Facebook", "https://m.facebook.com", 0xFF1877F2.toInt(), "Social"),
    SitePreset("Instagram", "https://www.instagram.com", 0xFFC13584.toInt(), "Social"),
    SitePreset("Telegram", "https://web.telegram.org/a/", 0xFF229ED9.toInt(), "Social"),
    SitePreset("Netflix", "https://www.netflix.com", 0xFFE50914.toInt(), "Media") { it.copy(orientation = com.koodo.webly.data.Orientation.LANDSCAPE) },
    SitePreset("Wikipedia", "https://www.wikipedia.org", 0xFF636466.toInt(), "Reading") { it.copy(adBlock = true) },
)

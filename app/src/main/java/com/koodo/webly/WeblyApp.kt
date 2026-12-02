package com.koodo.webly

import android.app.Application
import androidx.core.content.pm.ShortcutManagerCompat
import com.koodo.webly.data.AppSettings
import com.koodo.webly.ui.applyTheme

class WeblyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val settings = AppSettings.get(this)
        applyTheme(settings.theme.value)
        retireLegacyShortcuts(settings)
    }

    /**
     * Older versions opened sites inside Webly through home-screen shortcuts. Webly is now
     * management-only, so those shortcuts are disabled with a hint to create the site's app.
     */
    private fun retireLegacyShortcuts(settings: AppSettings) {
        if (settings.legacyShortcutsCleared) return
        runCatching {
            val pinned = ShortcutManagerCompat.getShortcuts(this, ShortcutManagerCompat.FLAG_MATCH_PINNED).map { it.id }
            if (pinned.isNotEmpty()) ShortcutManagerCompat.disableShortcuts(this, pinned, getString(R.string.shortcut_retired))
            ShortcutManagerCompat.removeAllDynamicShortcuts(this)
        }
        settings.legacyShortcutsCleared = true
    }
}

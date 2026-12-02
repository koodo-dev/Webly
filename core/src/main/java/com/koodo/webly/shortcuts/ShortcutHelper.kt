package com.koodo.webly.shortcuts

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.webly.core.R
import com.koodo.webly.browser.BrowserActivity
import com.koodo.webly.data.AppSettings
import com.koodo.webly.data.Site
import com.koodo.webly.data.SiteRepository

object ShortcutHelper {
    private const val MAX_DYNAMIC = 4

    fun shortcutId(siteId: String) = "site_$siteId"

    fun siteIntent(context: Context, siteId: String): Intent =
        Intent(context, BrowserActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            // Unique data per site: together with documentLaunchMode this gives each site its own task.
            data = Uri.parse("webly://site/$siteId")
            putExtra(BrowserActivity.EXTRA_SITE_ID, siteId)
        }

    private fun build(context: Context, site: Site, rank: Int = 0): ShortcutInfoCompat {
        val repo = SiteRepository.get(context)
        val label = site.name.ifBlank { site.url }
        return ShortcutInfoCompat.Builder(context, shortcutId(site.id))
            .setShortLabel(label.take(25))
            .setLongLabel(label.take(45))
            .setIcon(IconCompat.createWithAdaptiveBitmap(repo.icons.adaptive(site)))
            .setIntent(siteIntent(context, site.id))
            .setActivity(ComponentName(context, AppSettings.get(context).iconStyle.value.aliasName))
            .setRank(rank)
            .build()
    }

    fun isPinSupported(context: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    fun requestPin(context: Context, site: Site): Boolean =
        isPinSupported(context) && ShortcutManagerCompat.requestPinShortcut(context, build(context, site), null)

    /** Pushes new name/icon to already pinned + dynamic shortcuts of this site. */
    fun update(context: Context, site: Site) {
        runCatching { ShortcutManagerCompat.updateShortcuts(context, listOf(build(context, site))) }
    }

    fun updateAll(context: Context) {
        val sites = SiteRepository.get(context).sites.value
        runCatching { ShortcutManagerCompat.updateShortcuts(context, sites.map { build(context, it) }) }
        publishDynamic(context)
    }

    fun onSiteDeleted(context: Context, siteId: String) {
        runCatching {
            val ids = listOf(shortcutId(siteId))
            ShortcutManagerCompat.removeDynamicShortcuts(context, ids)
            ShortcutManagerCompat.disableShortcuts(context, ids, context.getString(R.string.shortcut_site_deleted))
        }
    }

    /** Re-enables a shortcut id in case a site with the same id comes back (e.g. from a backup). */
    fun enable(context: Context, site: Site) {
        runCatching { ShortcutManagerCompat.enableShortcuts(context, listOf(build(context, site))) }
    }

    /** Most used sites appear when long-pressing the launcher icon. */
    fun publishDynamic(context: Context) {
        runCatching {
            val sites = SiteRepository.get(context).sites.value
                .filter { it.openCount > 0 }
                .sortedWith(compareByDescending<Site> { it.openCount }.thenByDescending { it.lastOpened })
                .take(minOf(MAX_DYNAMIC, ShortcutManagerCompat.getMaxShortcutCountPerActivity(context) - 1))
            ShortcutManagerCompat.setDynamicShortcuts(context, sites.mapIndexed { i, s -> build(context, s, i) })
        }
    }
}

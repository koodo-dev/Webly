package com.koodo.weblysite

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import com.koodo.webly.browser.ShellHost
import com.koodo.webly.data.IconType
import com.koodo.webly.data.Site
import com.koodo.webly.data.SiteRepository
import org.json.JSONObject

/** A generated single-site app: its site comes from assets/site.json written by Webly. */
class SiteApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val site = runCatching {
            Site.fromJson(JSONObject(assets.open("site.json").bufferedReader().use { it.readText() }))
        }.getOrNull() ?: return
        seed(site)
        ShellHost.standaloneSiteId = site.id
        // "Site settings" in the floating menu opens this site in the Webly manager.
        ShellHost.openSiteSettings = { ctx, siteId ->
            val i = android.content.Intent()
                .setClassName(MANAGER_PACKAGE, "com.koodo.webly.ui.MainActivity")
                .putExtra("edit_site_id", siteId)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                ctx.startActivity(i)
            } catch (_: Exception) {
                android.widget.Toast.makeText(ctx, com.webly.core.R.string.manager_missing, android.widget.Toast.LENGTH_LONG).show()
            }
        }
    }

    companion object {
        const val MANAGER_PACKAGE = "com.koodo.webly"
    }

    /** Installs the bundled settings on first run and after every update of this app. */
    private fun seed(fromApk: Site) {
        val prefs = getSharedPreferences("standalone", Context.MODE_PRIVATE)
        val version = PackageInfoCompat.getLongVersionCode(packageManager.getPackageInfo(packageName, 0))
        val repo = SiteRepository.get(this)
        val existing = repo.get(fromApk.id)
        if (existing != null && prefs.getLong("seeded_version", -1) == version) return
        if (fromApk.iconType == IconType.IMAGE) {
            runCatching { assets.open("site_icon.png").use { input -> repo.icons.file(fromApk.id).outputStream().use { input.copyTo(it) } } }
        }
        // Keep what the user decided inside this app (permission answers, usage).
        repo.upsert(
            fromApk.copy(
                permissions = existing?.permissions ?: fromApk.permissions,
                openCount = existing?.openCount ?: 0,
                lastOpened = existing?.lastOpened ?: 0,
            ),
        )
        prefs.edit { putLong("seeded_version", version) }
    }
}

package com.koodo.webly.apk

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.koodo.webly.data.ActivityLog
import com.koodo.webly.data.IconType
import com.koodo.webly.data.LogEvent
import com.koodo.webly.data.Site
import com.koodo.webly.data.SiteRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppStatus { NOT_BUILT, NOT_INSTALLED, UPDATE_AVAILABLE, UP_TO_DATE }

/** Android side of APK generation: gathers the site's data, builds the APK and installs it. */
object SiteAppBuilder {
    const val KEY_FILE = "site_signer.zip"

    fun keyFile(context: Context) = File(context.filesDir, KEY_FILE)

    fun packageName(site: Site) = ApkGenerator.packageNameFor(site.id)

    fun isInstalled(context: Context, site: Site): Boolean = installedVersion(context, site) != null

    /** versionName of the installed generated app, or null if it isn't installed. */
    fun installedVersion(context: Context, site: Site): String? = runCatching {
        context.packageManager.getPackageInfo(packageName(site), 0).versionName ?: ""
    }.getOrNull()

    fun status(site: Site, installedVersion: String?): AppStatus = when {
        installedVersion == null && !site.isBuilt -> AppStatus.NOT_BUILT
        installedVersion == null -> AppStatus.NOT_INSTALLED
        site.needsRebuild || (site.builtVersionName.isNotEmpty() && installedVersion != site.builtVersionName) -> AppStatus.UPDATE_AVAILABLE
        else -> AppStatus.UP_TO_DATE
    }

    fun uninstall(context: Context, site: Site) {
        ActivityLog.get(context).add(LogEvent.UNINSTALL_STARTED, site.name)
        context.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${packageName(site)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun openAppInfo(context: Context, site: Site) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${packageName(site)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Builds (and signs) the app for [site]. Slow: call off the main thread. */
    fun build(context: Context, site: Site): File {
        val repo = SiteRepository.get(context)
        val dir = File(context.cacheDir, "apks").apply { mkdirs() }
        dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 3_600_000 }?.forEach { it.delete() }
        val template = File(dir, "template-${site.id}.tmp")
        context.assets.open("template/siteapp.apk").use { input -> template.outputStream().use { input.copyTo(it) } }
        val placeholder = context.assets.open("template/placeholder_icon.png").use { it.readBytes() }

        val launcherIcon = png(repo.icons.adaptive(site))
        val siteIcon = repo.icons.file(site.id).takeIf { site.iconType == IconType.IMAGE && it.exists() }?.readBytes()
        val json = site.copy(openCount = 0, lastOpened = 0).toJson().toString()
        val versionCode = ApkGenerator.versionCodeNow()
        val versionName = SimpleDateFormat("yyyy.MM.dd.HHmm", Locale.US).format(Date())

        val safeName = site.name.replace(Regex("[^\\p{L}\\p{N}._-]+"), "_").trim('_').ifBlank { "site" }.take(40)
        val out = File(dir, "$safeName-${site.id.take(6)}.apk")
        try {
            ApkGenerator.generate(
                template, placeholder,
                SiteApkSpec(packageName(site), site.name.ifBlank { site.url }, versionCode, versionName, launcherIcon, json, siteIcon),
                SigningKey.loadOrCreate(keyFile(context)),
                out,
            )
        } finally {
            template.delete()
        }
        repo.update(site.id) { it.copy(lastBuiltAt = System.currentTimeMillis(), builtHash = site.configHash(), builtVersionName = versionName) }
        ActivityLog.get(context).add(LogEvent.BUILT, site.name)
        return out
    }

    private fun png(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    fun canInstall(context: Context) = context.packageManager.canRequestPackageInstalls()

    /** Opens Android's "Install unknown apps" switch for Webly. */
    fun openInstallPermissionSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /** Hands the APK to the system installer (first install or update). */
    fun install(context: Context, apk: File): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityLog.get(context).add(LogEvent.INSTALL_STARTED, apk.nameWithoutExtension)
        return try {
            context.startActivity(intent); true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    fun launch(context: Context, site: Site): Boolean {
        val i = context.packageManager.getLaunchIntentForPackage(packageName(site)) ?: return false
        context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return true
    }
}

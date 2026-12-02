package com.koodo.webly.data

import org.json.JSONArray
import org.json.JSONObject

enum class Orientation { AUTO, PORTRAIT, LANDSCAPE }
enum class DarkMode { FOLLOW_SYSTEM, LIGHT, DARK }
enum class CacheMode { DEFAULT, CACHE_FIRST, NO_CACHE }
enum class BackBehavior { WEBVIEW_HISTORY, EXIT }
enum class IconType { LETTER, IMAGE }

/** Runtime permissions a page may ask for. Decisions are remembered per site. */
enum class SitePermission { CAMERA, MICROPHONE, LOCATION, NOTIFICATIONS }
enum class PermissionDecision { ASK, ALLOW, DENY }

/** A saved website profile. Persisted as JSON; every field has a default so old files keep loading. */
data class Site(
    val id: String,
    val name: String,
    val url: String,
    val iconType: IconType = IconType.LETTER,
    val iconColor: Int = DEFAULT_COLOR,
    val iconVersion: Long = 0,
    val themeColor: Int = DEFAULT_COLOR,
    val statusBarColor: Int = DEFAULT_COLOR,
    val navigationBarColor: Int = 0xFF000000.toInt(),
    val fullscreen: Boolean = false,
    val orientation: Orientation = Orientation.AUTO,
    val keepScreenOn: Boolean = false,
    val darkMode: DarkMode = DarkMode.FOLLOW_SYSTEM,
    val pullToRefresh: Boolean = true,
    val showProgressBar: Boolean = true,
    val openExternalLinksOutside: Boolean = true,
    val allowedDomains: List<String> = emptyList(),
    val desktopMode: Boolean = false,
    val userAgent: String = "",
    val enableZoom: Boolean = true,
    val enableTextSelection: Boolean = true,
    val javascript: Boolean = true,
    val domStorage: Boolean = true,
    val cacheMode: CacheMode = CacheMode.DEFAULT,
    val fileUpload: Boolean = true,
    val downloads: Boolean = true,
    val permissions: Map<SitePermission, PermissionDecision> = emptyMap(),
    val backBehavior: BackBehavior = BackBehavior.WEBVIEW_HISTORY,
    val doubleTapBackToExit: Boolean = false,
    val customCss: String = "",
    val customJs: String = "",
    val isolatedSession: Boolean = false,
    val showFloatingButton: Boolean = true,
    val openCount: Int = 0,
    val lastOpened: Long = 0,
    // Organisation
    val category: String = "",
    val createdAt: Long = 0,
    // Privacy & security (apply inside the generated app)
    val lockEnabled: Boolean = false,
    val lockBiometric: Boolean = true,
    val lockTimeoutSec: Int = 0,
    val blockScreenshots: Boolean = false,
    val clearDataOnExit: Boolean = false,
    val adBlock: Boolean = false,
    val blockedDomains: List<String> = emptyList(),
    // Reading
    val textZoom: Int = 100,
    val autoRefreshMinutes: Int = 0,
    // Last APK build (managed by Webly)
    val lastBuiltAt: Long = 0,
    val builtHash: String = "",
    val builtVersionName: String = "",
) {
    /** Fingerprint of everything that ends up inside the generated app. */
    fun configHash(): String {
        val json = copy(openCount = 0, lastOpened = 0, lastBuiltAt = 0, builtHash = "", builtVersionName = "", createdAt = 0).toJson().toString()
        return java.security.MessageDigest.getInstance("SHA-1").digest(json.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    val isBuilt: Boolean get() = lastBuiltAt > 0

    /** The generated app is older than the current settings. */
    val needsRebuild: Boolean get() = isBuilt && builtHash != configHash()

    fun permission(p: SitePermission): PermissionDecision = permissions[p] ?: PermissionDecision.ASK

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("url", url)
        put("iconType", iconType.name); put("iconColor", iconColor); put("iconVersion", iconVersion)
        put("themeColor", themeColor); put("statusBarColor", statusBarColor)
        put("navigationBarColor", navigationBarColor)
        put("fullscreen", fullscreen); put("orientation", orientation.name)
        put("keepScreenOn", keepScreenOn); put("darkMode", darkMode.name)
        put("pullToRefresh", pullToRefresh); put("showProgressBar", showProgressBar)
        put("openExternalLinksOutside", openExternalLinksOutside)
        put("allowedDomains", JSONArray(allowedDomains))
        put("desktopMode", desktopMode); put("userAgent", userAgent)
        put("enableZoom", enableZoom); put("enableTextSelection", enableTextSelection)
        put("javascript", javascript); put("domStorage", domStorage)
        put("cacheMode", cacheMode.name); put("fileUpload", fileUpload); put("downloads", downloads)
        put("permissions", JSONObject().apply { permissions.forEach { (k, v) -> put(k.name, v.name) } })
        put("backBehavior", backBehavior.name); put("doubleTapBackToExit", doubleTapBackToExit)
        put("customCss", customCss); put("customJs", customJs)
        put("isolatedSession", isolatedSession); put("showFloatingButton", showFloatingButton)
        put("openCount", openCount); put("lastOpened", lastOpened)
        put("category", category); put("createdAt", createdAt)
        put("lockEnabled", lockEnabled); put("lockBiometric", lockBiometric); put("lockTimeoutSec", lockTimeoutSec)
        put("blockScreenshots", blockScreenshots); put("clearDataOnExit", clearDataOnExit)
        put("adBlock", adBlock); put("blockedDomains", JSONArray(blockedDomains))
        put("textZoom", textZoom); put("autoRefreshMinutes", autoRefreshMinutes)
        put("lastBuiltAt", lastBuiltAt); put("builtHash", builtHash); put("builtVersionName", builtVersionName)
    }

    companion object {
        const val DEFAULT_COLOR: Int = 0xFF041D52.toInt()

        fun fromJson(o: JSONObject): Site {
            val d = Site(id = o.getString("id"), name = o.optString("name"), url = o.optString("url"))
            val perms = mutableMapOf<SitePermission, PermissionDecision>()
            o.optJSONObject("permissions")?.let { p ->
                p.keys().forEach { k ->
                    val perm = enumOrNull<SitePermission>(k)
                    val dec = enumOrNull<PermissionDecision>(p.optString(k))
                    if (perm != null && dec != null) perms[perm] = dec
                }
            }
            val domains = strings(o.optJSONArray("allowedDomains"))
            return d.copy(
                iconType = enumOr(o, "iconType", d.iconType),
                iconColor = o.optInt("iconColor", d.iconColor),
                iconVersion = o.optLong("iconVersion", d.iconVersion),
                themeColor = o.optInt("themeColor", d.themeColor),
                statusBarColor = o.optInt("statusBarColor", d.statusBarColor),
                navigationBarColor = o.optInt("navigationBarColor", d.navigationBarColor),
                fullscreen = o.optBoolean("fullscreen", d.fullscreen),
                orientation = enumOr(o, "orientation", d.orientation),
                keepScreenOn = o.optBoolean("keepScreenOn", d.keepScreenOn),
                darkMode = enumOr(o, "darkMode", d.darkMode),
                pullToRefresh = o.optBoolean("pullToRefresh", d.pullToRefresh),
                showProgressBar = o.optBoolean("showProgressBar", d.showProgressBar),
                openExternalLinksOutside = o.optBoolean("openExternalLinksOutside", d.openExternalLinksOutside),
                allowedDomains = domains,
                desktopMode = o.optBoolean("desktopMode", d.desktopMode),
                userAgent = o.optString("userAgent", d.userAgent),
                enableZoom = o.optBoolean("enableZoom", d.enableZoom),
                enableTextSelection = o.optBoolean("enableTextSelection", d.enableTextSelection),
                javascript = o.optBoolean("javascript", d.javascript),
                domStorage = o.optBoolean("domStorage", d.domStorage),
                cacheMode = enumOr(o, "cacheMode", d.cacheMode),
                fileUpload = o.optBoolean("fileUpload", d.fileUpload),
                downloads = o.optBoolean("downloads", d.downloads),
                permissions = perms,
                backBehavior = enumOr(o, "backBehavior", d.backBehavior),
                doubleTapBackToExit = o.optBoolean("doubleTapBackToExit", d.doubleTapBackToExit),
                customCss = o.optString("customCss", d.customCss),
                customJs = o.optString("customJs", d.customJs),
                isolatedSession = o.optBoolean("isolatedSession", d.isolatedSession),
                showFloatingButton = o.optBoolean("showFloatingButton", d.showFloatingButton),
                openCount = o.optInt("openCount", d.openCount),
                lastOpened = o.optLong("lastOpened", d.lastOpened),
                category = o.optString("category", d.category),
                createdAt = o.optLong("createdAt", d.createdAt),
                lockEnabled = o.optBoolean("lockEnabled", d.lockEnabled),
                lockBiometric = o.optBoolean("lockBiometric", d.lockBiometric),
                lockTimeoutSec = o.optInt("lockTimeoutSec", d.lockTimeoutSec),
                blockScreenshots = o.optBoolean("blockScreenshots", d.blockScreenshots),
                clearDataOnExit = o.optBoolean("clearDataOnExit", d.clearDataOnExit),
                adBlock = o.optBoolean("adBlock", d.adBlock),
                blockedDomains = strings(o.optJSONArray("blockedDomains")),
                textZoom = o.optInt("textZoom", d.textZoom).coerceIn(50, 300),
                autoRefreshMinutes = o.optInt("autoRefreshMinutes", d.autoRefreshMinutes).coerceAtLeast(0),
                lastBuiltAt = o.optLong("lastBuiltAt", d.lastBuiltAt),
                builtHash = o.optString("builtHash", d.builtHash),
                builtVersionName = o.optString("builtVersionName", d.builtVersionName),
            )
        }

        fun listToJson(sites: List<Site>): JSONObject = JSONObject().apply {
            put("version", 1)
            put("sites", JSONArray().apply { sites.forEach { put(it.toJson()) } })
        }

        fun listFromJson(o: JSONObject): List<Site> {
            val arr = o.optJSONArray("sites") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.let { runCatching { fromJson(it) }.getOrNull() }
            }
        }

        private fun strings(a: JSONArray?): List<String> =
            a?.let { (0 until it.length()).map { i -> it.optString(i) }.filter { s -> s.isNotBlank() } } ?: emptyList()

        private inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? =
            enumValues<E>().firstOrNull { it.name == name }

        private inline fun <reified E : Enum<E>> enumOr(o: JSONObject, key: String, def: E): E =
            enumOrNull<E>(o.optString(key)) ?: def
    }
}

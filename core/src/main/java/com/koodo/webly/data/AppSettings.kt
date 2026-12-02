package com.koodo.webly.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class AppTheme { SYSTEM, LIGHT, DARK }
enum class SortMode { CUSTOM, NAME, NEWEST, STATUS }
enum class AppLanguage(val tag: String) { SYSTEM(""), ARABIC("ar"), ENGLISH("en") }

/** Launcher icon styles, each backed by an <activity-alias> in the manifest. */
enum class LauncherIconStyle(val aliasName: String) {
    CLASSIC("com.koodo.webly.LauncherClassic"),
    DARK("com.koodo.webly.LauncherDark"),
    SUNSET("com.koodo.webly.LauncherSunset"),
}

class AppSettings private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(enumValue(prefs.getString("theme", null), AppTheme.SYSTEM))
    val theme: StateFlow<AppTheme> = _theme

    private val _defaultSite = MutableStateFlow(prefs.getString("default_site", null))
    val defaultSiteId: StateFlow<String?> = _defaultSite

    private val _iconStyle = MutableStateFlow(enumValue(prefs.getString("icon_style", null), LauncherIconStyle.CLASSIC))
    val iconStyle: StateFlow<LauncherIconStyle> = _iconStyle

    private val _sort = MutableStateFlow(enumValue(prefs.getString("sort", null), SortMode.CUSTOM))
    val sortMode: StateFlow<SortMode> = _sort
    fun setSortMode(m: SortMode) { prefs.edit { putString("sort", m.name) }; _sort.value = m }

    var legacyShortcutsCleared: Boolean
        get() = prefs.getBoolean("legacy_shortcuts_cleared", false)
        set(v) = prefs.edit { putBoolean("legacy_shortcuts_cleared", v) }

    fun setTheme(t: AppTheme) { prefs.edit { putString("theme", t.name) }; _theme.value = t }
    fun setDefaultSite(id: String?) { prefs.edit { putString("default_site", id) }; _defaultSite.value = id }
    fun setIconStyle(s: LauncherIconStyle) { prefs.edit { putString("icon_style", s.name) }; _iconStyle.value = s }

    var fabX: Float
        get() = prefs.getFloat("fab_x", -1f)
        set(v) = prefs.edit { putFloat("fab_x", v) }
    var fabY: Float
        get() = prefs.getFloat("fab_y", -1f)
        set(v) = prefs.edit { putFloat("fab_y", v) }

    fun reset() {
        prefs.edit { clear() }
        _theme.value = AppTheme.SYSTEM; _defaultSite.value = null; _iconStyle.value = LauncherIconStyle.CLASSIC
        _sort.value = SortMode.CUSTOM
    }

    companion object {
        @Volatile private var instance: AppSettings? = null
        fun get(context: Context): AppSettings =
            instance ?: synchronized(this) { instance ?: AppSettings(context).also { instance = it } }

        private inline fun <reified E : Enum<E>> enumValue(name: String?, def: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: def
    }
}

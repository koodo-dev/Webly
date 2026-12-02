package com.koodo.webly.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koodo.webly.R
import com.koodo.webly.data.ActivityLog
import com.koodo.webly.data.AppSettings
import com.koodo.webly.data.LogEvent
import com.koodo.webly.data.SiteRepository
import com.koodo.webly.data.SiteTransfer
import com.koodo.webly.lock.LockManager
import com.koodo.webly.lock.LockView

private class NavItem(val screen: Screen, val icon: androidx.compose.ui.graphics.vector.ImageVector, val label: Int, val tag: String)

@Composable
private fun BottomNav(current: Screen, onSelect: (Screen) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest, tonalElevation = 0.dp) {
        val items: List<NavItem> = listOf(
            NavItem(Screen.Sites, Icons.Outlined.Dashboard, R.string.nav_sites, "nav_sites"),
            NavItem(Screen.Log, Icons.Outlined.History, R.string.activity_log, "open_log"),
            NavItem(Screen.Settings, Icons.Outlined.Settings, R.string.app_settings, "open_settings"),
        )
        items.forEach { item ->
            NavigationBarItem(
                selected = current == item.screen,
                onClick = { onSelect(item.screen) },
                icon = { Icon(item.icon, null) },
                label = { Text(stringResource(item.label)) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier.padding(horizontal = WeblyDesign.small).testTag(item.tag),
            )
        }
    }
}

sealed interface Screen {
    data object Sites : Screen
    data class Editor(val siteId: String?) : Screen
    data object Settings : Screen
    data object Log : Screen
}

/**
 * Webly is a management app only: it never shows websites itself. Sites run as their own
 * generated apps; here you add, configure, build, update and organise them.
 */
class MainActivity : AppCompatActivity() {

    private var screen by mutableStateOf<Screen>(Screen.Sites)
    /** Editor opened from a site app's floating menu: closing it returns there. */
    private var editorFromSite = false
    private var locked by mutableStateOf(false)
    private lateinit var lock: LockManager
    private var showSplash by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = SiteRepository.get(this)
        val settings = AppSettings.get(this)
        lock = LockManager(this, "manager")
        applySecureFlag()

        if (savedInstanceState == null) {
            handleIntent(intent)
            showSplash = intent.action == Intent.ACTION_MAIN && !lock.shouldLock()
        } else {
            screen = when (val id = savedInstanceState.getString(STATE_SCREEN)) {
                null, "sites" -> Screen.Sites
                "settings" -> Screen.Settings
                "log" -> Screen.Log
                "new" -> Screen.Editor(null)
                else -> Screen.Editor(id)
            }
            editorFromSite = savedInstanceState.getBoolean(STATE_FROM_SITE)
        }

        setContent {
            val theme by settings.theme.collectAsStateWithLifecycle()
            WeblyTheme(theme) {
                val lightSurface = MaterialTheme.colorScheme.background.luminance() > 0.5f
                val useDarkSystemIcons = !locked && (showSplash || lightSurface)
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = useDarkSystemIcons
                        isAppearanceLightNavigationBars = useDarkSystemIcons
                    }
                }
                if (locked) {
                    BackHandler { moveTaskToBack(true) }
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            LockView(this, lock, LockView.Mode.UNLOCK, getString(R.string.app_name), getColor(R.color.brand)) { ok ->
                                if (ok) locked = false
                            }
                        },
                    )
                    return@WeblyTheme
                }
                val nav: @Composable () -> Unit = { BottomNav(screen) { screen = it } }
                AnimatedContent(
                    targetState = if (showSplash) null else screen,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                    label = "Screen change",
                ) { s ->
                    when (s) {
                        null -> SplashScreen { showSplash = false }
                        Screen.Sites -> SitesScreen(
                            repo = repo,
                            settings = settings,
                            onEdit = { screen = Screen.Editor(it) },
                            onAdd = { screen = Screen.Editor(null) },
                            onLog = { screen = Screen.Log },
                            onLockNow = if (lock.hasPin) ({ lock.lockNow(); locked = true }) else null,
                            bottomBar = nav,
                        )
                        is Screen.Editor -> {
                            BackHandler { closeEditor() }
                            EditorScreen(repo = repo, siteId = s.siteId, onClose = { closeEditor() })
                        }
                        Screen.Settings -> {
                            BackHandler { screen = Screen.Sites }
                            SettingsScreen(repo = repo, settings = settings, lock = lock, onLockChanged = { applySecureFlag() }, bottomBar = nav)
                        }
                        Screen.Log -> {
                            BackHandler { screen = Screen.Sites }
                            LogScreen(bottomBar = nav)
                        }
                    }
                }
            }
        }
    }

    /** Hide the manager's content from Recents/screenshots while app lock is on. */
    fun applySecureFlag() {
        if (lock.hasPin) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!lock.hasPin)
    }

    override fun onStart() {
        super.onStart()
        if (lock.shouldLock()) {
            showSplash = false
            locked = true
        }
    }

    override fun onStop() {
        lock.onBackground()
        super.onStop()
    }

    private fun closeEditor() {
        if (editorFromSite) {
            editorFromSite = false
            screen = Screen.Sites
            moveTaskToBack(true)
        } else screen = Screen.Sites
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        showSplash = false
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val editId = intent?.getStringExtra(EXTRA_EDIT_SITE)
        when {
            editId != null -> { screen = Screen.Editor(editId); editorFromSite = true }
            intent?.action == Intent.ACTION_SEND -> importShared(intent.getStringExtra(Intent.EXTRA_TEXT))
            intent?.action == ACTION_MANAGE -> { screen = Screen.Sites; editorFromSite = false }
        }
    }

    /** A site shared from another Webly ("Share settings") arrives as text. */
    private fun importShared(text: String?) {
        val site = text?.let { SiteTransfer.decode(it) }
        if (site == null) {
            Toast.makeText(this, R.string.import_link_invalid, Toast.LENGTH_LONG).show()
            return
        }
        val repo = SiteRepository.get(this)
        val copy = site.copy(id = repo.newId(), createdAt = System.currentTimeMillis(), lastBuiltAt = 0, builtHash = "", builtVersionName = "")
        repo.upsert(copy)
        ActivityLog.get(this).add(LogEvent.IMPORTED, copy.name)
        screen = Screen.Editor(copy.id)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(
            STATE_SCREEN,
            when (val s = screen) {
                Screen.Sites -> "sites"
                Screen.Settings -> "settings"
                Screen.Log -> "log"
                is Screen.Editor -> s.siteId ?: "new"
            },
        )
        outState.putBoolean(STATE_FROM_SITE, editorFromSite)
    }

    companion object {
        const val ACTION_MANAGE = "com.koodo.webly.MANAGE_SITES"
        const val EXTRA_EDIT_SITE = "edit_site_id"
        private const val STATE_SCREEN = "screen"
        private const val STATE_FROM_SITE = "from_site"
    }
}

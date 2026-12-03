package com.koodo.webly.browser

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.DownloadManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Base64
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.PopupMenu
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import androidx.core.net.toUri
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.webly.core.R
import com.koodo.webly.data.AppSettings
import com.koodo.webly.data.AdBlocker
import com.koodo.webly.data.BackBehavior
import com.koodo.webly.data.CacheMode
import com.koodo.webly.data.DarkMode
import com.koodo.webly.data.Orientation
import com.koodo.webly.data.PermissionDecision
import com.koodo.webly.data.Site
import com.koodo.webly.data.SitePermission
import com.koodo.webly.data.SiteRepository
import com.koodo.webly.data.UrlUtils
import com.koodo.webly.lock.LockManager
import com.koodo.webly.lock.LockView
import com.koodo.webly.shortcuts.ShortcutHelper
import org.json.JSONObject
import java.io.File

/**
 * Shows one site full-screen like a native app. Each site runs in its own task
 * (documentLaunchMode=intoExisting + unique data URI), so several sites can be open at once.
 */
class BrowserActivity : AppCompatActivity() {

    private lateinit var repo: SiteRepository
    private lateinit var site: Site

    private lateinit var root: FrameLayout
    private lateinit var statusScrim: View
    private lateinit var navScrim: View
    private lateinit var content: FrameLayout
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var progress: ProgressBar
    private lateinit var offlineView: LinearLayout
    private lateinit var offlineMessage: TextView
    private lateinit var fab: ImageButton
    private lateinit var fullscreenContainer: FrameLayout
    lateinit var webView: WebView
        private set

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var mainFrameError = false
    private var lastBackPress = 0L
    private lateinit var lock: LockManager
    private var lockView: LockView? = null
    private var signInPrompt: AlertDialog? = null
    private val refreshHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val autoRefresh = object : Runnable {
        override fun run() {
            if (!offlineShown && customView == null) webView.reload()
            scheduleAutoRefresh()
        }
    }
    @VisibleForTesting @Volatile var blockedRequests = 0
        private set
    @VisibleForTesting val isLockShown: Boolean get() = lockView != null
    private var skipStateSave = false

    // Test hooks
    @VisibleForTesting @Volatile var pageLoadedOk = false
        private set
    @VisibleForTesting @Volatile var offlineShown = false
        private set
    @VisibleForTesting val currentSiteId: String get() = site.id

    private var pendingPermissionResult: ((Map<String, Boolean>) -> Unit)? = null
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val cb = pendingPermissionResult
        pendingPermissionResult = null
        cb?.invoke(res)
    }

    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var cameraUri: Uri? = null
    private val fileChooserLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val cb = fileCallback ?: return@registerForActivityResult
        fileCallback = null
        var uris: Array<Uri>? = null
        if (res.resultCode == RESULT_OK) {
            val data = res.data
            val clip = data?.clipData
            uris = when {
                clip != null && clip.itemCount > 0 -> Array(clip.itemCount) { clip.getItemAt(it).uri }
                data?.data != null -> arrayOf(data.data!!)
                else -> cameraUri?.takeIf { cameraFileHasContent() }?.let { arrayOf(it) }
            }
        }
        cb.onReceiveValue(uris)
        cameraUri = null
    }

    private var cameraFile: File? = null
    private fun cameraFileHasContent() = (cameraFile?.length() ?: 0L) > 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        repo = SiteRepository.get(this)
        val siteId = siteIdFrom(intent)
        val loaded = repo.get(siteId)
        if (loaded == null) {
            super.onCreate(savedInstanceState)
            Toast.makeText(this, R.string.site_not_found, Toast.LENGTH_LONG).show()
            finishAndRemoveTask()
            return
        }
        site = loaded
        delegate.localNightMode = when (site.darkMode) {
            DarkMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            DarkMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            DarkMode.FOLLOW_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (site.blockScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (site.lockEnabled && Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        lock = LockManager(this, "site")
        if (site.lockEnabled) {
            lock.biometricEnabled = site.lockBiometric
            lock.timeoutSec = site.lockTimeoutSec
        } else if (lock.hasPin) {
            lock.clearPin() // lock was turned off in Webly
        }
        buildLayout()
        applyWindowOptions()
        applyTaskDescription()
        setupWebView()

        val restored = savedInstanceState?.getBundle(STATE_WEBVIEW)?.let { webView.restoreState(it) } != null
        if (!restored) {
            webView.loadUrl(site.url)
            if (savedInstanceState == null) {
                repo.recordOpen(site.id)
                if (!ShellHost.isStandalone) {
                    ShortcutHelper.publishDynamic(this)
                    ShortcutManagerReport.reportUsed(this, site.id)
                }
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = onBack()
        })
    }

    private fun siteIdFrom(i: Intent?): String? =
        i?.getStringExtra(EXTRA_SITE_ID) ?: i?.data?.takeIf { it.scheme == "webly" }?.lastPathSegment
            ?: ShellHost.standaloneSiteId

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val id = siteIdFrom(intent)
        if (id != null && id != site.id) {
            // Shouldn't happen with document tasks, but handle gracefully.
            setIntent(intent)
            recreate()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!::site.isInitialized) return
        val fresh = repo.get(site.id)
        if (fresh == null) {
            Toast.makeText(this, R.string.site_not_found, Toast.LENGTH_LONG).show()
            finishAndRemoveTask()
            return
        }
        // Settings were edited (e.g. via the floating menu) → rebuild with the new options.
        if (fresh.copy(openCount = 0, lastOpened = 0) != site.copy(openCount = 0, lastOpened = 0)) {
            // A new home URL or a new session profile means starting fresh instead of restoring the page.
            skipStateSave = fresh.url != site.url || fresh.isolatedSession != site.isolatedSession
            site = fresh
            recreate()
            return
        }
        scheduleAutoRefresh()
    }

    override fun onStart() {
        super.onStart()
        if (::site.isInitialized && site.lockEnabled) {
            if (!lock.hasPin) showLock(LockView.Mode.SET)
            else if (lock.shouldLock()) showLock(LockView.Mode.UNLOCK)
        }
    }

    override fun onStop() {
        if (::lock.isInitialized) lock.onBackground()
        super.onStop()
    }

    override fun onPause() {
        refreshHandler.removeCallbacks(autoRefresh)
        super.onPause()
    }

    private fun scheduleAutoRefresh() {
        refreshHandler.removeCallbacks(autoRefresh)
        if (site.autoRefreshMinutes > 0) refreshHandler.postDelayed(autoRefresh, site.autoRefreshMinutes * 60_000L)
    }

    private fun showLock(mode: LockView.Mode) {
        if (lockView != null) return
        signInPrompt?.dismiss()
        val title = if (mode == LockView.Mode.SET) getString(R.string.lock_create_title, site.name) else site.name
        val v = LockView(this, lock, mode, title, accentColor(), repo.icons.load(site, 192)) { ok ->
            if (ok) hideLock()
        }
        lockView = v
        root.addView(v, FrameLayout.LayoutParams(-1, -1))
        ViewCompat.requestApplyInsets(root)
    }

    private fun hideLock() {
        lockView?.let { root.removeView(it) }
        lockView = null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::webView.isInitialized && !skipStateSave) {
            val b = Bundle()
            webView.saveState(b)
            outState.putBundle(STATE_WEBVIEW, b)
        }
    }

    override fun onDestroy() {
        refreshHandler.removeCallbacks(autoRefresh)
        signInPrompt?.dismiss()
        if (::site.isInitialized && site.clearDataOnExit && isFinishing && ::webView.isInitialized) {
            webView.clearHistory()
            runCatching { clearSiteData(this, site) }
        }
        if (::webView.isInitialized) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    // ---------------------------------------------------------------- layout

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun buildLayout() {
        root = FrameLayout(this)
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        statusScrim = View(this).apply { setBackgroundColor(site.statusBarColor) }
        navScrim = View(this).apply { setBackgroundColor(site.navigationBarColor) }
        content = FrameLayout(this)
        column.addView(statusScrim, LinearLayout.LayoutParams(-1, 0))
        column.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        column.addView(navScrim, LinearLayout.LayoutParams(-1, 0))
        root.addView(column, FrameLayout.LayoutParams(-1, -1))

        webView = WebView(this)
        swipe = SwipeRefreshLayout(this).apply {
            addView(webView, ViewGroup.LayoutParams(-1, -1))
            setColorSchemeColors(site.themeColor)
            setOnRefreshListener { webView.reload() }
            setOnChildScrollUpCallback { _, _ -> webView.scrollY > 0 }
            isEnabled = site.pullToRefresh
        }
        content.addView(swipe, FrameLayout.LayoutParams(-1, -1))

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(accentColor())
            isVisible = false
        }
        content.addView(progress, FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP))

        offlineView = buildOfflineView()
        content.addView(offlineView, FrameLayout.LayoutParams(-1, -1))

        fab = buildFab()
        content.addView(fab, FrameLayout.LayoutParams(dp(48), dp(48)))
        fab.isVisible = site.showFloatingButton
        content.post { positionFab() }

        fullscreenContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            isVisible = false
        }
        root.addView(fullscreenContainer, FrameLayout.LayoutParams(-1, -1))

        setContentView(root)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val full = site.fullscreen
            statusScrim.updateLayoutParams { height = if (full) 0 else bars.top }
            navScrim.updateLayoutParams { height = if (full) 0 else bars.bottom }
            column.updatePadding(left = if (full) 0 else bars.left, right = if (full) 0 else bars.right)
            val bottomExtra = if (full) ime.bottom else (ime.bottom - bars.bottom).coerceAtLeast(0)
            content.updatePadding(bottom = bottomExtra)
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun accentColor(): Int = site.themeColor or 0xFF000000.toInt()

    private val interfaceFont by lazy { runCatching { androidx.core.content.res.ResourcesCompat.getFont(this, R.font.webly_body_font) }.getOrNull() }

    private fun buildOfflineView(): LinearLayout {
        val bg = if (isNightTheme()) 0xFF121212.toInt() else Color.WHITE
        val fg = if (isNightTheme()) Color.WHITE else 0xFF202124.toInt()
        return LinearLayout(this).apply {
            id = R.id.offline_view
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(bg)
            isClickable = true
            setPadding(dp(32), dp(32), dp(32), dp(32))
            isVisible = false
            addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_offline)
                imageTintList = ColorStateList.valueOf(accentColor())
            }, LinearLayout.LayoutParams(dp(72), dp(72)))
            addView(TextView(context).apply {
                setText(R.string.offline_title)
                typeface = interfaceFont?.let { android.graphics.Typeface.create(it, android.graphics.Typeface.BOLD) }
                textSize = 22f
                setTextColor(fg)
                gravity = Gravity.CENTER
                setPadding(0, dp(16), 0, dp(8))
            })
            offlineMessage = TextView(context).apply {
                setText(R.string.offline_message)
                typeface = interfaceFont
                textSize = 15f
                setTextColor(ColorUtils.setAlphaComponent(fg, 180))
                gravity = Gravity.CENTER
            }
            addView(offlineMessage)
            addView(Button(context).apply {
                id = R.id.offline_retry
                setText(R.string.retry)
                typeface = interfaceFont
                isAllCaps = false
                textSize = 16f
                background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setColor(accentColor()) }
                setPadding(dp(28), dp(10), dp(28), dp(10))
                setTextColor(if (ColorUtils.calculateLuminance(accentColor()) > 0.6) Color.BLACK else Color.WHITE)
                setOnClickListener { retry() }
            }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(24) })
        }
    }

    private fun isNightTheme(): Boolean =
        (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES

    @SuppressLint("ClickableViewAccessibility")
    private fun buildFab(): ImageButton = ImageButton(this).apply {
        id = R.id.site_fab
        contentDescription = getString(R.string.site_menu)
        setImageResource(R.drawable.ic_more)
        imageTintList = ColorStateList.valueOf(if (ColorUtils.calculateLuminance(accentColor()) > 0.6) Color.BLACK else Color.WHITE)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(accentColor(), 215))
        }
        elevation = dp(6).toFloat()
        alpha = 0.85f
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f; var downY = 0f; var startX = 0f; var startY = 0f; var dragging = false
        setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY; startX = v.x; startY = v.y; dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!dragging && (dx * dx + dy * dy) > slop * slop) dragging = true
                    if (dragging) {
                        v.x = (startX + dx).coerceIn(0f, (content.width - v.width).toFloat())
                        v.y = (startY + dy).coerceIn(0f, (content.height - v.height).toFloat())
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        val s = AppSettings.get(context)
                        s.fabX = v.x / (content.width - v.width).coerceAtLeast(1)
                        s.fabY = v.y / (content.height - v.height).coerceAtLeast(1)
                    } else v.performClick()
                }
            }
            true
        }
        setOnClickListener { showSiteMenu(it) }
    }

    private fun positionFab() {
        val s = AppSettings.get(this)
        val maxX = (content.width - fab.width).toFloat()
        val maxY = (content.height - fab.height).toFloat()
        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        fab.x = if (s.fabX in 0f..1f) s.fabX * maxX else if (rtl) dp(12).toFloat() else maxX - dp(12)
        fab.y = if (s.fabY in 0f..1f) s.fabY * maxY else maxY * 0.75f
    }

    private fun showSiteMenu(anchor: View) {
        val menu = PopupMenu(this, anchor)
        menu.menuInflater.inflate(R.menu.site_menu, menu.menu)
        menu.menu.findItem(R.id.action_site_settings).isVisible = ShellHost.openSiteSettings != null
        menu.menu.findItem(R.id.action_manager).isVisible = ShellHost.openManager != null
        menu.menu.findItem(R.id.action_lock_now).isVisible = site.lockEnabled && lock.hasPin
        menu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_reload -> retry()
                R.id.action_home -> { hideOffline(); webView.loadUrl(site.url) }
                R.id.action_share -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, webView.url ?: site.url)
                    putExtra(Intent.EXTRA_SUBJECT, webView.title ?: site.name)
                }, getString(R.string.share_link)))
                R.id.action_external -> openExternal(webView.url ?: site.url)
                R.id.action_copy_link -> {
                    val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("link", webView.url ?: site.url))
                    if (Build.VERSION.SDK_INT < 33) toast(R.string.link_copied)
                }
                R.id.action_find -> showFindInPage()
                R.id.action_print -> printPage()
                R.id.action_sign_in_tab -> offerSignInTab()
                R.id.action_lock_now -> { lock.lockNow(); showLock(LockView.Mode.UNLOCK) }
                R.id.action_site_settings -> ShellHost.openSiteSettings?.invoke(this, site.id)
                R.id.action_manager -> ShellHost.openManager?.invoke(this)
            }
            true
        }
        menu.show()
    }

    private fun showFindInPage() {
        val input = EditText(this).apply { setSingleLine(); hint = getString(R.string.find_in_page) }
        val status = TextView(this).apply { setPadding(0, dp(8), 0, 0) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(input); addView(status)
        }
        webView.setFindListener { active, count, done ->
            if (done) status.text = if (count == 0) getString(R.string.find_none) else getString(R.string.find_count, active + 1, count)
        }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) { webView.findAllAsync(e?.toString().orEmpty()) }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        AlertDialog.Builder(this)
            .setTitle(R.string.find_in_page)
            .setView(box)
            .setPositiveButton(R.string.find_next, null)
            .setNegativeButton(R.string.close) { _, _ -> webView.clearMatches() }
            .setOnDismissListener { webView.clearMatches() }
            .create().apply {
                setOnShowListener {
                    getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { webView.findNext(true) }
                }
            }.show()
    }

    private fun printPage() {
        val pm = getSystemService(PRINT_SERVICE) as android.print.PrintManager
        val name = (webView.title ?: site.name).ifBlank { site.name }
        pm.print(name, webView.createPrintDocumentAdapter(name), android.print.PrintAttributes.Builder().build())
    }

    // ---------------------------------------------------------------- window options

    private fun applyWindowOptions() {
        requestedOrientation = when (site.orientation) {
            Orientation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            Orientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            Orientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        if (site.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 35) {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        }
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = ColorUtils.calculateLuminance(site.statusBarColor) > 0.5
        controller.isAppearanceLightNavigationBars = ColorUtils.calculateLuminance(site.navigationBarColor) > 0.5
        if (site.fullscreen) enterImmersive() else controller.show(WindowInsetsCompat.Type.systemBars())
        if (site.fullscreen && Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun enterImmersive() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    @Suppress("DEPRECATION")
    private fun applyTaskDescription() {
        val icon = repo.icons.load(site, 192)
        val color = site.themeColor or 0xFF000000.toInt()
        setTaskDescription(ActivityManager.TaskDescription(site.name.ifBlank { site.url }, icon, color))
    }

    // ---------------------------------------------------------------- web view

    private val profileSupported get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    private val profileName get() = "site_${site.id}"

    private fun cookieManager(): CookieManager =
        if (site.isolatedSession && profileSupported) ProfileStore.getInstance().getOrCreateProfile(profileName).cookieManager
        else CookieManager.getInstance()

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        // Must be done before anything else touches the WebView.
        if (site.isolatedSession && profileSupported) {
            ProfileStore.getInstance().getOrCreateProfile(profileName)
            WebViewCompat.setProfile(webView, profileName)
        }
        val s = webView.settings
        s.javaScriptEnabled = site.javascript
        s.domStorageEnabled = site.domStorage
        s.databaseEnabled = site.domStorage
        s.setSupportZoom(site.enableZoom)
        s.builtInZoomControls = site.enableZoom
        s.displayZoomControls = false
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.allowFileAccess = false
        s.allowContentAccess = true
        s.mediaPlaybackRequiresUserGesture = true
        s.javaScriptCanOpenWindowsAutomatically = true
        s.setSupportMultipleWindows(true)
        s.setGeolocationEnabled(true)
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        s.textZoom = site.textZoom
        s.cacheMode = when (site.cacheMode) {
            CacheMode.DEFAULT -> WebSettings.LOAD_DEFAULT
            CacheMode.CACHE_FIRST -> WebSettings.LOAD_CACHE_ELSE_NETWORK
            CacheMode.NO_CACHE -> WebSettings.LOAD_NO_CACHE
        }
        val defaultUa = s.userAgentString
        s.userAgentString = when {
            site.userAgent.isNotBlank() -> site.userAgent.trim()
            site.desktopMode -> UrlUtils.desktopUserAgent(defaultUa)
            else -> defaultUa
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, site.darkMode != DarkMode.LIGHT)
        }
        cookieManager().setAcceptCookie(true)
        cookieManager().setAcceptThirdPartyCookies(webView, true)

        if (!site.enableTextSelection) {
            webView.isLongClickable = false
            webView.setOnLongClickListener { true }
            webView.isHapticFeedbackEnabled = false
        }

        if (site.javascript) {
            webView.addJavascriptInterface(SiteBridge(this), SiteBridge.NAME)
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                runCatching { WebViewCompat.addDocumentStartJavaScript(webView, SiteBridge.NOTIFICATION_POLYFILL, setOf("*")) }
            }
        }

        webView.webViewClient = Client()
        webView.webChromeClient = ChromeClient()
        webView.setDownloadListener { url, ua, contentDisposition, mimeType, _ ->
            onDownload(url, ua, contentDisposition, mimeType)
        }
    }

    private fun retry() {
        hideOffline()
        if (webView.url.isNullOrEmpty() || webView.url == "about:blank") webView.loadUrl(site.url) else webView.reload()
    }

    private fun showOffline(description: String?) {
        offlineMessage.text = getString(R.string.offline_message) + (description?.let { "\n\n($it)" } ?: "")
        offlineView.isVisible = true
        offlineShown = true
        pageLoadedOk = false
    }

    private fun hideOffline() {
        offlineView.isVisible = false
        offlineShown = false
    }

    private fun injectCustomizations(view: WebView) {
        if (!site.javascript) return
        val css = buildString {
            if (!site.enableTextSelection) append("*{-webkit-user-select:none!important;user-select:none!important;-webkit-touch-callout:none!important}")
            append(site.customCss)
        }
        if (css.isNotBlank()) {
            view.evaluateJavascript(
                "(function(){var s=document.getElementById('__webly_css');if(!s){s=document.createElement('style');s.id='__webly_css';(document.head||document.documentElement).appendChild(s);}s.textContent=${JSONObject.quote(css)};})();",
                null,
            )
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            view.evaluateJavascript(SiteBridge.NOTIFICATION_POLYFILL, null)
        }
        if (site.customJs.isNotBlank()) {
            view.evaluateJavascript("try{${site.customJs}\n}catch(e){console.error(e)}", null)
        }
    }

    private fun offerSignInTab() {
        if (isFinishing || lockView != null || signInPrompt != null) return
        signInPrompt = AlertDialog.Builder(this)
            .setTitle(R.string.sign_in_tab_title)
            .setMessage(R.string.sign_in_tab_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.sign_in_tab_open) { _, _ ->
                if (!SignInTab.launch(this, site.url.toUri())) toast(R.string.sign_in_tab_unavailable)
            }
            .setOnDismissListener { signInPrompt = null }
            .show()
    }

    /** Returns true when the URL was handled outside the WebView. */
    private fun handleUrl(uri: Uri, isMainFrame: Boolean = true): Boolean {
        val url = uri.toString()
        when (uri.scheme?.lowercase()) {
            "http", "https" -> {
                if (isMainFrame && SignInTab.isGoogleSignIn(url)) {
                    // The site's login must start in the tab because it has its own cookies and OAuth state.
                    offerSignInTab()
                    return true
                }
                if (isMainFrame && site.openExternalLinksOutside && !UrlUtils.isAllowed(url, site.url, site.allowedDomains)) {
                    openExternal(url)
                    return true
                }
                return false
            }
            "about", "data", "blob", "javascript", "file" -> return false
            "intent" -> {
                val intent = runCatching { Intent.parseUri(url, Intent.URI_INTENT_SCHEME) }.getOrNull() ?: return true
                intent.addCategory(Intent.CATEGORY_BROWSABLE)
                intent.component = null
                intent.selector = null
                try {
                    startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    val fallback = intent.getStringExtra("browser_fallback_url")
                    when {
                        fallback != null -> webView.loadUrl(fallback)
                        intent.`package` != null -> openExternal("market://details?id=${intent.`package`}")
                        else -> toast(R.string.no_app_for_link)
                    }
                }
                return true
            }
            else -> {
                openExternal(url)
                return true
            }
        }
    }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: ActivityNotFoundException) {
            if (url.startsWith("market://")) {
                openExternal(url.replace("market://", "https://play.google.com/store/apps/"))
            } else toast(R.string.no_app_for_link)
        } catch (_: SecurityException) {
            toast(R.string.no_app_for_link)
        }
    }

    private fun toast(res: Int) = Toast.makeText(this, res, Toast.LENGTH_SHORT).show()

    private val emptyResponse get() = android.webkit.WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))

    private inner class Client : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): android.webkit.WebResourceResponse? {
            if ((site.adBlock || site.blockedDomains.isNotEmpty()) && !request.isForMainFrame) {
                val extra = site.blockedDomains
                val blocked = if (site.adBlock) AdBlocker.isBlocked(request.url.host, extra)
                else extra.any { d -> request.url.host?.let { h -> h == d || h.endsWith(".$d") } == true }
                if (blocked) {
                    blockedRequests++
                    return emptyResponse
                }
            }
            return null
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
            handleUrl(request.url, request.isForMainFrame)

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            mainFrameError = false
            pageLoadedOk = false
            if (site.showProgressBar) progress.isVisible = true
        }

        override fun onPageFinished(view: WebView, url: String?) {
            progress.isVisible = false
            swipe.isRefreshing = false
            if (!mainFrameError) {
                hideOffline()
                pageLoadedOk = url != null && url != "about:blank"
            }
            injectCustomizations(view)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            mainFrameError = true
            showOffline(error.description?.toString())
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            val reason = when (error.primaryError) {
                SslError.SSL_EXPIRED -> getString(R.string.ssl_expired)
                SslError.SSL_IDMISMATCH -> getString(R.string.ssl_mismatch)
                SslError.SSL_NOTYETVALID -> getString(R.string.ssl_not_yet_valid)
                SslError.SSL_UNTRUSTED -> getString(R.string.ssl_untrusted)
                else -> getString(R.string.ssl_invalid)
            }
            var decided = false
            AlertDialog.Builder(this@BrowserActivity)
                .setTitle(R.string.ssl_title)
                .setMessage(getString(R.string.ssl_message, UrlUtils.host(error.url) ?: error.url, reason))
                .setPositiveButton(R.string.ssl_back) { _, _ -> decided = true; handler.cancel() }
                .setNegativeButton(R.string.ssl_proceed) { _, _ -> decided = true; handler.proceed() }
                .setOnDismissListener { if (!decided) handler.cancel() }
                .show()
        }

        override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
            // Renderer crashed: rebuild instead of crashing the whole app.
            recreate()
            return true
        }
    }

    private inner class ChromeClient : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            progress.progress = newProgress
            if (newProgress >= 100) progress.isVisible = false
            else if (site.showProgressBar) progress.isVisible = true
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message): Boolean {
            // target=_blank / window.open: grab the URL from a throwaway WebView and route it.
            val temp = WebView(this@BrowserActivity)
            temp.webViewClient = object : WebViewClient() {
                private var handled = false
                private fun route(u: Uri) {
                    if (handled) return
                    handled = true
                    if (!handleUrl(u)) webView.loadUrl(u.toString())
                    temp.post { temp.destroy() }
                }
                override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame || request.url.toString() == "about:blank") return false
                    route(request.url)
                    return true
                }
                override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) {
                    if (url != null && url != "about:blank") { v.stopLoading(); route(url.toUri()) }
                }
            }
            val transport = resultMsg.obj as WebView.WebViewTransport
            transport.webView = temp
            resultMsg.sendToTarget()
            return true
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            if (customView != null) { callback.onCustomViewHidden(); return }
            customView = view
            customViewCallback = callback
            fullscreenContainer.addView(view, FrameLayout.LayoutParams(-1, -1))
            fullscreenContainer.isVisible = true
            enterImmersive()
        }

        override fun onHideCustomView() = exitCustomView()

        override fun onJsAlert(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
            AlertDialog.Builder(this@BrowserActivity)
                .setTitle(UrlUtils.host(url) ?: site.name)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm() }
                .setOnCancelListener { result.cancel() }
                .show()
            return true
        }

        override fun onJsConfirm(view: WebView, url: String?, message: String?, result: JsResult): Boolean {
            AlertDialog.Builder(this@BrowserActivity)
                .setTitle(UrlUtils.host(url) ?: site.name)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm() }
                .setNegativeButton(android.R.string.cancel) { _, _ -> result.cancel() }
                .setOnCancelListener { result.cancel() }
                .show()
            return true
        }

        override fun onJsPrompt(view: WebView, url: String?, message: String?, defaultValue: String?, result: JsPromptResult): Boolean {
            val input = EditText(this@BrowserActivity).apply { setText(defaultValue) }
            val box = FrameLayout(this@BrowserActivity).apply {
                setPadding(dp(20), dp(8), dp(20), 0)
                addView(input)
            }
            AlertDialog.Builder(this@BrowserActivity)
                .setTitle(UrlUtils.host(url) ?: site.name)
                .setMessage(message)
                .setView(box)
                .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm(input.text.toString()) }
                .setNegativeButton(android.R.string.cancel) { _, _ -> result.cancel() }
                .setOnCancelListener { result.cancel() }
                .show()
            return true
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            runOnUiThread { handlePermissionRequest(request) }
        }

        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
            resolvePermission(SitePermission.LOCATION) { ok -> callback.invoke(origin, ok, false) }
        }

        override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
            fileCallback?.onReceiveValue(null)
            if (!site.fileUpload) { callback.onReceiveValue(null); return true }
            fileCallback = callback
            val types = params.acceptTypes.filter { it.isNotBlank() }
            val wantsCamera = params.isCaptureEnabled || types.isEmpty() || types.any { it.startsWith("image") || it.startsWith("video") }
            if (wantsCamera && !hasPermission(Manifest.permission.CAMERA)) {
                pendingPermissionResult = { launchChooser(params, hasPermission(Manifest.permission.CAMERA)) }
                permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
            } else launchChooser(params, wantsCamera)
            return true
        }
    }

    private fun exitCustomView() {
        val v = customView ?: return
        fullscreenContainer.removeView(v)
        fullscreenContainer.isVisible = false
        customView = null
        customViewCallback?.onCustomViewHidden()
        customViewCallback = null
        if (!site.fullscreen) WindowInsetsControllerCompat(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    private fun launchChooser(params: WebChromeClient.FileChooserParams, withCamera: Boolean) {
        val content = runCatching { params.createIntent() }.getOrElse {
            Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE) }
        }
        if (params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
            content.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        val extra = mutableListOf<Intent>()
        if (withCamera) {
            runCatching {
                val dir = File(cacheDir, "camera").apply { mkdirs() }
                val f = File(dir, "capture_${System.currentTimeMillis()}.jpg")
                cameraFile = f
                val uri = FileProvider.getUriForFile(this, "$packageName.files", f)
                cameraUri = uri
                extra += Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    putExtra(MediaStore.EXTRA_OUTPUT, uri)
                    addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
        }
        val chooser = Intent.createChooser(content, getString(R.string.choose_file)).apply {
            if (extra.isNotEmpty()) putExtra(Intent.EXTRA_INITIAL_INTENTS, extra.toTypedArray())
        }
        try {
            fileChooserLauncher.launch(chooser)
        } catch (_: ActivityNotFoundException) {
            fileCallback?.onReceiveValue(null)
            fileCallback = null
        }
    }

    // ---------------------------------------------------------------- permissions

    private fun hasPermission(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun androidPermissionsFor(p: SitePermission): Array<String> = when (p) {
        SitePermission.CAMERA -> arrayOf(Manifest.permission.CAMERA)
        SitePermission.MICROPHONE -> arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.MODIFY_AUDIO_SETTINGS)
        SitePermission.LOCATION -> arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        SitePermission.NOTIFICATIONS ->
            if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()
    }

    private fun permissionLabel(p: SitePermission) = getString(
        when (p) {
            SitePermission.CAMERA -> R.string.perm_camera
            SitePermission.MICROPHONE -> R.string.perm_microphone
            SitePermission.LOCATION -> R.string.perm_location
            SitePermission.NOTIFICATIONS -> R.string.perm_notifications
        },
    )

    /** Site-level decision (asking once and remembering it), then the Android runtime permission. */
    private fun resolvePermission(p: SitePermission, done: (Boolean) -> Unit) {
        val current = repo.get(site.id)?.permission(p) ?: PermissionDecision.ASK
        when (current) {
            PermissionDecision.DENY -> done(false)
            PermissionDecision.ALLOW -> ensureAndroidPermission(p, done)
            PermissionDecision.ASK -> {
                var answered = false
                AlertDialog.Builder(this)
                    .setTitle(site.name)
                    .setMessage(getString(R.string.perm_prompt, UrlUtils.host(webView.url ?: site.url) ?: site.name, permissionLabel(p)))
                    .setPositiveButton(R.string.allow) { _, _ ->
                        answered = true
                        repo.setPermission(site.id, p, PermissionDecision.ALLOW)
                        site = repo.get(site.id) ?: site
                        ensureAndroidPermission(p, done)
                    }
                    .setNegativeButton(R.string.block) { _, _ ->
                        answered = true
                        repo.setPermission(site.id, p, PermissionDecision.DENY)
                        site = repo.get(site.id) ?: site
                        done(false)
                    }
                    .setOnDismissListener { if (!answered) done(false) }
                    .show()
            }
        }
    }

    private fun ensureAndroidPermission(p: SitePermission, done: (Boolean) -> Unit) {
        val perms = androidPermissionsFor(p)
        if (perms.isEmpty() || perms.any { hasPermission(it) }) {
            done(true); return
        }
        pendingPermissionResult = { res -> done(res.values.any { it } || perms.any { hasPermission(it) }) }
        permissionLauncher.launch(perms)
    }

    private fun handlePermissionRequest(request: PermissionRequest) {
        val wanted = request.resources.toList()
        val granted = mutableListOf<String>()
        val queue = ArrayDeque<Pair<String, SitePermission>>()
        for (r in wanted) {
            when (r) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> queue.add(r to SitePermission.CAMERA)
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> queue.add(r to SitePermission.MICROPHONE)
                PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID -> granted.add(r)
            }
        }
        fun next() {
            val item = queue.removeFirstOrNull()
            if (item == null) {
                if (granted.isEmpty()) request.deny() else request.grant(granted.toTypedArray())
                return
            }
            resolvePermission(item.second) { ok -> if (ok) granted.add(item.first); next() }
        }
        next()
    }

    // ---------------------------------------------------------------- web notifications

    fun notificationPermissionState(): String {
        val s = repo.get(site.id) ?: return "denied"
        return when (s.permission(SitePermission.NOTIFICATIONS)) {
            PermissionDecision.DENY -> "denied"
            PermissionDecision.ASK -> "default"
            PermissionDecision.ALLOW -> if (NotificationManagerCompat.from(this).areNotificationsEnabled()) "granted" else "default"
        }
    }

    fun requestNotificationPermissionFromPage(callbackId: String) {
        resolvePermission(SitePermission.NOTIFICATIONS) { _ ->
            val state = notificationPermissionState()
            webView.evaluateJavascript(
                "(function(){var c=window.__weblyCb&&window.__weblyCb[${JSONObject.quote(callbackId)}];if(c){delete window.__weblyCb[${JSONObject.quote(callbackId)}];c(${JSONObject.quote(state)});}})();",
                null,
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun showWebNotification(title: String, body: String, tag: String) {
        if (notificationPermissionState() != "granted") return
        val nm = NotificationManagerCompat.from(this)
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(getString(R.string.notif_channel)).build(),
        )
        val pi = PendingIntent.getActivity(
            this, site.id.hashCode(), ShortcutHelper.siteIntent(this, site.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(repo.icons.load(site, 128))
            .setContentTitle(title.ifBlank { site.name })
            .setContentText(body)
            .setSubText(site.name)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setColor(accentColor())
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        val id = (site.id + tag.ifBlank { System.nanoTime().toString() }).hashCode()
        if (Build.VERSION.SDK_INT < 33 || hasPermission(Manifest.permission.POST_NOTIFICATIONS)) nm.notify(id, n)
    }

    // ---------------------------------------------------------------- downloads

    private fun onDownload(url: String, ua: String?, contentDisposition: String?, mimeType: String?) {
        if (!site.downloads) { toast(R.string.downloads_disabled); return }
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
        withStoragePermission {
            when {
                url.startsWith("blob:") -> {
                    if (site.javascript) webView.evaluateJavascript(SiteBridge.blobDownloadScript(url, fileName), null)
                    else toast(R.string.download_failed)
                }
                url.startsWith("data:") -> saveDataUrl(url, fileName)
                else -> runCatching {
                    val req = DownloadManager.Request(url.toUri()).apply {
                        setMimeType(mimeType)
                        cookieManager().getCookie(url)?.let { addRequestHeader("Cookie", it) }
                        addRequestHeader("User-Agent", ua ?: webView.settings.userAgentString)
                        webView.url?.let { addRequestHeader("Referer", it) }
                        setTitle(fileName)
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    }
                    (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
                    Toast.makeText(this, getString(R.string.downloading, fileName), Toast.LENGTH_SHORT).show()
                }.onFailure { toast(R.string.download_failed) }
            }
        }
    }

    private fun withStoragePermission(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= 29 || hasPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)) { action(); return }
        pendingPermissionResult = { res -> if (res.values.all { it }) action() else toast(R.string.download_failed) }
        permissionLauncher.launch(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE))
    }

    fun saveDataUrl(dataUrl: String, fileName: String) {
        runCatching {
            val comma = dataUrl.indexOf(',')
            val header = dataUrl.substring(5, comma)
            val mime = header.substringBefore(';').ifBlank { "application/octet-stream" }
            val payload = dataUrl.substring(comma + 1)
            val bytes = if (header.contains(";base64")) Base64.decode(payload, Base64.DEFAULT)
            else Uri.decode(payload).toByteArray()
            var name = fileName
            if (!name.contains('.')) {
                android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.let { name = "$name.$it" }
            }
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, mime)
                }
                val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("insert failed")
                contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
            } else {
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
                File(dir, name).writeBytes(bytes)
            }
            Toast.makeText(this, getString(R.string.download_saved, name), Toast.LENGTH_SHORT).show()
        }.onFailure { toast(R.string.download_failed) }
    }

    // ---------------------------------------------------------------- back

    private fun onBack() {
        if (lockView != null) { moveTaskToBack(true); return }
        if (customView != null) { exitCustomView(); return }
        if (site.backBehavior == BackBehavior.WEBVIEW_HISTORY && webView.canGoBack()) {
            hideOffline()
            webView.goBack()
            return
        }
        if (site.doubleTapBackToExit) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastBackPress > 2000) {
                lastBackPress = now
                toast(R.string.press_back_again)
                return
            }
        }
        finish()
    }

    companion object {
        const val EXTRA_SITE_ID = "site_id"
        private const val STATE_WEBVIEW = "webview_state"
        private const val CHANNEL_ID = "site_notifications"

        /** Clears cache, cookies and storage belonging to one site. */
        fun clearSiteData(activity: android.content.Context, site: Site) {
            WebView(activity).apply { clearCache(true); destroy() }
            if (site.isolatedSession && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                val profile = ProfileStore.getInstance().getOrCreateProfile("site_${site.id}")
                profile.cookieManager.removeAllCookies(null)
                profile.webStorage.deleteAllData()
            } else {
                val host = UrlUtils.host(site.url) ?: return
                val origin = site.url.toUri().let { "${it.scheme}://${it.host}" }
                WebStorage.getInstance().deleteOrigin(origin)
                val cm = CookieManager.getInstance()
                val domains = listOf(site.url, "https://$host", "https://www.$host")
                for (d in domains) {
                    cm.getCookie(d)?.split(';')?.map { it.substringBefore('=').trim() }?.filter { it.isNotEmpty() }?.forEach { name ->
                        cm.setCookie(d, "$name=; Max-Age=0; Path=/")
                        cm.setCookie(d, "$name=; Max-Age=0; Path=/; Domain=.$host")
                    }
                }
                cm.flush()
            }
        }
    }
}

/** Tells the launcher a shortcut was used so it can rank it (no-op where unsupported). */
private object ShortcutManagerReport {
    fun reportUsed(context: android.content.Context, siteId: String) {
        runCatching { androidx.core.content.pm.ShortcutManagerCompat.reportShortcutUsed(context, ShortcutHelper.shortcutId(siteId)) }
    }
}

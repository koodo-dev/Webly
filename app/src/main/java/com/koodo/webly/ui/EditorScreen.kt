package com.koodo.webly.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.webkit.WebViewFeature
import com.koodo.webly.R
import com.koodo.webly.data.ActivityLog
import com.koodo.webly.data.AppScope
import com.koodo.webly.data.LogEvent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.SuggestionChip
import com.koodo.webly.apk.SiteAppBuilder
import com.koodo.webly.browser.BrowserActivity
import com.koodo.webly.data.BackBehavior
import com.koodo.webly.data.CacheMode
import com.koodo.webly.data.DarkMode
import com.koodo.webly.data.FaviconFetcher
import com.koodo.webly.data.IconStore
import com.koodo.webly.data.IconType
import com.koodo.webly.data.Orientation
import com.koodo.webly.data.PermissionDecision
import com.koodo.webly.data.Site
import com.koodo.webly.data.SitePermission
import com.koodo.webly.data.SiteRepository
import com.koodo.webly.data.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(repo: SiteRepository, siteId: String?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val apkBuilder = rememberApkBuildController(snackbar)
    val existing = remember(siteId) { repo.get(siteId) }
    val isNew = existing == null
    var draft by remember(siteId) {
        mutableStateOf(existing ?: Site(id = repo.newId(), name = "", url = "", iconColor = PALETTE.first(), themeColor = Site.DEFAULT_COLOR, createdAt = System.currentTimeMillis()))
    }
    var urlText by remember(siteId) { mutableStateOf(draft.url) }
    var urlError by remember { mutableStateOf(false) }
    var domainsText by remember(siteId) { mutableStateOf(draft.allowedDomains.joinToString(", ")) }
    var pendingIcon by remember { mutableStateOf<Bitmap?>(null) }
    var cropSource by remember { mutableStateOf<Bitmap?>(null) }
    var fetching by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var blockedText by remember(siteId) { mutableStateOf(draft.blockedDomains.joinToString(", ")) }
    /** The user picked an icon themselves; otherwise a new site gets its website icon automatically. */
    var iconTouched by remember(siteId) { mutableStateOf(existing != null) }
    val allCategories = remember { repo.sites.value.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct().sorted() }
    val profilesSupported = remember { runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodePickedImage(context, uri) }
                if (bmp != null) cropSource = bmp else snackbar.showSnackbar(context.getString(R.string.image_load_failed))
            }
        }
    }

    /** Validates and persists the draft. Returns the saved site or null. */
    fun save(): Site? {
        val url = UrlUtils.normalize(urlText)
        if (url == null) {
            urlError = true
            scope.launch { snackbar.showSnackbar(context.getString(R.string.invalid_url)) }
            return null
        }
        urlError = false
        var site = draft.copy(
            url = url,
            name = draft.name.trim().ifBlank { UrlUtils.host(url) ?: url },
            allowedDomains = UrlUtils.parseDomains(domainsText),
            blockedDomains = UrlUtils.parseDomains(blockedText),
            category = draft.category.trim(),
        )
        val icon = pendingIcon
        if (icon != null) {
            repo.icons.save(site.id, icon)
            site = site.copy(iconType = IconType.IMAGE, iconVersion = System.currentTimeMillis())
            pendingIcon = null
        } else if (site.iconType == IconType.LETTER) {
            repo.icons.delete(site.id)
        }
        val wasNew = repo.get(site.id) == null
        if (!wasNew && repo.get(site.id) == site) return site
        repo.upsert(site)
        draft = site
        urlText = site.url
        ActivityLog.get(context).add(if (wasNew) LogEvent.ADDED else LogEvent.EDITED, site.name)
        if (wasNew && !iconTouched && site.iconType == IconType.LETTER) autoFetchIcon(repo, site)
        return site
    }

    val letterPreview = remember(draft.name, urlText, draft.iconColor) {
        val label = draft.name.ifBlank { UrlUtils.host(urlText) ?: urlText }
        label.takeIf { it.isNotBlank() }?.let { IconStore.letterIcon(it, draft.iconColor, 192) }
    }
    val storedPreview = rememberSiteIcon(repo, draft, 192)
    val previewIcon: Bitmap? = pendingIcon ?: if (draft.iconType == IconType.LETTER) letterPreview else storedPreview

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (isNew) R.string.add_site else R.string.edit_site), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
                },
                actions = {
                    Button(
                        onClick = { if (save() != null) onClose() },
                        colors = weblyActionColors(),
                        modifier = Modifier.padding(end = WeblyDesign.small).testTag("save_site"),
                        contentPadding = PaddingValues(horizontal = 18.dp),
                    ) {
                        Icon(Icons.Outlined.Check, null, Modifier.size(WeblyDesign.compactIcon)); Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.save))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .testTag("editor_scroll"),
        ) {
            if (isNew) {
                Text(
                    stringResource(R.string.editor_intro),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = WeblyDesign.page, vertical = WeblyDesign.small),
                )
            }
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().padding(horizontal = WeblyDesign.page, vertical = WeblyDesign.small),
            ) {
                Column(Modifier.padding(WeblyDesign.page), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(R.string.site_details),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.size(WeblyDesign.small))
                    OutlinedTextField(
                        value = draft.name,
                        onValueChange = { draft = draft.copy(name = it) },
                        label = { Text(stringResource(R.string.site_name)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth().testTag("field_name"),
                    )
                    Spacer(Modifier.size(WeblyDesign.small))
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = { urlText = it; urlError = false },
                        label = { Text(stringResource(R.string.site_url)) },
                        placeholder = { Text("example.com") },
                        isError = urlError,
                        supportingText = if (urlError) ({ Text(stringResource(R.string.invalid_url)) }) else null,
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        leadingIcon = { Icon(Icons.Outlined.Public, null) },
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth().testTag("field_url"),
                    )
                    Spacer(Modifier.size(WeblyDesign.small))
                    OutlinedTextField(
                        value = draft.category,
                        onValueChange = { draft = draft.copy(category = it) },
                        label = { Text(stringResource(R.string.category)) },
                        placeholder = { Text(stringResource(R.string.category_hint)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        leadingIcon = { Icon(Icons.Outlined.Label, null) },
                        modifier = Modifier.fillMaxWidth().testTag("field_category"),
                    )
                    if (allCategories.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(WeblyDesign.small),
                        ) {
                            allCategories.forEach { c -> SuggestionChip(onClick = { draft = draft.copy(category = c) }, label = { Text(c) }) }
                        }
                    }

                }
            }

            // ---------------- quick start (new sites)
            if (isNew) {
                SectionTitle(stringResource(R.string.quick_start))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = WeblyDesign.tile),
                    horizontalArrangement = Arrangement.spacedBy(WeblyDesign.small),
                ) {
                    SITE_PRESETS.forEach { p ->
                        AssistChip(
                            onClick = {
                                draft = p.tweak(draft.copy(name = p.name, url = p.url, iconColor = p.color, themeColor = p.color, statusBarColor = p.color, category = p.category))
                                urlText = p.url
                                domainsText = draft.allowedDomains.joinToString(", ")
                            },
                            label = { Text(p.name) },
                            leadingIcon = { Swatch(p.color, selected = false, size = 14) },
                            shape = WeblyDesign.pill,
                        )
                    }
                }
            }

            SettingsGroup(stringResource(R.string.site_icon_settings), Icons.Outlined.Image) {
                Row(
                    Modifier.fillMaxWidth().padding(WeblyDesign.tile),
                    horizontalArrangement = Arrangement.spacedBy(WeblyDesign.tile),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (previewIcon == null) IconBubble(Icons.Outlined.Public, size = 56)
                    else SiteIcon(previewIcon, 56)
                    Text(
                        stringResource(R.string.icon_preview),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                RowDivider()
                IconSourceRow(
                    title = stringResource(R.string.icon_gallery),
                    icon = Icons.Outlined.Image,
                ) {
                    iconTouched = true
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }
                RowDivider()
                IconSourceRow(
                    title = stringResource(R.string.icon_fetch),
                    icon = Icons.Outlined.Public,
                    loading = fetching,
                ) {
                    val url = UrlUtils.normalize(urlText)
                    if (url == null) {
                        urlError = true
                        scope.launch { snackbar.showSnackbar(context.getString(R.string.invalid_url)) }
                        return@IconSourceRow
                    }
                    iconTouched = true
                    fetching = true
                    scope.launch {
                        val bitmap = withContext(Dispatchers.IO) { FaviconFetcher.fetch(url) }
                        fetching = false
                        if (bitmap != null) pendingIcon = IconStore.squareCrop(bitmap, IconStore.SIZE)
                        else snackbar.showSnackbar(context.getString(R.string.icon_fetch_failed))
                    }
                }
                RowDivider()
                IconSourceRow(
                    title = stringResource(R.string.icon_letter),
                    icon = Icons.Outlined.TextFields,
                ) {
                    iconTouched = true
                    pendingIcon = null
                    draft = draft.copy(iconType = IconType.LETTER)
                }
                if (draft.iconType == IconType.LETTER && pendingIcon == null) {
                    RowDivider()
                    Column(
                        Modifier.fillMaxWidth().padding(WeblyDesign.tile),
                        verticalArrangement = Arrangement.spacedBy(WeblyDesign.gap),
                    ) {
                        Text(stringResource(R.string.icon_letter_color), style = MaterialTheme.typography.titleSmall)
                        ColorPalette(draft.iconColor) { iconTouched = true; draft = draft.copy(iconColor = it) }
                    }
                }
            }

            // ---------------- standalone app (APK)
            val installedVersion = remember(draft.id, draft.lastBuiltAt, apkBuilder.result, apkBuilder.building) { SiteAppBuilder.installedVersion(context, draft) }
            val status = SiteAppBuilder.status(repo.get(draft.id) ?: draft, installedVersion)
            Box(
                Modifier.fillMaxWidth().padding(horizontal = WeblyDesign.tile, vertical = WeblyDesign.gap)
                    .clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.primaryContainer).padding(WeblyDesign.page),
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Android, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.section_app), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.weight(1f))
                        Text(
                            statusLabel(status),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.clip(WeblyDesign.pill).background(MaterialTheme.colorScheme.surfaceContainerLowest).padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }
                    Spacer(Modifier.size(WeblyDesign.textGap))
                    Text(
                        if (installedVersion != null) stringResource(R.string.installed_version, installedVersion) + " · " + stringResource(R.string.apk_installed_hint)
                        else stringResource(R.string.apk_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.size(WeblyDesign.gap))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(WeblyDesign.small), verticalArrangement = Arrangement.spacedBy(WeblyDesign.small)) {
                        Button(
                            onClick = { save()?.let { apkBuilder.start(it) } },
                            colors = weblyActionColors(),
                            modifier = Modifier.fillMaxWidth().testTag("build_apk_button"),
                        ) {
                            Icon(Icons.Outlined.Bolt, null, Modifier.size(WeblyDesign.compactIcon)); Spacer(Modifier.width(6.dp))
                            Text(stringResource(if (installedVersion != null) R.string.update_apk else R.string.build_apk))
                        }
                        if (installedVersion != null) {
                            OutlinedButton(onClick = { SiteAppBuilder.launch(context, draft) }, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                Text(stringResource(R.string.open_app), color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            OutlinedButton(onClick = { SiteAppBuilder.uninstall(context, draft) }, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                Text(stringResource(R.string.uninstall_app), color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                }
            }

            // ---------------- security & privacy
            SettingsGroup(stringResource(R.string.section_security), Icons.Outlined.Shield) {
                SwitchRow(stringResource(R.string.site_lock), draft.lockEnabled, stringResource(R.string.site_lock_desc), tag = "switch_site_lock", icon = Icons.Outlined.Lock) {
                    draft = draft.copy(lockEnabled = it)
                }
                if (draft.lockEnabled) {
                    RowDivider()
                    SwitchRow(stringResource(R.string.lock_biometric), draft.lockBiometric, icon = Icons.Outlined.Fingerprint) { draft = draft.copy(lockBiometric = it) }
                    RowDivider()
                    ChoiceRow(stringResource(R.string.lock_timeout), draft.lockTimeoutSec, LOCK_TIMEOUTS, { timeoutLabel(it) }, icon = Icons.Outlined.Timer) { draft = draft.copy(lockTimeoutSec = it) }
                }
                RowDivider()
                SwitchRow(stringResource(R.string.block_screenshots), draft.blockScreenshots, stringResource(R.string.block_screenshots_desc), icon = Icons.Outlined.ScreenshotMonitor) { draft = draft.copy(blockScreenshots = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.clear_on_exit), draft.clearDataOnExit, stringResource(R.string.clear_on_exit_desc), icon = Icons.Outlined.CleaningServices) { draft = draft.copy(clearDataOnExit = it) }
                if (profilesSupported) {
                    RowDivider()
                    SwitchRow(stringResource(R.string.isolated_session), draft.isolatedSession, stringResource(R.string.isolated_session_desc), icon = Icons.Outlined.Person) {
                        draft = draft.copy(isolatedSession = it)
                    }
                }
            }

            // ---------------- content
            SettingsGroup(stringResource(R.string.section_content), Icons.Outlined.Article) {
                SwitchRow(stringResource(R.string.ad_block), draft.adBlock, stringResource(R.string.ad_block_desc), icon = Icons.Outlined.Block) { draft = draft.copy(adBlock = it) }
                OutlinedTextField(
                    value = blockedText,
                    onValueChange = { blockedText = it },
                    label = { Text(stringResource(R.string.blocked_domains)) },
                    placeholder = { Text("ads.example.com, tracker.net") },
                    shape = MaterialTheme.shapes.medium,
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = WeblyDesign.tile, vertical = 6.dp),
                )
                RowDivider()
                ChoiceRow(stringResource(R.string.text_size), draft.textZoom, TEXT_ZOOMS, { "$it%" }, icon = Icons.Outlined.FormatSize) { draft = draft.copy(textZoom = it) }
                RowDivider()
                ChoiceRow(stringResource(R.string.auto_refresh), draft.autoRefreshMinutes, AUTO_REFRESH, { refreshLabel(it) }, icon = Icons.Outlined.Autorenew) { draft = draft.copy(autoRefreshMinutes = it) }
            }

            // ---------------- appearance
            SettingsGroup(stringResource(R.string.section_appearance), Icons.Outlined.Palette) {
                ColorRow(stringResource(R.string.theme_color), draft.themeColor, Icons.Outlined.ColorLens) { draft = draft.copy(themeColor = it) }
                RowDivider()
                ColorRow(stringResource(R.string.status_bar_color), draft.statusBarColor, Icons.Outlined.VerticalAlignTop) { draft = draft.copy(statusBarColor = it) }
                RowDivider()
                ColorRow(stringResource(R.string.nav_bar_color), draft.navigationBarColor, Icons.Outlined.VerticalAlignBottom) { draft = draft.copy(navigationBarColor = it) }
                RowDivider()
                ChoiceRow(stringResource(R.string.dark_mode), draft.darkMode, DarkMode.entries, { darkModeLabel(it) }, icon = Icons.Outlined.DarkMode) { draft = draft.copy(darkMode = it) }
                RowDivider()
                ChoiceRow(stringResource(R.string.orientation), draft.orientation, Orientation.entries, { orientationLabel(it) }, icon = Icons.Outlined.ScreenRotation) { draft = draft.copy(orientation = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.fullscreen), draft.fullscreen, icon = Icons.Outlined.Fullscreen) { draft = draft.copy(fullscreen = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.keep_screen_on), draft.keepScreenOn, icon = Icons.Outlined.LightMode) { draft = draft.copy(keepScreenOn = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.pull_to_refresh), draft.pullToRefresh, icon = Icons.Outlined.Refresh) { draft = draft.copy(pullToRefresh = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.show_progress), draft.showProgressBar, icon = Icons.Outlined.LinearScale) { draft = draft.copy(showProgressBar = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.floating_button), draft.showFloatingButton, stringResource(R.string.floating_button_desc), icon = Icons.Outlined.TouchApp) {
                    draft = draft.copy(showFloatingButton = it)
                }
            }

            // ---------------- navigation
            SettingsGroup(stringResource(R.string.section_navigation), Icons.Outlined.Explore) {
                SwitchRow(stringResource(R.string.external_links), draft.openExternalLinksOutside, stringResource(R.string.external_links_desc), icon = Icons.Outlined.OpenInBrowser) {
                    draft = draft.copy(openExternalLinksOutside = it)
                }
                if (draft.openExternalLinksOutside) {
                    OutlinedTextField(
                        value = domainsText,
                        onValueChange = { domainsText = it },
                        label = { Text(stringResource(R.string.allowed_domains)) },
                        placeholder = { Text("accounts.google.com, cdn.example.com") },
                        shape = MaterialTheme.shapes.medium,
                        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = WeblyDesign.tile, vertical = 6.dp),
                    )
                }
                RowDivider()
                ChoiceRow(stringResource(R.string.back_button), draft.backBehavior, BackBehavior.entries, { backLabel(it) }, icon = Icons.AutoMirrored.Outlined.ArrowBack) { draft = draft.copy(backBehavior = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.double_back_exit), draft.doubleTapBackToExit, icon = Icons.Outlined.ExitToApp) { draft = draft.copy(doubleTapBackToExit = it) }
            }

            // ---------------- browser
            SettingsGroup(stringResource(R.string.section_browser), Icons.Outlined.Language) {
                SwitchRow(stringResource(R.string.desktop_mode), draft.desktopMode, icon = Icons.Outlined.DesktopWindows) { draft = draft.copy(desktopMode = it) }
                OutlinedTextField(
                    value = draft.userAgent,
                    onValueChange = { draft = draft.copy(userAgent = it) },
                    label = { Text(stringResource(R.string.custom_user_agent)) },
                    shape = MaterialTheme.shapes.medium,
                    textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = WeblyDesign.tile, vertical = 6.dp),
                )
                RowDivider()
                SwitchRow(stringResource(R.string.enable_zoom), draft.enableZoom, icon = Icons.Outlined.ZoomIn) { draft = draft.copy(enableZoom = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.text_selection), draft.enableTextSelection, icon = Icons.Outlined.TextFields) { draft = draft.copy(enableTextSelection = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.javascript), draft.javascript, icon = Icons.Outlined.Code) { draft = draft.copy(javascript = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.dom_storage), draft.domStorage, icon = Icons.Outlined.Storage) { draft = draft.copy(domStorage = it) }
                RowDivider()
                ChoiceRow(stringResource(R.string.cache_mode), draft.cacheMode, CacheMode.entries, { cacheLabel(it) }, icon = Icons.Outlined.Cached) { draft = draft.copy(cacheMode = it) }
                RowDivider()
                TextButton(
                    onClick = {
                        BrowserActivity.clearSiteData(context, draft.copy(url = UrlUtils.normalize(urlText) ?: draft.url))
                        scope.launch { snackbar.showSnackbar(context.getString(R.string.cache_cleared)) }
                    },
                    modifier = Modifier.padding(horizontal = WeblyDesign.small),
                ) { Icon(Icons.Outlined.DeleteSweep, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.clear_site_data)) }
            }

            // ---------------- files
            SettingsGroup(stringResource(R.string.section_files), Icons.Outlined.Folder) {
                SwitchRow(stringResource(R.string.file_upload), draft.fileUpload, stringResource(R.string.file_upload_desc), icon = Icons.Outlined.Upload) { draft = draft.copy(fileUpload = it) }
                RowDivider()
                SwitchRow(stringResource(R.string.downloads), draft.downloads, icon = Icons.Outlined.Download) { draft = draft.copy(downloads = it) }
            }

            // ---------------- permissions
            SettingsGroup(stringResource(R.string.section_permissions), Icons.Outlined.VerifiedUser) {
                SitePermission.entries.forEachIndexed { i, p ->
                    if (i > 0) RowDivider()
                    ChoiceRow(permissionLabel(p), draft.permission(p), PermissionDecision.entries, { decisionLabel(it) }, icon = permissionIcon(p)) {
                        draft = draft.copy(permissions = draft.permissions + (p to it))
                    }
                }
            }

            // ---------------- advanced
            SettingsGroup(stringResource(R.string.section_advanced), Icons.Outlined.Tune) {
                OutlinedTextField(
                    value = draft.customCss,
                    onValueChange = { draft = draft.copy(customCss = it) },
                    label = { Text(stringResource(R.string.custom_css)) },
                    shape = MaterialTheme.shapes.medium,
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = WeblyDesign.page, vertical = WeblyDesign.small),
                )
                OutlinedTextField(
                    value = draft.customJs,
                    onValueChange = { draft = draft.copy(customJs = it) },
                    label = { Text(stringResource(R.string.custom_js)) },
                    shape = MaterialTheme.shapes.medium,
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, textDirection = TextDirection.Ltr),
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = WeblyDesign.page, vertical = WeblyDesign.small),
                )
            }

            if (!isNew) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = WeblyDesign.tile, vertical = WeblyDesign.gap),
                ) {
                    Icon(Icons.Outlined.Delete, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.delete_site_title), color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.size(WeblyDesign.touch))
        }
    }

    ApkBuildDialogs(apkBuilder, snackbar)

    cropSource?.let { src ->
        CropDialog(src, onDismiss = { cropSource = null }) { cropped ->
            pendingIcon = IconStore.squareCrop(cropped, IconStore.SIZE)
            cropSource = null
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_site_title)) },
            text = { Text(stringResource(R.string.delete_site_message, existing.name)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    deleteSite(context, repo, existing)
                    onClose()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

private val LOCK_TIMEOUTS = listOf(0, 30, 60, 300, 900)
private val TEXT_ZOOMS = listOf(75, 90, 100, 115, 130, 150, 175, 200)
private val AUTO_REFRESH = listOf(0, 1, 5, 15, 30, 60)

@Composable
private fun IconSourceRow(title: String, icon: ImageVector, loading: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !loading, role = Role.Button, onClick = onClick)
            .heightIn(min = WeblyDesign.touch)
            .padding(horizontal = WeblyDesign.tile, vertical = WeblyDesign.small),
        horizontalArrangement = Arrangement.spacedBy(WeblyDesign.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(icon)
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (loading) {
            CircularProgressIndicator(Modifier.size(WeblyDesign.compactIcon), strokeWidth = WeblyDesign.shadow)
        }
    }
}

@Composable fun timeoutLabel(sec: Int) = when (sec) {
    0 -> stringResource(R.string.timeout_immediately)
    in 1..59 -> stringResource(R.string.timeout_seconds, sec)
    else -> stringResource(R.string.timeout_minutes, sec / 60)
}

@Composable private fun refreshLabel(min: Int) =
    if (min == 0) stringResource(R.string.off) else stringResource(R.string.timeout_minutes, min)

/** New sites get their real website icon in the background (if the user didn't choose one). */
private fun autoFetchIcon(repo: SiteRepository, site: Site) {
    AppScope.launch {
        val bmp = FaviconFetcher.fetch(site.url) ?: return@launch
        if (bmp.width < 32) return@launch
        val current = repo.get(site.id) ?: return@launch
        if (current.iconType != IconType.LETTER) return@launch
        repo.icons.save(site.id, bmp)
        repo.update(site.id) { it.copy(iconType = IconType.IMAGE, iconVersion = System.currentTimeMillis()) }
    }
}

@Composable private fun darkModeLabel(d: DarkMode) = stringResource(
    when (d) { DarkMode.FOLLOW_SYSTEM -> R.string.follow_system; DarkMode.LIGHT -> R.string.light; DarkMode.DARK -> R.string.dark },
)

@Composable private fun orientationLabel(o: Orientation) = stringResource(
    when (o) { Orientation.AUTO -> R.string.orientation_auto; Orientation.PORTRAIT -> R.string.orientation_portrait; Orientation.LANDSCAPE -> R.string.orientation_landscape },
)

@Composable private fun backLabel(b: BackBehavior) = stringResource(
    when (b) { BackBehavior.WEBVIEW_HISTORY -> R.string.back_history; BackBehavior.EXIT -> R.string.back_exit },
)

@Composable private fun cacheLabel(c: CacheMode) = stringResource(
    when (c) { CacheMode.DEFAULT -> R.string.cache_default; CacheMode.CACHE_FIRST -> R.string.cache_first; CacheMode.NO_CACHE -> R.string.cache_none },
)

@Composable private fun permissionLabel(p: SitePermission) = stringResource(
    when (p) {
        SitePermission.CAMERA -> R.string.perm_camera
        SitePermission.MICROPHONE -> R.string.perm_microphone
        SitePermission.LOCATION -> R.string.perm_location
        SitePermission.NOTIFICATIONS -> R.string.perm_notifications
    },
)

private fun permissionIcon(p: SitePermission) = when (p) {
    SitePermission.CAMERA -> Icons.Outlined.PhotoCamera
    SitePermission.MICROPHONE -> Icons.Outlined.Mic
    SitePermission.LOCATION -> Icons.Outlined.LocationOn
    SitePermission.NOTIFICATIONS -> Icons.Outlined.Notifications
}

@Composable private fun decisionLabel(d: PermissionDecision) = stringResource(
    when (d) { PermissionDecision.ASK -> R.string.ask; PermissionDecision.ALLOW -> R.string.allow; PermissionDecision.DENY -> R.string.block },
)

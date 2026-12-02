package com.koodo.webly.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBarDefaults
import com.koodo.webly.data.UrlUtils
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koodo.webly.R
import com.koodo.webly.apk.AppStatus
import com.koodo.webly.apk.SiteAppBuilder
import com.koodo.webly.data.ActivityLog
import com.koodo.webly.data.AppSettings
import com.koodo.webly.data.HealthCheck
import com.koodo.webly.data.HealthResult
import com.koodo.webly.data.LogEvent
import com.koodo.webly.data.Site
import com.koodo.webly.data.SiteRepository
import com.koodo.webly.data.SiteTransfer
import com.koodo.webly.data.SortMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SitesScreen(
    repo: SiteRepository,
    settings: AppSettings,
    onEdit: (String) -> Unit,
    onAdd: () -> Unit,
    onLog: () -> Unit,
    onLockNow: (() -> Unit)?,
    bottomBar: @Composable () -> Unit = {},
) {
    val sites by repo.sites.collectAsStateWithLifecycle()
    val sort by settings.sortMode.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val apkBuilder = rememberApkBuildController(snackbar)
    var toDelete by remember { mutableStateOf<Site?>(null) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var health by remember { mutableStateOf<Map<String, HealthResult?>?>(null) }

    // Installed versions of the generated apps; refreshed whenever we come back (e.g. from the installer).
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val installed by produceState(emptyMap<String, String?>(), sites, refresh, apkBuilder.building) {
        value = withContext(Dispatchers.IO) { sites.associate { it.id to SiteAppBuilder.installedVersion(context, it) } }
    }
    val statusOf = { s: Site -> SiteAppBuilder.status(s, installed[s.id]) }

    val categories = sites.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    val visible = sites
        .filter { category == null || it.category.trim() == category }
        .filter { query.isBlank() || it.name.contains(query, true) || it.url.contains(query, true) || it.category.contains(query, true) }
        .let { list ->
            when (sort) {
                SortMode.CUSTOM -> list
                SortMode.NAME -> list.sortedBy { it.name.lowercase() }
                SortMode.NEWEST -> list.sortedByDescending { it.createdAt }
                SortMode.STATUS -> list.sortedBy { statusOf(it).ordinal }
            }
        }
    val outdated = sites.filter { statusOf(it) == AppStatus.UPDATE_AVAILABLE }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Surface(shape = WeblyDesign.pill, color = WeblyDesign.wordmarkBackground) {
                        Image(
                            painterResource(R.drawable.webly_wordmark),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier.width(WeblyDesign.wordmarkWidth).padding(horizontal = WeblyDesign.gap, vertical = WeblyDesign.small),
                        )
                    }
                },
                actions = {
                    if (onLockNow != null) IconButton(onClick = onLockNow) { Icon(Icons.Default.Lock, stringResource(R.string.lock_now)) }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, stringResource(R.string.more_options)) }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.update_all, outdated.size)) },
                                leadingIcon = { Icon(Icons.Default.SystemUpdate, null) },
                                enabled = outdated.isNotEmpty(),
                                onClick = { menuOpen = false; apkBuilder.startBatch(outdated) },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.check_sites)) },
                                leadingIcon = { Icon(Icons.Default.NetworkCheck, null) },
                                onClick = {
                                    menuOpen = false
                                    health = sites.associate { it.id to null }
                                    scope.launch {
                                        val results = sites.map { s -> async(Dispatchers.IO) { s.id to HealthCheck.check(s.url) } }.awaitAll()
                                        health = results.toMap()
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.import_from_clipboard)) },
                                leadingIcon = { Icon(Icons.Default.ContentPaste, null) },
                                onClick = {
                                    menuOpen = false
                                    val text = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                                        .primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                                    val site = text?.let { SiteTransfer.decode(it) }
                                    if (site == null) scope.launch { snackbar.showSnackbar(context.getString(R.string.import_link_invalid)) }
                                    else {
                                        val copy = site.copy(id = repo.newId(), createdAt = System.currentTimeMillis())
                                        repo.upsert(copy)
                                        ActivityLog.get(context).add(LogEvent.IMPORTED, copy.name)
                                        onEdit(copy.id)
                                    }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.activity_log)) },
                                leadingIcon = { Icon(Icons.Default.History, null) },
                                onClick = { menuOpen = false; onLog() },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(WeblyDesign.gridMinimum),
            modifier = Modifier.fillMaxSize().padding(padding).testTag("sites_list"),
            contentPadding = PaddingValues(
                start = WeblyDesign.page, end = WeblyDesign.page,
                top = WeblyDesign.gap, bottom = WeblyDesign.section,
            ),
            horizontalArrangement = Arrangement.spacedBy(WeblyDesign.gap),
            verticalArrangement = Arrangement.spacedBy(WeblyDesign.gap),
        ) {
            item(key = "stats", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(WeblyDesign.tile)) {
                    Column {
                        Text(stringResource(R.string.dashboard_title), style = MaterialTheme.typography.headlineLarge)
                        Text(
                            stringResource(R.string.dashboard_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Summary(
                        total = sites.size,
                        installed = installed.values.count { it != null },
                        updates = outdated.size,
                        onUpdates = { apkBuilder.startBatch(outdated) },
                    )
                    androidx.compose.material3.Button(
                        onClick = onAdd,
                        shape = WeblyDesign.pill,
                        colors = weblyActionColors(),
                        border = BorderStroke(WeblyDesign.hairline, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().height(WeblyDesign.action).testTag("add_site"),
                    ) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(WeblyDesign.small))
                        Text(stringResource(R.string.add_site))
                    }
                }
            }
            item(key = "heading", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.nav_sites),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = WeblyDesign.small),
                )
            }
            if (sites.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(WeblyDesign.section),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(WeblyDesign.small),
                        ) {
                            IconBubble(Icons.Default.Public, size = 52)
                            Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.empty_message),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                return@LazyVerticalGrid
            }
            item(key = "search", span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_sites)) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = if (query.isNotEmpty()) ({ IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, stringResource(R.string.close)) } }) else null,
                    shape = WeblyDesign.pill,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("search_field"),
                )
            }
            item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(WeblyDesign.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        FilterChip(
                            selected = sort != SortMode.CUSTOM,
                            shape = WeblyDesign.pill,
                            onClick = { sortOpen = true },
                            label = { Text(sortLabel(sort)) },
                            leadingIcon = { Icon(Icons.Default.Sort, null, Modifier.size(WeblyDesign.compactIcon)) },
                        )
                        DropdownMenu(expanded = sortOpen, onDismissRequest = { sortOpen = false }) {
                            SortMode.entries.forEach { m ->
                                DropdownMenuItem(text = { Text(sortLabel(m)) }, onClick = { sortOpen = false; settings.setSortMode(m) })
                            }
                        }
                    }
                    FilterChip(shape = WeblyDesign.pill, selected = category == null, onClick = { category = null }, label = { Text(stringResource(R.string.all_categories)) })
                    categories.forEach { c ->
                        FilterChip(shape = WeblyDesign.pill, selected = category == c, onClick = { category = if (category == c) null else c }, label = { Text(c) })
                    }
                }
            }
            if (visible.isEmpty()) {
                item(key = "none", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        stringResource(R.string.no_results),
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            itemsIndexed(visible, key = { _, site -> site.id }) { position, site ->
                val index = sites.indexOf(site)
                SiteCard(
                    site = site,
                    modifier = Modifier.animateItem(),
                    position = position,
                    repo = repo,
                    status = statusOf(site),
                    installedVersion = installed[site.id],
                    canMove = sort == SortMode.CUSTOM && category == null && query.isBlank(),
                    canMoveUp = index > 0,
                    canMoveDown = index < sites.lastIndex,
                    onEdit = { onEdit(site.id) },
                    onMove = { repo.move(site.id, it) },
                    onBuild = { apkBuilder.start(site) },
                    onOpenApp = { SiteAppBuilder.launch(context, site) },
                    onDuplicate = {
                        val copy = duplicateSite(context, repo, site)
                        scope.launch { snackbar.showSnackbar(context.getString(R.string.duplicated, copy.name)) }
                    },
                    onShare = { shareSite(context, site) },
                    onAppInfo = { SiteAppBuilder.openAppInfo(context, site) },
                    onUninstall = { SiteAppBuilder.uninstall(context, site) },
                    onDelete = { toDelete = site },
                )
            }
        }
    }

    ApkBuildDialogs(apkBuilder, snackbar)

    health?.let { results ->
        AlertDialog(
            onDismissRequest = { health = null },
            title = { Text(stringResource(R.string.check_sites)) },
            text = {
                LazyColumn {
                    items(sites, key = { it.id }) { s ->
                        val r = results[s.id]
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(s.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            when {
                                r == null -> CircularProgressIndicator(Modifier.size(WeblyDesign.compactIcon), strokeWidth = 2.dp)
                                r.ok -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(WeblyDesign.tile))
                                    Spacer(Modifier.width(WeblyDesign.small))
                                    Text("${r.code} · ${r.millis} ms", color = MaterialTheme.colorScheme.tertiary)
                                }
                                else -> Text(if (r.code > 0) "${r.code}" else r.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { health = null }) { Text(stringResource(R.string.close)) } },
        )
    }

    toDelete?.let { site ->
        val isInstalled = installed[site.id] != null
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.delete_site_title)) },
            text = { Text(stringResource(if (isInstalled) R.string.delete_site_message_installed else R.string.delete_site_message, site.name)) },
            confirmButton = {
                TextButton(onClick = {
                    deleteSite(context, repo, site)
                    if (isInstalled) SiteAppBuilder.uninstall(context, site)
                    toDelete = null
                }) { Text(stringResource(if (isInstalled) R.string.delete_and_uninstall else R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }
}

@Composable
private fun Summary(total: Int, installed: Int, updates: Int, onUpdates: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(WeblyDesign.gap),
            horizontalArrangement = Arrangement.spacedBy(WeblyDesign.small),
        ) {
            SummaryStat(R.string.stat_sites, total, Modifier.weight(1f).testTag("stat_sites"))
            SummaryStat(R.string.stat_installed, installed, Modifier.weight(1f).testTag("stat_installed"))
            SummaryStat(
                R.string.stat_updates,
                updates,
                Modifier.weight(1f).testTag("stat_updates"),
                if (updates > 0) onUpdates else null,
            )
        }
    }
}

@Composable
private fun SummaryStat(label: Int, value: Int, modifier: Modifier, onClick: (() -> Unit)? = null) {
    val action = if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)
    Column(
        modifier.clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .then(action).padding(vertical = WeblyDesign.small, horizontal = WeblyDesign.small),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value.toString(), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun sortLabel(m: SortMode) = stringResource(
    when (m) {
        SortMode.CUSTOM -> R.string.sort_custom
        SortMode.NAME -> R.string.sort_name
        SortMode.NEWEST -> R.string.sort_newest
        SortMode.STATUS -> R.string.sort_status
    },
)

@Composable
fun statusLabel(status: AppStatus) = stringResource(
    when (status) {
        AppStatus.NOT_BUILT -> R.string.status_not_built
        AppStatus.NOT_INSTALLED -> R.string.status_not_installed
        AppStatus.UPDATE_AVAILABLE -> R.string.status_update
        AppStatus.UP_TO_DATE -> R.string.status_installed
    },
)

@Composable
fun statusColor(status: AppStatus) = when (status) {
    AppStatus.NOT_BUILT -> MaterialTheme.colorScheme.onSurfaceVariant
    AppStatus.NOT_INSTALLED -> MaterialTheme.colorScheme.primary
    AppStatus.UPDATE_AVAILABLE -> MaterialTheme.colorScheme.secondary
    AppStatus.UP_TO_DATE -> MaterialTheme.colorScheme.tertiary
}

@Composable
fun StatusBadge(status: AppStatus) = Pill(statusLabel(status), statusColor(status))

fun deleteSite(context: Context, repo: SiteRepository, site: Site) {
    repo.delete(site.id)
    ActivityLog.get(context).add(LogEvent.DELETED, site.name)
}

fun duplicateSite(context: Context, repo: SiteRepository, site: Site): Site {
    val copy = site.copy(
        id = repo.newId(),
        name = context.getString(R.string.copy_suffix, site.name),
        createdAt = System.currentTimeMillis(),
        lastBuiltAt = 0, builtHash = "", builtVersionName = "", openCount = 0, lastOpened = 0,
    )
    repo.icons.file(site.id).takeIf { it.exists() }?.copyTo(repo.icons.file(copy.id), overwrite = true)
    repo.upsert(copy)
    ActivityLog.get(context).add(LogEvent.DUPLICATED, copy.name)
    return copy
}

fun shareSite(context: Context, site: Site) {
    val text = context.getString(R.string.share_site_text, site.name, site.url) + "\n\n" + SiteTransfer.encode(site)
    context.startActivity(
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), context.getString(R.string.share_settings)),
    )
}

@Composable
fun rememberSiteIcon(repo: SiteRepository, site: Site, size: Int = 128): Bitmap? {
    val state by produceState<Bitmap?>(null, site.id, site.iconType, site.iconColor, site.iconVersion, site.name) {
        value = withContext(Dispatchers.IO) { repo.icons.load(site, size) }
    }
    return state
}

@Composable
private fun SiteCard(
    site: Site,
    modifier: Modifier,
    position: Int,
    repo: SiteRepository,
    status: AppStatus,
    installedVersion: String?,
    canMove: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onBuild: () -> Unit,
    onOpenApp: () -> Unit,
    onDuplicate: () -> Unit,
    onShare: () -> Unit,
    onAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val isInstalled = installedVersion != null
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.975f else 1f, label = "Site press")
    val appearance = listAppearance(position)
    Surface(
        onClick = onEdit,
        interactionSource = interaction,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = WeblyDesign.shadow,
        modifier = modifier.fillMaxWidth().testTag("site_card").graphicsLayer {
            scaleX = scale
            scaleY = scale
            alpha = appearance
        },
    ) {
        Column(
            Modifier.padding(WeblyDesign.tile),
            verticalArrangement = Arrangement.spacedBy(WeblyDesign.small),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SiteIcon(rememberSiteIcon(repo, site), 44)
                Spacer(Modifier.weight(1f))
                if (site.lockEnabled) {
                    Icon(Icons.Default.Lock, stringResource(R.string.lock_enabled), Modifier.size(WeblyDesign.tile))
                }
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, stringResource(R.string.more_options))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.edit)) }, leadingIcon = { Icon(Icons.Default.Edit, null) }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(
                            text = { Text(stringResource(if (isInstalled) R.string.update_apk else R.string.build_apk)) },
                            leadingIcon = { Icon(Icons.Default.Android, null) },
                            onClick = { menu = false; onBuild() },
                        )
                        DropdownMenuItem(text = { Text(stringResource(R.string.duplicate)) }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) }, onClick = { menu = false; onDuplicate() })
                        DropdownMenuItem(text = { Text(stringResource(R.string.share_settings)) }, leadingIcon = { Icon(Icons.Default.Share, null) }, onClick = { menu = false; onShare() })
                        if (canMove && canMoveUp) DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, leadingIcon = { Icon(Icons.Default.KeyboardArrowUp, null) }, onClick = { menu = false; onMove(-1) })
                        if (canMove && canMoveDown) DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, leadingIcon = { Icon(Icons.Default.KeyboardArrowDown, null) }, onClick = { menu = false; onMove(1) })
                        if (isInstalled) {
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text(stringResource(R.string.app_info)) }, leadingIcon = { Icon(Icons.Default.Info, null) }, onClick = { menu = false; onAppInfo() })
                            DropdownMenuItem(text = { Text(stringResource(R.string.uninstall_app)) }, leadingIcon = { Icon(Icons.Default.DeleteForever, null) }, onClick = { menu = false; onUninstall() })
                        }
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text(stringResource(R.string.delete)) }, leadingIcon = { Icon(Icons.Default.Delete, null) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            Text(site.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                UrlUtils.host(site.url) ?: site.url,
                style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Ltr),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            StatusBadge(status)
            if (site.category.isNotBlank()) Pill(site.category, MaterialTheme.colorScheme.secondary)
            if (isInstalled) {
                FilledTonalIconButton(onClick = onOpenApp) {
                    Icon(Icons.Default.PlayArrow, stringResource(R.string.open_app))
                }
            }
        }
    }
}

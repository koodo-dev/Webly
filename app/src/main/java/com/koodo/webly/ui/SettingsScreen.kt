package com.koodo.webly.ui

import android.content.ComponentName
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koodo.webly.BuildConfig
import com.koodo.webly.R
import com.koodo.webly.data.ActivityLog
import com.koodo.webly.data.LogEvent
import com.koodo.webly.lock.LockManager
import com.koodo.webly.lock.LockView
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import com.koodo.webly.data.AppLanguage
import com.koodo.webly.data.AppSettings
import com.koodo.webly.data.AppTheme
import com.koodo.webly.data.Backup
import com.koodo.webly.data.LauncherIconStyle
import com.koodo.webly.data.SiteRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun backupExtras(context: android.content.Context) =
    mapOf(com.koodo.webly.apk.SiteAppBuilder.KEY_FILE to com.koodo.webly.apk.SiteAppBuilder.keyFile(context))

fun currentLanguage(): AppLanguage {
    val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    return when {
        tag.isEmpty() -> AppLanguage.SYSTEM
        tag.startsWith("ar") -> AppLanguage.ARABIC
        else -> AppLanguage.ENGLISH
    }
}

fun applyLanguage(lang: AppLanguage) {
    AppCompatDelegate.setApplicationLocales(
        if (lang == AppLanguage.SYSTEM) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(lang.tag),
    )
}

fun applyTheme(theme: AppTheme) {
    AppCompatDelegate.setDefaultNightMode(
        when (theme) {
            AppTheme.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            AppTheme.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            AppTheme.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(repo: SiteRepository, settings: AppSettings, lock: LockManager, onLockChanged: () -> Unit, bottomBar: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val theme by settings.theme.collectAsStateWithLifecycle()
    val iconStyle by settings.iconStyle.collectAsStateWithLifecycle()
    val sites by repo.sites.collectAsStateWithLifecycle()
    var lockOn by remember { mutableStateOf(lock.hasPin) }
    var biometric by remember { mutableStateOf(lock.biometricEnabled) }
    var timeout by remember { mutableStateOf(lock.timeoutSec) }
    /** PIN pad dialog: SET a new PIN, or VERIFY the current one before a sensitive change. */
    var pinStep by remember { mutableStateOf<PinStep?>(null) }
    var cacheSize by remember { mutableStateOf(buildCacheSize(context)) }
    val log = remember { ActivityLog.get(context) }
    val language = remember { currentLanguage() }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)!!.use { Backup.export(repo, it, backupExtras(context)) } }.isSuccess
            }
            if (ok) ActivityLog.get(context).add(LogEvent.EXPORTED, "${repo.sites.value.size}")
            snackbar.showSnackbar(context.getString(if (ok) R.string.export_done else R.string.export_failed))
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)!!.use { Backup.import(repo, it, backupExtras(context)) } }.getOrNull()
            }
            if (count != null) ActivityLog.get(context).add(LogEvent.IMPORTED, "$count")
            snackbar.showSnackbar(
                if (count != null) context.getString(R.string.import_done, count) else context.getString(R.string.import_failed),
            )
        }
    }

    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    Scaffold(
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            PageHeading(R.string.app_settings, R.string.settings_subtitle)
            SettingsGroup(stringResource(R.string.section_look), Icons.Outlined.Palette) {
                ChoiceRow(
                    stringResource(R.string.language), language, AppLanguage.entries,
                    { stringResource(when (it) { AppLanguage.SYSTEM -> R.string.follow_system; AppLanguage.ARABIC -> R.string.lang_arabic; AppLanguage.ENGLISH -> R.string.lang_english }) },
                    icon = Icons.Outlined.Translate,
                ) { applyLanguage(it) }
                RowDivider()
                ChoiceRow(
                    stringResource(R.string.app_theme), theme, AppTheme.entries,
                    { stringResource(when (it) { AppTheme.SYSTEM -> R.string.follow_system; AppTheme.LIGHT -> R.string.light; AppTheme.DARK -> R.string.dark }) },
                    icon = Icons.Outlined.DarkMode,
                ) { settings.setTheme(it); applyTheme(it) }
                RowDivider()
                Column(Modifier.padding(WeblyDesign.tile)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Outlined.AppShortcut)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(stringResource(R.string.app_icon), style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(R.string.app_icon_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = WeblyDesign.gap), horizontalArrangement = Arrangement.SpaceEvenly) {
                        LauncherIconStyle.entries.forEach { style ->
                            val res = when (style) {
                                LauncherIconStyle.CLASSIC -> R.mipmap.ic_launcher
                                LauncherIconStyle.DARK -> R.mipmap.ic_launcher_dark
                                LauncherIconStyle.SUNSET -> R.mipmap.ic_launcher_sunset
                            }
                            // Adaptive launcher icons can't go through painterResource: render them to a bitmap.
                            val bitmap = remember(res) {
                                androidx.core.content.ContextCompat.getDrawable(context, res)!!.toBitmap(192, 192).asImageBitmap()
                            }
                            val selected = style == iconStyle
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.clip(MaterialTheme.shapes.medium)
                                    .selectable(selected = selected, role = Role.RadioButton) { if (!selected) switchLauncherIcon(context, settings, style) }
                                    .padding(WeblyDesign.small),
                            ) {
                                Image(
                                    bitmap, contentDescription = null,
                                    modifier = Modifier.size(60.dp).clip(CircleShape)
                                        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                                )
                                RadioButton(selected = selected, onClick = null)
                            }
                        }
                    }
                }
            }

            SettingsGroup(stringResource(R.string.section_security), Icons.Outlined.Shield) {
                SwitchRow(stringResource(R.string.app_lock), lockOn, stringResource(R.string.app_lock_desc), tag = "switch_app_lock", icon = Icons.Outlined.Lock) { on ->
                    pinStep = if (on) PinStep.SET else PinStep.VERIFY_THEN_OFF
                }
                if (lockOn) {
                    RowDivider()
                    SwitchRow(stringResource(R.string.lock_biometric), biometric, icon = Icons.Outlined.Fingerprint) { biometric = it; lock.biometricEnabled = it }
                    RowDivider()
                    ChoiceRow(stringResource(R.string.lock_timeout), timeout, listOf(0, 30, 60, 300, 900), { timeoutLabel(it) }, icon = Icons.Outlined.Timer) {
                        timeout = it; lock.timeoutSec = it
                    }
                    RowDivider()
                    ActionRow(stringResource(R.string.change_pin), Icons.Outlined.Password) { pinStep = PinStep.VERIFY_THEN_SET }
                }
            }

            SettingsGroup(stringResource(R.string.backup), Icons.Outlined.Backup) {
                ActionRow(stringResource(R.string.export_sites), Icons.Outlined.Upload, stringResource(R.string.export_desc)) {
                    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                    exporter.launch("Webly-backup-$stamp.zip")
                }
                RowDivider()
                ActionRow(stringResource(R.string.import_sites), Icons.Outlined.Download, stringResource(R.string.import_desc)) {
                    importer.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                }
            }

            SettingsGroup(stringResource(R.string.section_storage), Icons.Outlined.Storage) {
                Text(
                    stringResource(R.string.storage_summary, sites.size, android.text.format.Formatter.formatShortFileSize(context, cacheSize)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = WeblyDesign.tile, vertical = 10.dp),
                )
                RowDivider()
                ActionRow(stringResource(R.string.clear_build_cache), Icons.Outlined.CleaningServices) {
                    java.io.File(context.cacheDir, "apks").deleteRecursively()
                    cacheSize = buildCacheSize(context)
                }
                RowDivider()
                ActionRow(stringResource(R.string.clear_log), Icons.Outlined.History) {
                    log.clear()
                    scope.launch { snackbar.showSnackbar(context.getString(R.string.log_cleared)) }
                }
            }

            Text(
                "Webly ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(WeblyDesign.section),
            )
        }
    }

    when (pinStep) {
        PinStep.SET -> PinDialog(lock, LockView.Mode.SET, stringResource(R.string.lock_create_title, stringResource(R.string.app_name))) { ok ->
            pinStep = null
            if (ok) {
                lockOn = true
                log.add(LogEvent.LOCK_ON)
                onLockChanged()
            }
        }
        PinStep.VERIFY_THEN_OFF, PinStep.VERIFY_THEN_SET -> {
            val step = pinStep
            PinDialog(lock, LockView.Mode.UNLOCK, stringResource(R.string.lock_enter_pin)) { ok ->
                pinStep = null
                if (ok && step == PinStep.VERIFY_THEN_OFF) {
                    lock.clearPin()
                    lockOn = false
                    log.add(LogEvent.LOCK_OFF)
                    onLockChanged()
                } else if (ok) pinStep = PinStep.SET
            }
        }
        null -> {}
    }
    }
}

private enum class PinStep { SET, VERIFY_THEN_OFF, VERIFY_THEN_SET }

private fun buildCacheSize(context: android.content.Context): Long =
    java.io.File(context.cacheDir, "apks").listFiles()?.sumOf { it.length() } ?: 0L

/** Full-screen PIN pad shown on top of the current screen (same window, so it is always visible). */
@Composable
fun PinDialog(lock: LockManager, mode: LockView.Mode, title: String, onResult: (Boolean) -> Unit) {
    val activity = LocalContext.current as androidx.fragment.app.FragmentActivity
    androidx.activity.compose.BackHandler { onResult(false) }
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = Modifier.fillMaxSize().testTag("pin_dialog"),
        factory = { LockView(activity, lock, mode, title, activity.getColor(R.color.brand)) { ok -> onResult(ok) } },
    )
}

@Composable
fun ActionRow(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = WeblyDesign.tile, vertical = WeblyDesign.gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RadioRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = WeblyDesign.tile, vertical = WeblyDesign.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(WeblyDesign.gap))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Enables the chosen launcher <activity-alias> and disables the others. */
fun switchLauncherIcon(context: android.content.Context, settings: AppSettings, style: LauncherIconStyle) {
    val pm = context.packageManager
    pm.setComponentEnabledSetting(
        ComponentName(context, style.aliasName),
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP,
    )
    LauncherIconStyle.entries.filter { it != style }.forEach {
        pm.setComponentEnabledSetting(
            ComponentName(context, it.aliasName),
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP,
        )
    }
    settings.setIconStyle(style)
}

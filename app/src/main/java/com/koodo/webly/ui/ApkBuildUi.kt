package com.koodo.webly.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.koodo.webly.R
import com.koodo.webly.apk.SiteAppBuilder
import com.koodo.webly.data.Site
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** State of "turn this site into its own APK". */
@Stable
class ApkBuildController internal constructor(
    private val scope: CoroutineScope,
    private val context: android.content.Context,
    private val snackbar: SnackbarHostState,
) {
    var building by mutableStateOf(false); internal set
    var progress by mutableStateOf(""); internal set
    var result by mutableStateOf<Pair<Site, File>?>(null); internal set
    /** Results of "Update all": each built app waiting to be installed. */
    var batch by mutableStateOf<List<Pair<Site, File>>?>(null); internal set

    fun startBatch(sites: List<Site>) {
        if (building || sites.isEmpty()) return
        building = true
        scope.launch {
            val done = mutableListOf<Pair<Site, File>>()
            sites.forEachIndexed { i, site ->
                progress = context.getString(R.string.building_n_of, i + 1, sites.size, site.name)
                withContext(Dispatchers.Default) { runCatching { SiteAppBuilder.build(context, site) } }
                    .onSuccess { done += site to it }
            }
            building = false
            progress = ""
            batch = done
        }
    }

    fun start(site: Site) {
        if (building) return
        building = true
        scope.launch {
            val apk = withContext(Dispatchers.Default) { runCatching { SiteAppBuilder.build(context, site) } }
            building = false
            apk.onSuccess { result = site to it }
                .onFailure { snackbar.showSnackbar(context.getString(R.string.apk_failed, it.message ?: it.javaClass.simpleName)) }
        }
    }
}

@Composable
fun rememberApkBuildController(snackbar: SnackbarHostState): ApkBuildController {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    return remember { ApkBuildController(scope, context, snackbar) }
}

/** Progress + "App ready: Install / Save APK" dialogs. */
@Composable
fun ApkBuildDialogs(controller: ApkBuildController, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingSave by remember { mutableStateOf<File?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")) { uri ->
        val src = pendingSave
        pendingSave = null
        if (uri == null || src == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)!!.use { out -> src.inputStream().use { it.copyTo(out) } } }.isSuccess
            }
            snackbar.showSnackbar(context.getString(if (ok) R.string.apk_saved else R.string.export_failed))
        }
    }

    if (controller.building) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            text = {
                androidx.compose.foundation.layout.Column(
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(WeblyDesign.tile),
                ) {
                    Text(controller.progress.ifEmpty { stringResource(R.string.building_apk) })
                    androidx.compose.material3.LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
        )
    }

    controller.batch?.let { list ->
        val installed = remember(list) { androidx.compose.runtime.mutableStateListOf<String>() }
        AlertDialog(
            onDismissRequest = { controller.batch = null },
            title = { Text(stringResource(R.string.update_all_ready, list.size)) },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text(stringResource(R.string.update_all_hint))
                    list.forEach { (site, apk) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(site.name, modifier = Modifier.weight(1f))
                            TextButton(enabled = site.id !in installed, onClick = {
                                if (!SiteAppBuilder.canInstall(context)) {
                                    SiteAppBuilder.openInstallPermissionSettings(context)
                                } else if (SiteAppBuilder.install(context, apk)) installed += site.id
                            }) { Text(stringResource(R.string.install)) }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { controller.batch = null }) { Text(stringResource(R.string.close)) } },
        )
    }

    controller.result?.let { (site, apk) ->
        AlertDialog(
            onDismissRequest = { controller.result = null },
            modifier = Modifier.testTag("apk_ready"),
            title = { Text(stringResource(R.string.apk_ready_title)) },
            text = { Text(stringResource(R.string.apk_ready_message, site.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (!SiteAppBuilder.canInstall(context)) {
                            scope.launch { snackbar.showSnackbar(context.getString(R.string.allow_installs)) }
                            SiteAppBuilder.openInstallPermissionSettings(context)
                        } else {
                            SiteAppBuilder.install(context, apk)
                            controller.result = null
                        }
                    },
                    modifier = Modifier.testTag("install_apk"),
                ) { Text(stringResource(R.string.install)) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { pendingSave = apk; saver.launch(apk.name) }, modifier = Modifier.testTag("save_apk")) {
                        Text(stringResource(R.string.save_apk))
                    }
                    TextButton(onClick = { controller.result = null }) { Text(stringResource(R.string.close)) }
                }
            },
        )
    }
}

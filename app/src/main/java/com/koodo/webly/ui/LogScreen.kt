package com.koodo.webly.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.InstallMobile
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.outlined.History
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.koodo.webly.R
import com.koodo.webly.data.ActivityLog
import com.koodo.webly.data.LogEvent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogScreen(bottomBar: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val log = remember { ActivityLog.get(context) }
    val entries by log.entries.collectAsStateWithLifecycle()
    Scaffold(bottomBar = bottomBar) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = WeblyDesign.section),
            verticalArrangement = Arrangement.spacedBy(WeblyDesign.small),
        ) {
            item { PageHeading(R.string.activity_log, R.string.log_subtitle) }
            if (entries.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = WeblyDesign.page),
                    ) {
                        Column(
                            Modifier.padding(WeblyDesign.section),
                            verticalArrangement = Arrangement.spacedBy(WeblyDesign.gap),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            IconBubble(Icons.Outlined.History, size = 52)
                            Text(
                                stringResource(R.string.log_empty),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            itemsIndexed(entries) { position, e ->
                val appearance = listAppearance(position)
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    modifier = Modifier.padding(horizontal = WeblyDesign.page).graphicsLayer { alpha = appearance },
                ) {
                    Row(Modifier.fillMaxWidth().padding(WeblyDesign.tile), verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(
                            when (e.event) {
                                LogEvent.ADDED -> Icons.Outlined.Add
                                LogEvent.EDITED -> Icons.Outlined.Edit
                                LogEvent.DELETED -> Icons.Outlined.Delete
                                LogEvent.BUILT -> Icons.Outlined.Android
                                LogEvent.INSTALL_STARTED -> Icons.Outlined.InstallMobile
                                LogEvent.UNINSTALL_STARTED -> Icons.Outlined.DeleteForever
                                LogEvent.DUPLICATED -> Icons.Outlined.ContentCopy
                                LogEvent.IMPORTED -> Icons.Outlined.Download
                                LogEvent.EXPORTED -> Icons.Outlined.Upload
                                LogEvent.LOCK_ON -> Icons.Outlined.Lock
                                LogEvent.LOCK_OFF -> Icons.Outlined.LockOpen
                                LogEvent.UNLOCK_FAILED -> Icons.Outlined.Warning
                            },
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(eventLabel(e.event, e.siteName), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                DateUtils.getRelativeDateTimeString(context, e.time, DateUtils.MINUTE_IN_MILLIS, DateUtils.WEEK_IN_MILLIS, 0).toString(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun eventLabel(e: LogEvent, name: String): String = stringResource(
    when (e) {
        LogEvent.ADDED -> R.string.log_added
        LogEvent.EDITED -> R.string.log_edited
        LogEvent.DELETED -> R.string.log_deleted
        LogEvent.BUILT -> R.string.log_built
        LogEvent.INSTALL_STARTED -> R.string.log_install
        LogEvent.UNINSTALL_STARTED -> R.string.log_uninstall
        LogEvent.DUPLICATED -> R.string.log_duplicated
        LogEvent.IMPORTED -> R.string.log_imported
        LogEvent.EXPORTED -> R.string.log_exported
        LogEvent.LOCK_ON -> R.string.log_lock_on
        LogEvent.LOCK_OFF -> R.string.log_lock_off
        LogEvent.UNLOCK_FAILED -> R.string.log_unlock_failed
    },
    name,
)

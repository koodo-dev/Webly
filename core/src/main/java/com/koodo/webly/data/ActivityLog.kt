package com.koodo.webly.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class LogEvent { ADDED, EDITED, DELETED, BUILT, INSTALL_STARTED, UNINSTALL_STARTED, DUPLICATED, IMPORTED, EXPORTED, LOCK_ON, LOCK_OFF, UNLOCK_FAILED }

data class LogEntry(val time: Long, val event: LogEvent, val siteName: String)

/** Recent management actions (kept locally, newest first, max 300). */
class ActivityLog private constructor(context: Context) {
    private val file = File(context.applicationContext.filesDir, "activity_log.json")
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<LogEntry>> = _entries

    private fun load(): List<LogEntry> = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val e = LogEvent.entries.firstOrNull { it.name == o.optString("e") } ?: return@mapNotNull null
            LogEntry(o.optLong("t"), e, o.optString("s"))
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun add(event: LogEvent, siteName: String = "") {
        val list = (listOf(LogEntry(System.currentTimeMillis(), event, siteName)) + _entries.value).take(300)
        _entries.value = list
        runCatching {
            file.writeText(JSONArray().apply {
                list.forEach { put(JSONObject().put("t", it.time).put("e", it.event.name).put("s", it.siteName)) }
            }.toString())
        }
    }

    @Synchronized
    fun clear() {
        _entries.value = emptyList()
        file.delete()
    }

    companion object {
        @Volatile private var instance: ActivityLog? = null
        fun get(context: Context): ActivityLog =
            instance ?: synchronized(this) { instance ?: ActivityLog(context).also { instance = it } }
    }
}

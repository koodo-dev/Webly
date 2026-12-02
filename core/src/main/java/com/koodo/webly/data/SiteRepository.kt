package com.koodo.webly.data

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Stores all site profiles in one JSON file in internal storage (survives app updates).
 * Writes are atomic; the list is exposed as a StateFlow for the Compose UI.
 */
class SiteRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val file = AtomicFile(File(appContext.filesDir, "sites.json"))
    private val lock = Any()
    private val _sites = MutableStateFlow(load())
    val sites: StateFlow<List<Site>> = _sites.asStateFlow()

    val icons = IconStore(appContext)

    private fun load(): List<Site> = runCatching {
        if (!file.baseFile.exists()) emptyList()
        else Site.listFromJson(JSONObject(String(file.readFully(), Charsets.UTF_8)))
    }.getOrDefault(emptyList())

    private fun persist(list: List<Site>) {
        val out = file.startWrite()
        try {
            out.write(Site.listToJson(list).toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
        _sites.value = list
    }

    fun get(id: String?): Site? = id?.let { i -> _sites.value.firstOrNull { it.id == i } }

    fun newId(): String = UUID.randomUUID().toString()

    /** Inserts or replaces a site (matched by id). New sites are appended to the end. */
    fun upsert(site: Site) = synchronized(lock) {
        val list = _sites.value.toMutableList()
        val idx = list.indexOfFirst { it.id == site.id }
        if (idx >= 0) list[idx] = site else list.add(site)
        persist(list)
    }

    fun delete(id: String) = synchronized(lock) {
        persist(_sites.value.filterNot { it.id == id })
        icons.delete(id)
    }

    fun move(id: String, delta: Int) = synchronized(lock) {
        val list = _sites.value.toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to !in list.indices) return@synchronized
        list.add(to, list.removeAt(from))
        persist(list)
    }

    fun update(id: String, transform: (Site) -> Site) = synchronized(lock) {
        val list = _sites.value.map { if (it.id == id) transform(it) else it }
        persist(list)
    }

    fun recordOpen(id: String) = update(id) { it.copy(openCount = it.openCount + 1, lastOpened = System.currentTimeMillis()) }

    fun setPermission(id: String, p: SitePermission, d: PermissionDecision) =
        update(id) { it.copy(permissions = it.permissions + (p to d)) }

    /** Replaces everything (used by import). */
    fun replaceAll(list: List<Site>) = synchronized(lock) { persist(list) }

    fun clearAll() = synchronized(lock) {
        _sites.value.forEach { icons.delete(it.id) }
        persist(emptyList())
    }

    companion object {
        @Volatile private var instance: SiteRepository? = null
        fun get(context: Context): SiteRepository =
            instance ?: synchronized(this) { instance ?: SiteRepository(context).also { instance = it } }
    }
}

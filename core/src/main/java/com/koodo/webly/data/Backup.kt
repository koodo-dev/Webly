package com.koodo.webly.data

import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup file = zip with sites.json + icons/<id>.png (+ extra files, e.g. the key that signs
 * generated site apps, so they can still be updated after reinstalling Webly).
 */
object Backup {
    fun export(repo: SiteRepository, out: OutputStream, extraFiles: Map<String, File> = emptyMap()) {
        ZipOutputStream(out).use { zip ->
            val sites = repo.sites.value
            zip.putNextEntry(ZipEntry("sites.json"))
            zip.write(Site.listToJson(sites).toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (s in sites) {
                val f = repo.icons.file(s.id)
                if (!f.exists()) continue
                zip.putNextEntry(ZipEntry("icons/${s.id}.png"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            for ((name, f) in extraFiles) {
                if (!f.exists()) continue
                zip.putNextEntry(ZipEntry("extra/$name"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** Merges the backup into the current list (same id = replaced). Returns the number of imported sites. */
    fun import(repo: SiteRepository, input: InputStream, extraFiles: Map<String, File> = emptyMap()): Int {
        var json: String? = null
        val icons = mutableMapOf<String, ByteArray>()
        val extras = mutableMapOf<String, ByteArray>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name
                when {
                    name == "sites.json" -> json = String(zip.readBytes(), Charsets.UTF_8)
                    name.startsWith("icons/") && name.endsWith(".png") && !name.contains("..") ->
                        icons[name.removePrefix("icons/").removeSuffix(".png")] = zip.readBytes()
                    name.startsWith("extra/") -> extras[name.removePrefix("extra/")] = zip.readBytes()
                }
            }
        }
        val imported = Site.listFromJson(JSONObject(json ?: error("sites.json missing")))
        require(imported.isNotEmpty()) { "No sites in backup" }
        val ids = imported.map { it.id }.toSet()
        val merged = repo.sites.value.filterNot { it.id in ids } + imported
        for (s in imported) {
            val bytes = icons[s.id] ?: continue
            if (s.id.contains('/') || s.id.contains('\\')) continue
            File(repo.icons.dir, "${s.id}.png").writeBytes(bytes)
        }
        // Restore extras only where missing locally (never replace a signing key in use).
        for ((name, f) in extraFiles) {
            val bytes = extras[name] ?: continue
            if (!f.exists()) f.writeBytes(bytes)
        }
        repo.replaceAll(merged)
        return imported.size
    }
}

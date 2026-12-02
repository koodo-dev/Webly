package com.koodo.webly.apk

import com.android.apksig.ApkSigner
import java.io.File
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** What goes into a generated site app. */
class SiteApkSpec(
    val packageName: String,
    val label: String,
    val versionCode: Int,
    val versionName: String,
    /** 432x432 PNG used as the adaptive launcher icon foreground (full bleed). */
    val launcherIconPng: ByteArray,
    /** Site profile JSON (same format Webly stores). */
    val siteJson: String,
    /** Optional in-app icon (task switcher, notifications). */
    val siteIconPng: ByteArray?,
)

/**
 * Builds a standalone app for one site from the embedded template APK: renames the package,
 * sets label + versionCode in the binary manifest, swaps the launcher icon, adds the site's
 * settings, then signs (APK Signature Scheme v2 + v3) with [SigningKey].
 * Pure JVM code, so it is unit-tested on the build machine against the real template.
 */
object ApkGenerator {
    const val TEMPLATE_PACKAGE = "com.koodo.weblytemplate"
    const val TEMPLATE_LABEL = "WeblyTemplateLabel"
    private const val TEMPLATE_VERSION_NAME = "1.0"

    fun packageNameFor(siteId: String): String {
        val hash = MessageDigest.getInstance("SHA-1").digest(siteId.toByteArray()).joinToString("") { "%02x".format(it) }
        return "com.webly.site.s" + hash.take(12)
    }

    /** Grows every minute, so each rebuild installs as an update of the previous one. */
    fun versionCodeNow(nowMillis: Long = System.currentTimeMillis()): Int =
        ((nowMillis - 1_704_067_200_000L) / 60_000L).toInt().coerceAtLeast(2)

    fun generate(template: File, placeholderIcon: ByteArray, spec: SiteApkSpec, key: SigningKey, output: File) {
        val unsigned = File(output.parentFile, output.name + ".unsigned")
        try {
            writeUnsigned(template, placeholderIcon, spec, unsigned)
            output.delete()
            ApkSigner.Builder(listOf(ApkSigner.SignerConfig.Builder("WEBLY", key.privateKey, listOf(key.certificate)).build()))
                .setInputApk(unsigned)
                .setOutputApk(output)
                .setMinSdkVersion(26)
                .setV1SigningEnabled(false)
                .setV2SigningEnabled(true)
                .setV3SigningEnabled(true)
                .build()
                .sign()
        } finally {
            unsigned.delete()
        }
    }

    private fun crc(bytes: ByteArray) = CRC32().apply { update(bytes) }.value

    private fun writeUnsigned(template: File, placeholderIcon: ByteArray, spec: SiteApkSpec, out: File) {
        val placeholderCrc = crc(placeholderIcon)
        var manifestPatched = false
        var iconReplaced = false
        ZipFile(template).use { zip ->
            ZipOutputStream(out.outputStream().buffered()).use { zos ->
                for (entry in zip.entries()) {
                    val name = entry.name
                    if (entry.isDirectory || isSignatureFile(name) || name == "assets/site.json" || name == "assets/site_icon.png") continue
                    var data = zip.getInputStream(entry).use { it.readBytes() }
                    when {
                        name == "AndroidManifest.xml" -> {
                            data = AxmlPatcher.patch(data, { renameString(it, spec) }, spec.versionCode)
                            manifestPatched = true
                        }
                        name.startsWith("res/") && entry.crc == placeholderCrc && data.contentEquals(placeholderIcon) -> {
                            data = spec.launcherIconPng
                            iconReplaced = true
                        }
                    }
                    put(zos, name, data, stored = entry.method == ZipEntry.STORED)
                }
                put(zos, "assets/site.json", spec.siteJson.toByteArray(Charsets.UTF_8), stored = false)
                spec.siteIconPng?.let { put(zos, "assets/site_icon.png", it, stored = true) }
            }
        }
        check(manifestPatched) { "Template manifest missing" }
        check(iconReplaced) { "Template icon placeholder not found" }
    }

    private fun renameString(s: String, spec: SiteApkSpec): String = when {
        s == TEMPLATE_PACKAGE -> spec.packageName
        s.startsWith("$TEMPLATE_PACKAGE.") -> spec.packageName + s.removePrefix(TEMPLATE_PACKAGE)
        s == TEMPLATE_LABEL -> spec.label
        s == TEMPLATE_VERSION_NAME -> spec.versionName
        else -> s
    }

    private fun isSignatureFile(name: String): Boolean {
        if (!name.startsWith("META-INF/")) return false
        val n = name.uppercase()
        return n == "META-INF/MANIFEST.MF" || n.endsWith(".SF") || n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC")
    }

    private fun put(zos: ZipOutputStream, name: String, data: ByteArray, stored: Boolean) {
        val e = ZipEntry(name)
        if (stored) {
            e.method = ZipEntry.STORED
            e.size = data.size.toLong()
            e.compressedSize = data.size.toLong()
            e.crc = crc(data)
        } else {
            e.method = ZipEntry.DEFLATED
        }
        zos.putNextEntry(e)
        zos.write(data)
        zos.closeEntry()
    }
}

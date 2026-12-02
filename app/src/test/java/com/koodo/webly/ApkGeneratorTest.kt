package com.koodo.webly

import com.android.apksig.ApkVerifier
import com.koodo.webly.apk.ApkGenerator
import com.koodo.webly.apk.SigningKey
import com.koodo.webly.apk.SiteApkSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class ApkGeneratorTest {
    private val template = File(System.getProperty("webly.templateApk")!!)
    private val placeholder = File(System.getProperty("webly.placeholderIcon")!!).readBytes()

    private fun build(key: SigningKey, label: String, version: Int): File {
        val out = File.createTempFile("site", ".apk")
        val icon = File.createTempFile("icon", ".png").apply { writeBytes(placeholder.copyOf().also { it[it.size - 13] = 1 }) }
        ApkGenerator.generate(
            template, placeholder,
            SiteApkSpec(
                packageName = ApkGenerator.packageNameFor("site-123"),
                label = label,
                versionCode = version,
                versionName = "2026.10.13",
                launcherIconPng = icon.readBytes(),
                siteJson = """{"id":"site-123","name":"$label","url":"https://example.com"}""",
                siteIconPng = null,
            ),
            key, out,
        )
        return out
    }

    @Test fun generatedApkIsSignedAndPatched() {
        val key = SigningKey.generate()
        val apk = build(key, "My Mail يوتيوب", 1234)
        val result = ApkVerifier.Builder(apk).build().verify()
        assertTrue("Signature invalid: ${result.errors}", result.isVerified)
        assertTrue(result.isVerifiedUsingV2Scheme)
        assertEquals(key.certificate, result.signerCertificates.single())
        ZipFile(apk).use { z ->
            assertTrue(z.getEntry("assets/site.json") != null)
            val manifest = String(z.getInputStream(z.getEntry("AndroidManifest.xml")).readBytes(), Charsets.UTF_16LE) +
                String(z.getInputStream(z.getEntry("AndroidManifest.xml")).readBytes(), Charsets.UTF_8)
            assertTrue(manifest.contains(ApkGenerator.packageNameFor("site-123")))
            assertTrue(!manifest.contains(ApkGenerator.TEMPLATE_PACKAGE))
        }
        println("GENERATED_APK=" + apk.absolutePath)
    }

    @Test fun signingKeyRoundTrips() {
        val f = File.createTempFile("keys", ".p12").apply { delete() }
        val a = SigningKey.loadOrCreate(f)
        val b = SigningKey.loadOrCreate(f)
        assertEquals(a.certificate, b.certificate)
    }

    @Test fun packageNamesAreStableAndValid() {
        val p = ApkGenerator.packageNameFor("abc")
        assertEquals(p, ApkGenerator.packageNameFor("abc"))
        assertTrue(p.matches(Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+")))
    }
}

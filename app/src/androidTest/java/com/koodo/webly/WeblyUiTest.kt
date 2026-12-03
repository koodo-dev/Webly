package com.koodo.webly

import android.content.Intent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.koodo.webly.TestUtils.context
import com.koodo.webly.TestUtils.instrumentation
import com.koodo.webly.apk.SigningKey
import com.koodo.webly.apk.SiteAppBuilder
import com.koodo.webly.data.ActivityLog
import com.koodo.webly.data.AppSettings
import com.koodo.webly.data.AppTheme
import com.koodo.webly.data.Backup
import com.koodo.webly.data.LogEvent
import com.koodo.webly.data.Site
import com.koodo.webly.data.SiteRepository
import com.koodo.webly.lock.LockManager
import com.koodo.webly.ui.MainActivity
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.io.ByteArrayOutputStream
import java.io.File

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class WeblyUiTest {

    @get:Rule val compose = createEmptyComposeRule()

    private val repo get() = SiteRepository.get(context)
    private val device get() = UiDevice.getInstance(instrumentation)
    private fun str(id: Int, vararg args: Any) = context.getString(id, *args)

    @Before fun setUp() {
        TestUtils.dismissSystemDialogs()
        repo.clearAll()
        AppSettings.get(context).reset()
        ActivityLog.get(context).clear()
        LockManager(context, "manager").clearPin()
    }

    @After fun tearDown() {
        LockManager(context, "manager").clearPin()
    }

    private fun launchManager(): ActivityScenario<MainActivity> =
        ActivityScenario.launch(Intent(context, MainActivity::class.java).setAction(MainActivity.ACTION_MANAGE))

    private fun waitForText(text: String, timeout: Long = 10_000) =
        compose.waitUntilAtLeastOneExists(hasText(text), timeout)

    private fun openEditorOfFirstSite() {
        compose.onAllNodesWithTag("site_card")[0].performClick()
        compose.waitUntilAtLeastOneExists(hasTestTag("field_name"))
    }

    @Test fun t1_addSite_isManagedOnly_tapOpensEditor() {
        launchManager().use {
            waitForText(str(R.string.empty_title))
            TestUtils.screenshot("00_empty_dashboard")
            compose.onNodeWithTag("add_site").performClick()
            compose.waitUntilAtLeastOneExists(hasTestTag("field_url"))
            TestUtils.screenshot("02_site_editor")
            compose.onNodeWithTag("field_name").performTextInput("Example")
            compose.onNodeWithTag("field_url").performTextInput("example.com")
            compose.onNodeWithTag("field_category").performTextInput("Work")
            compose.onNodeWithText(str(R.string.icon_gallery)).assertExists()
            compose.onNodeWithText(str(R.string.icon_fetch)).assertExists()
            compose.onNodeWithText(str(R.string.icon_letter)).assertExists()
            compose.onNodeWithTag("save_site").performClick()

            waitForText(str(R.string.status_not_built))
            val saved = repo.sites.value.single()
            assertEquals("Example", saved.name)
            assertEquals("https://example.com", saved.url)
            assertEquals("Work", saved.category)
            assertTrue(saved.createdAt > 0)
            TestUtils.screenshot("01_sites_manager")

            // Management only: tapping a site opens its settings, never the website.
            openEditorOfFirstSite()
            compose.onNodeWithTag("switch_site_lock").performScrollTo()
            TestUtils.screenshot("03_editor_security")
            assertTrue(TestUtils.resumedActivity<MainActivity>() != null)
            assertEquals(0, repo.get(saved.id)!!.openCount)
        }
    }

    @Test fun t2_editName_persists() {
        val site = Site(id = repo.newId(), name = "Before", url = "https://example.com")
        repo.upsert(site)
        launchManager().use { scenario ->
            waitForText("Before")
            openEditorOfFirstSite()
            compose.onNodeWithTag("field_name").performTextClearance()
            compose.onNodeWithTag("field_name").performTextInput("After")
            compose.onNodeWithTag("save_site").performClick()
            waitForText("After")

            assertEquals("After", repo.get(site.id)!!.name)
            val onDisk = Site.listFromJson(JSONObject(File(context.filesDir, "sites.json").readText()))
            assertEquals("After", onDisk.single().name)
            scenario.recreate()
            waitForText("After")
        }
    }

    @Test fun t3_search_filter_and_stats() {
        repo.upsert(Site(id = repo.newId(), name = "Gmail", url = "https://mail.google.com", category = "Work", createdAt = 1))
        repo.upsert(Site(id = repo.newId(), name = "YouTube", url = "https://m.youtube.com", category = "Media", iconColor = 0xFFE53935.toInt(), createdAt = 2))
        repo.upsert(Site(id = repo.newId(), name = "Docs", url = "https://docs.google.com", category = "Work", iconColor = 0xFF2E7D32.toInt(), createdAt = 3))
        launchManager().use {
            waitForText("YouTube")
            compose.onNode(hasTestTag("stat_sites") and hasAnyDescendant(hasText("3"))).assertExists()
            TestUtils.screenshot("04_dashboard")

            // Category chip
            compose.onAllNodesWithText("Media")[0].performClick() // the filter chip (the card shows it too)
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("site_card").fetchSemanticsNodes().size == 1 }
            compose.onNodeWithText(str(R.string.all_categories)).performClick()
            waitForText("Gmail")

            // Search
            compose.onNodeWithTag("search_field").performTextInput("mail")
            compose.waitUntil(5_000) { compose.onAllNodesWithTag("site_card").fetchSemanticsNodes().size == 1 }
            TestUtils.screenshot("05_search")
        }
    }

    /** Presses keys on the on-screen PIN pad (the LockView inside the activity). */
    private fun typePin(scenario: ActivityScenario<MainActivity>, keys: String, ok: Boolean) {
        for (k in keys) {
            scenario.onActivity { a -> a.findViewById<android.view.View>(R.id.lock_view).findViewWithTag<android.view.View>("key_$k").performClick() }
            instrumentation.waitForIdleSync()
        }
        if (ok) scenario.onActivity { a -> a.findViewById<android.view.View>(R.id.lock_view).findViewWithTag<android.view.View>("key_ok").performClick() }
        instrumentation.waitForIdleSync()
    }

    /** Polls [condition] from the test thread (it may use scenario.onActivity). */
    private fun waitFor(message: String, timeoutMs: Long = 10_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return
            Thread.sleep(250)
        }
        TestUtils.screenshot("debug_" + message.replace(' ', '_'))
        throw AssertionError(message)
    }

    private fun lockShown(scenario: ActivityScenario<MainActivity>): Boolean {
        var shown = false
        scenario.onActivity { a -> shown = a.findViewById<android.view.View>(R.id.lock_view)?.isShown == true }
        return shown
    }

    @Test fun t4_appLock_setPin_thenUnlock() {
        repo.upsert(Site(id = repo.newId(), name = "Secret site", url = "https://example.com"))
        launchManager().use { scenario ->
            waitForText("Secret site")
            compose.onNodeWithTag("open_settings").performClick()
            compose.waitUntilAtLeastOneExists(hasTestTag("switch_app_lock"))
            TestUtils.screenshot("05b_settings")
            compose.onNodeWithTag("switch_app_lock").performScrollTo().performClick()
            compose.waitUntilAtLeastOneExists(hasTestTag("pin_dialog"), 10_000)
            waitFor("PIN pad not shown") { lockShown(scenario) }
            TestUtils.screenshot("06_set_pin")
            typePin(scenario, "2580", ok = true)
            typePin(scenario, "2580", ok = true)
            assertTrue("PIN was not saved", LockManager(context, "manager").hasPin)
        }
        // Next launch is locked until the right PIN is typed.
        LockManager(context, "manager").lockNow()
        launchManager().use { scenario ->
            waitFor("Lock screen not shown") { lockShown(scenario) }
            TestUtils.screenshot("07_lock_screen")
            typePin(scenario, "1111", ok = false) // wrong (auto-checked at the PIN's length)
            assertTrue("Wrong PIN accepted", lockShown(scenario))
            typePin(scenario, "2580", ok = false) // right: unlocks at once
            waitForText("Secret site")
        }
    }

    @Test fun t5_arabic_isRightToLeft() {
        repo.upsert(Site(id = repo.newId(), name = "يوتيوب", url = "https://youtube.com", iconColor = 0xFFE53935.toInt(), category = "ترفيه"))
        repo.upsert(Site(id = repo.newId(), name = "Example", url = "https://example.com", category = "عمل"))
        TestUtils.shell("cmd locale set-app-locales ${context.packageName} --user 0 --locales ar")
        AppSettings.get(context).setTheme(AppTheme.DARK)
        Thread.sleep(2000)
        try {
            launchManager().use { scenario ->
                try {
                    compose.waitUntilAtLeastOneExists(hasTestTag("sites_list"), 20_000)
                    var label = ""
                    var rtl = false
                    scenario.onActivity { a ->
                        label = a.getString(R.string.add_site)
                        rtl = a.resources.configuration.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL
                        val bars = WindowCompat.getInsetsController(a.window, a.window.decorView)
                        assertFalse("Dark status bar icons on the dark theme", bars.isAppearanceLightStatusBars)
                        assertFalse("Dark navigation bar icons on the dark theme", bars.isAppearanceLightNavigationBars)
                    }
                    assertEquals("إضافة موقع", label)
                    assertTrue("Layout is not right-to-left", rtl)
                } catch (e: Throwable) {
                    TestUtils.screenshot("08_debug_arabic_failure")
                    compose.onRoot(useUnmergedTree = true).printToLog("WEBLY_TREE")
                    throw e
                }
                TestUtils.screenshot("08_sites_manager_arabic")
                openEditorOfFirstSite()
                TestUtils.screenshot("09_site_editor_arabic")
                var letterOption = ""
                scenario.onActivity { letterOption = it.getString(R.string.icon_letter) }
                compose.onNodeWithText(letterOption).performScrollTo()
                TestUtils.screenshot("15_icon_options_arabic")
            }
        } finally {
            AppSettings.get(context).setTheme(AppTheme.SYSTEM)
            TestUtils.shell("cmd locale set-app-locales ${context.packageName} --user 0 --locales en")
        }
    }

    @Test fun t6_generateStandaloneApk_installsRunsAndUpdates() {
        val site = Site(id = repo.newId(), name = "Example App", url = "https://example.com", iconColor = 0xFF2E7D32.toInt(), category = "Test")
        repo.upsert(site)
        val pkg = SiteAppBuilder.packageName(site)
        try {
            launchManager().use {
                waitForText("Example App")
                openEditorOfFirstSite()
                compose.waitUntilAtLeastOneExists(hasTestTag("build_apk_button"))
                compose.onNodeWithTag("build_apk_button").performScrollTo()
                TestUtils.screenshot("10_editor_create_apk")
                compose.onNodeWithTag("build_apk_button").performClick()
                compose.waitUntilAtLeastOneExists(hasTestTag("apk_ready"), 120_000)
                TestUtils.screenshot("11_apk_ready")
            }
            assertTrue("Build not recorded", repo.get(site.id)!!.isBuilt)

            val apk = File(context.cacheDir, "apks").listFiles { f -> f.name.endsWith(".apk") }!!.maxBy { it.lastModified() }
            val res = TestUtils.pmInstall(apk)
            assertTrue("Install failed: $res", res.contains("Success"))
            val pm = context.packageManager
            assertEquals("Example App", pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString())

            // Runs on its own (own package and process) and shows the site.
            val launch = TestUtils.shell("am start -W -n $pkg/com.koodo.webly.browser.BrowserActivity")
            assertTrue("Generated app failed to start: $launch", launch.contains("Status: ok"))
            assertTrue("Generated app process did not start", TestUtils.shell("pidof $pkg").isNotBlank())
            TestUtils.screenshot("12_generated_app_running")
            TestUtils.shell("am force-stop $pkg")

            // Dashboard now shows it as installed; a settings change marks it "Update available".
            launchManager().use {
                waitForText(str(R.string.status_installed), 15_000)
                TestUtils.screenshot("13_dashboard_installed")
                repo.update(site.id) { it.copy(name = "Example App 2") }
                waitForText(str(R.string.status_update), 15_000)
            }

            // Rebuild → installs as an update (same signature) with the new name.
            val apk2 = SiteAppBuilder.build(context, repo.get(site.id)!!)
            val res2 = TestUtils.pmInstall(apk2)
            assertTrue("Update failed: $res2", res2.contains("Success"))
            assertEquals("Example App 2", pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString())
            assertFalse(repo.get(site.id)!!.needsRebuild)
        } finally {
            TestUtils.shell("pm uninstall $pkg")
        }
    }

    @Test fun t7_backupRestoresGeneratedAppSigningIdentity() {
        val site = Site(id = repo.newId(), name = "Example App", url = "https://example.com")
        repo.upsert(site)
        val directory = File(context.cacheDir, "backup-test").apply { mkdirs() }
        val original = File(directory, "original.zip")
        val restored = File(directory, "restored.zip")
        val entry = SiteAppBuilder.KEY_FILE
        try {
            val certificate = SigningKey.loadOrCreate(original).certificate.encoded
            val backup = ByteArrayOutputStream()
            Backup.export(repo, backup, mapOf(entry to original))
            repo.clearAll()
            assertEquals(1, Backup.import(repo, backup.toByteArray().inputStream(), mapOf(entry to restored)))
            assertEquals(site, repo.get(site.id))
            assertArrayEquals(certificate, SigningKey.loadOrCreate(restored).certificate.encoded)
        } finally {
            directory.deleteRecursively()
        }

        ActivityLog.get(context).add(LogEvent.IMPORTED, site.name)
        launchManager().use {
            waitForText(site.name)
            compose.onNodeWithTag("open_log").performClick()
            waitForText(str(R.string.log_imported, site.name))
            TestUtils.screenshot("14_activity_log")
        }
    }

    @Test fun t8_arabicDescriptionsStayBelowTheirTitlesWithLargeText() {
        val originalFontScale = TestUtils.shell("settings get system font_scale").trim().toFloatOrNull()
        try {
            TestUtils.shell("cmd locale set-app-locales ${context.packageName} --user 0 --locales ar")
            TestUtils.shell("settings put system font_scale 1.3")
            AppSettings.get(context).setTheme(AppTheme.LIGHT)
            launchManager().use { scenario ->
                compose.waitUntilAtLeastOneExists(hasTestTag("add_site"), 20_000)
                scenario.onActivity { activity ->
                    assertEquals("ar", activity.resources.configuration.locales[0].language)
                    assertEquals(1.3f, activity.resources.configuration.fontScale, 0.01f)
                }

                compose.onNodeWithTag("open_settings").performClick()
                compose.waitUntilAtLeastOneExists(hasTestTag("switch_app_lock"))
                assertDescriptionGap(scenario, R.string.app_icon, R.string.app_icon_desc)
                assertDescriptionGap(scenario, R.string.app_lock, R.string.app_lock_desc)
                assertDescriptionGap(scenario, R.string.export_sites, R.string.export_desc)
                assertDescriptionGap(scenario, R.string.import_sites, R.string.import_desc)
                TestUtils.screenshot("16_arabic_settings_text_spacing")

                compose.onNodeWithTag("nav_sites").performClick()
                compose.onNodeWithTag("add_site").performClick()
                compose.waitUntilAtLeastOneExists(hasTestTag("switch_site_lock"))
                assertDescriptionGap(scenario, R.string.site_lock, R.string.site_lock_desc)
                assertDescriptionGap(scenario, R.string.block_screenshots, R.string.block_screenshots_desc)
                assertDescriptionGap(scenario, R.string.clear_on_exit, R.string.clear_on_exit_desc)
                TestUtils.screenshot("17_arabic_editor_text_spacing")
            }
        } finally {
            if (originalFontScale == null) TestUtils.shell("settings delete system font_scale")
            else TestUtils.shell("settings put system font_scale $originalFontScale")
            AppSettings.get(context).setTheme(AppTheme.SYSTEM)
            TestUtils.shell("cmd locale set-app-locales ${context.packageName} --user 0 --locales en")
        }
    }

    private fun assertDescriptionGap(scenario: ActivityScenario<MainActivity>, titleId: Int, descriptionId: Int) {
        var title = ""
        var description = ""
        scenario.onActivity { activity ->
            title = activity.getString(titleId)
            description = activity.getString(descriptionId)
        }
        val descriptionNode = compose.onNodeWithText(description, useUnmergedTree = true).performScrollTo()
        val titleBounds = compose.onNodeWithText(title, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val descriptionBounds = descriptionNode.getUnclippedBoundsInRoot()
        assertTrue("Missing gap below $title", descriptionBounds.top - titleBounds.bottom >= 5.dp)
    }
}

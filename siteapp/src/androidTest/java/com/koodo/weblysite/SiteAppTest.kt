package com.koodo.weblysite

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.koodo.webly.browser.BrowserActivity
import com.koodo.webly.browser.ShellHost
import com.koodo.webly.data.CacheMode
import com.koodo.webly.data.Site
import com.koodo.webly.data.SiteRepository
import com.koodo.webly.lock.LockManager
import com.webly.core.R
import com.koodo.weblysite.TestUtils.context
import com.koodo.weblysite.TestUtils.instrumentation
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/** The browser as it runs inside a generated site app. */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SiteAppTest {
    private val repo get() = SiteRepository.get(context)
    private val device get() = UiDevice.getInstance(instrumentation)

    @Before fun setUp() {
        TestUtils.dismissSystemDialogs()
        repo.clearAll()
        LockManager(context, "site").clearPin()
    }

    @After fun tearDown() {
        TestUtils.resumedActivity<BrowserActivity>()?.let { a -> instrumentation.runOnMainSync { a.finishAndRemoveTask() } }
        LockManager(context, "site").clearPin()
    }

    private fun start(site: Site): BrowserActivity {
        repo.upsert(site)
        ShellHost.standaloneSiteId = site.id
        context.startActivity(Intent(context, BrowserActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        return TestUtils.waitForActivity()
    }

    @Test fun s1_pageLoads() {
        val browser = start(Site(id = "s1", name = "Example", url = "https://example.com", adBlock = true, textZoom = 115))
        TestUtils.waitUntil(60_000, "example.com did not load") { browser.pageLoadedOk }
        assertFalse(browser.offlineShown)
        var title: String? = null
        instrumentation.runOnMainSync { title = browser.webView.title }
        assertTrue("Unexpected title: $title", title.orEmpty().contains("Example Domain"))
        TestUtils.screenshot("s1_site_app_loaded")
    }

    @Test fun s2_noNetwork_showsOfflinePage() {
        val site = Site(id = "s2", name = "Offline", url = "https://example.org/?webly-offline=${System.currentTimeMillis()}", cacheMode = CacheMode.NO_CACHE)
        TestUtils.setNetwork(false)
        try {
            val browser = start(site)
            TestUtils.waitUntil(60_000, "offline page did not appear") { browser.offlineShown }
            instrumentation.runOnMainSync {
                assertTrue(browser.findViewById<android.view.View>(R.id.offline_view).isShown)
                assertTrue(browser.findViewById<android.view.View>(R.id.offline_retry).isShown)
            }
            TestUtils.screenshot("s2_offline_page")
        } finally {
            TestUtils.setNetwork(true)
        }
    }

    @Test fun s3_appLock_createPin_thenUnlock() {
        val site = Site(id = "s3", name = "Locked site", url = "https://example.com", lockEnabled = true, lockBiometric = false, iconColor = 0xFF5E35B1.toInt())
        var browser = start(site)
        // First launch: create the PIN.
        assertTrue("PIN setup not shown", device.wait(Until.hasObject(By.desc("key_1")), 15_000))
        assertTrue(browser.isLockShown)
        TestUtils.screenshot("s3_create_pin")
        repeat(2) {
            for (d in "4321") device.findObject(By.desc("key_$d")).click()
            device.findObject(By.desc("key_ok")).click()
            Thread.sleep(500)
        }
        TestUtils.waitUntil(5_000, "lock still shown after setting PIN") { !browser.isLockShown }
        assertTrue(LockManager(context, "site").hasPin)

        // Relaunch after locking: PIN required.
        instrumentation.runOnMainSync { browser.finishAndRemoveTask() }
        LockManager(context, "site").lockNow()
        Thread.sleep(1000)
        browser = start(site)
        assertTrue("Unlock screen not shown", device.wait(Until.hasObject(By.desc("key_4")), 15_000))
        TestUtils.screenshot("s4_unlock_site")
        for (d in "4321") device.findObject(By.desc("key_$d")).click()
        TestUtils.waitUntil(5_000, "still locked after the right PIN") { !browser.isLockShown }
    }

    @Test fun s4_googleLinksOfferSignInTab() {
        val browser = start(Site(id = "s4", name = "Sign-in test", url = "about:blank"))
        TestUtils.waitUntil(10_000, "initial page did not load") { browser.webView.url == "about:blank" }
        instrumentation.runOnMainSync {
            browser.webView.loadDataWithBaseURL(
                "https://example.com",
                """
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>Sign-in fixture</title>
                <style>body { margin: 0 } a { display: block; height: 64px; line-height: 64px; text-align: center }</style>
                <a href="https://accounts.google.com/o/oauth2/v2/auth">Sign in here</a>
                <a target="_blank" href="https://accounts.google.com/o/oauth2/v2/auth">Sign in in a new window</a>
                """.trimIndent(),
                "text/html", "UTF-8", null,
            )
        }
        TestUtils.waitUntil(20_000, "sign-in fixture did not load") {
            browser.webView.title == "Sign-in fixture"
        }

        val prompt = By.text(browser.getString(R.string.sign_in_tab_title))
        for ((index, label) in listOf("Sign in here", "Sign in in a new window").withIndex()) {
            val tap = IntArray(2)
            instrumentation.runOnMainSync {
                browser.webView.getLocationOnScreen(tap)
                tap[0] += browser.webView.width / 2
                tap[1] += ((index * 64 + 32) * browser.resources.displayMetrics.density).toInt()
            }
            assertTrue("Could not tap $label", device.click(tap[0], tap[1]))
            if (!device.wait(Until.hasObject(prompt), 15_000)) {
                TestUtils.screenshot("s5_sign_in_tab_missing")
                throw AssertionError("Google sign-in tab was not offered for $label")
            }
            TestUtils.screenshot("s5_sign_in_tab")
            device.pressBack()
            assertTrue(device.wait(Until.gone(prompt), 5_000))
            assertTrue(TestUtils.resumedActivity<BrowserActivity>() == browser)
        }
    }
}

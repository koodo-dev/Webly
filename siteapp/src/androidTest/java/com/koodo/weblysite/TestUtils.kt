package com.koodo.weblysite

import android.app.Activity
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import java.io.File
import java.io.FileOutputStream

object TestUtils {
    val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    val context get() = instrumentation.targetContext

    fun shell(cmd: String): String {
        val pfd = instrumentation.uiAutomation.executeShellCommand(cmd)
        return android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { String(it.readBytes()) }
    }

    /** Installs an APK with the package manager (as adb would); returns pm's output. */
    fun pmInstall(apk: File): String {
        val dir = context.getExternalFilesDir("apks")!!.apply { mkdirs() }
        val copy = File(dir, "install.apk")
        apk.copyTo(copy, overwrite = true)
        // system_server can't map files on shared storage; stage it where adb would.
        shell("cp ${copy.absolutePath} /data/local/tmp/webly-test.apk")
        copy.delete()
        return shell("pm install -r /data/local/tmp/webly-test.apk").also { shell("rm /data/local/tmp/webly-test.apk") }
    }

    fun setNetwork(enabled: Boolean) {
        val s = if (enabled) "enable" else "disable"
        shell("svc wifi $s")
        shell("svc data $s")
        shell("cmd connectivity airplane-mode ${if (enabled) "disable" else "enable"}")
        SystemClock.sleep(3000)
    }

    /** Slow CI emulators sometimes show "System UI isn't responding"; it steals focus, so close it. */
    fun dismissSystemDialogs() {
        val device = androidx.test.uiautomator.UiDevice.getInstance(instrumentation)
        repeat(3) {
            val wait = device.findObject(androidx.test.uiautomator.By.text(java.util.regex.Pattern.compile("Wait|انتظار")))
                ?: return
            wait.click()
            SystemClock.sleep(500)
        }
    }

    /** Full-screen screenshot saved where CI pulls it from. */
    fun screenshot(name: String) {
        dismissSystemDialogs()
        instrumentation.waitForIdleSync()
        SystemClock.sleep(800)
        val bmp: Bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        val dirs = listOfNotNull(context.getExternalFilesDir("screenshots"), File(context.filesDir, "screenshots"))
        for (dir in dirs) {
            dir.mkdirs()
            FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    inline fun <reified A : Activity> resumedActivity(): A? {
        var found: A? = null
        instrumentation.runOnMainSync {
            found = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<A>().firstOrNull()
        }
        return found
    }

    inline fun <reified A : Activity> waitForActivity(timeoutMs: Long = 20_000): A {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            resumedActivity<A>()?.let { return it }
            SystemClock.sleep(200)
        }
        throw AssertionError("${A::class.java.simpleName} was not resumed within $timeoutMs ms")
    }

    fun waitUntil(timeoutMs: Long, message: String, condition: () -> Boolean) {
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            var ok = false
            instrumentation.runOnMainSync { ok = condition() }
            if (ok) return
            SystemClock.sleep(250)
        }
        throw AssertionError(message)
    }
}

package com.koodo.webly.lock

import android.content.Context
import android.os.SystemClock
import androidx.core.content.edit
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * PIN lock for one app (the manager, or a generated site app). The PIN is stored only as a
 * salted PBKDF2 hash in this app's private storage. Unlock state lives in memory, so a killed
 * process always starts locked.
 */
class LockManager(context: Context, private val name: String = "app") {
    private val prefs = context.applicationContext.getSharedPreferences("lock_$name", Context.MODE_PRIVATE)

    val hasPin: Boolean get() = prefs.contains("hash")

    var biometricEnabled: Boolean
        get() = prefs.getBoolean("biometric", true)
        set(v) = prefs.edit { putBoolean("biometric", v) }

    /** Seconds in the background before locking again (0 = immediately). */
    var timeoutSec: Int
        get() = prefs.getInt("timeout", 60)
        set(v) = prefs.edit { putInt("timeout", v) }

    fun setPin(pin: String) {
        require(pin.length in MIN_PIN..MAX_PIN && pin.all { it.isDigit() })
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit {
            putInt("length", pin.length)
            putString("salt", salt.toHex())
            putString("hash", hash(pin, salt).toHex())
            putInt("failures", 0)
        }
        markUnlocked()
    }

    fun storedLength(): Int = prefs.getInt("length", -1)

    fun clearPin() {
        prefs.edit { remove("hash"); remove("salt"); remove("failures"); remove("lockout_until_wall") }
        markUnlocked()
    }

    /** Milliseconds until another attempt is allowed after too many wrong PINs. */
    fun lockoutRemainingMs(): Long =
        (prefs.getLong("lockout_until_wall", 0) - System.currentTimeMillis()).coerceAtLeast(0)

    fun verify(pin: String): Boolean {
        if (lockoutRemainingMs() > 0) return false
        val salt = prefs.getString("salt", null)?.fromHex() ?: return false
        val ok = hash(pin, salt).toHex() == prefs.getString("hash", null)
        if (ok) {
            prefs.edit { putInt("failures", 0) }
            markUnlocked()
        } else {
            val failures = prefs.getInt("failures", 0) + 1
            prefs.edit {
                putInt("failures", failures)
                if (failures % MAX_ATTEMPTS == 0) {
                    // 30 s, 60 s, 120 s … after every 5 wrong PINs.
                    val wait = 30_000L shl ((failures / MAX_ATTEMPTS - 1).coerceAtMost(5))
                    putLong("lockout_until_wall", System.currentTimeMillis() + wait)
                }
            }
        }
        return ok
    }

    fun markUnlocked() {
        state(name).unlocked = true
        state(name).backgroundAt = 0
    }

    fun lockNow() {
        state(name).unlocked = false
    }

    /** Call when the app leaves the screen. */
    fun onBackground() {
        if (state(name).unlocked) state(name).backgroundAt = SystemClock.elapsedRealtime()
    }

    /** Should the lock screen be shown now? */
    fun shouldLock(): Boolean {
        if (!hasPin) return false
        val s = state(name)
        if (!s.unlocked) return true
        if (s.backgroundAt > 0 && SystemClock.elapsedRealtime() - s.backgroundAt >= timeoutSec * 1000L) {
            s.unlocked = false
            return true
        }
        s.backgroundAt = 0
        return false
    }

    private class State { var unlocked = false; var backgroundAt = 0L }

    companion object {
        const val MIN_PIN = 4
        const val MAX_PIN = 8
        private const val MAX_ATTEMPTS = 5
        private val states = mutableMapOf<String, State>()
        private fun state(name: String) = synchronized(states) { states.getOrPut(name) { State() } }

        fun hash(pin: String, salt: ByteArray): ByteArray =
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 20_000, 256)).encoded

        private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
        private fun String.fromHex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}

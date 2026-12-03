package com.koodo.webly.lock

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.fragment.app.FragmentActivity
import com.webly.core.R

/**
 * Full-screen PIN pad (plain Views, so both the Compose manager and the WebView site apps use
 * it). [Mode.SET] asks for a new PIN twice; [Mode.UNLOCK] checks it, with optional biometrics.
 */
@SuppressLint("ViewConstructor")
class LockView(
    private val activity: FragmentActivity,
    private val lock: LockManager,
    private val mode: Mode,
    private val title: String,
    private val accent: Int,
    private val icon: Bitmap? = null,
    private val onDone: (Boolean) -> Unit,
) : FrameLayout(activity) {

    enum class Mode { SET, UNLOCK }

    private val font: Typeface? = runCatching { ResourcesCompat.getFont(activity, R.font.webly_body_font) }.getOrNull()
    private val fontBold: Typeface? = runCatching { ResourcesCompat.getFont(activity, R.font.webly_title_font) }.getOrNull()
    private val entered = StringBuilder()
    private var firstEntry: String? = null
    private var finishing = false
    private val dots = LinearLayout(activity).apply { gravity = Gravity.CENTER }
    private val message = TextView(activity)
    private val handler = Handler(Looper.getMainLooper())
    private val dark = context.getColor(R.color.lock_background)

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    init {
        id = R.id.lock_view
        isClickable = true
        isFocusable = true
        setBackgroundColor(dark)

        val column = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(56), dp(24), dp(24))
        }

        // App icon with a soft glow ring.
        val ring = FrameLayout(activity).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(ColorUtils.setAlphaComponent(accent, 100))
                setStroke(dp(1), ColorUtils.setAlphaComponent(Color.WHITE, 60))
            }
        }
        val iconView = ImageView(activity).apply {
            if (icon != null) setImageBitmap(icon) else {
                setImageResource(R.drawable.ic_lock)
                imageTintList = ColorStateList.valueOf(Color.WHITE)
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, view.width * 0.3f)
            }
        }
        ring.addView(iconView, LayoutParams(dp(64), dp(64), Gravity.CENTER))
        column.addView(ring, LinearLayout.LayoutParams(dp(96), dp(96)))

        column.addView(TextView(activity).apply {
            text = title
            textSize = 24f
            typeface = fontBold
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(0, dp(18), 0, 0)
        }, LinearLayout.LayoutParams(-1, -2))
        message.apply {
            textSize = 15f
            typeface = font
            gravity = Gravity.CENTER
            setTextColor(ColorUtils.setAlphaComponent(Color.WHITE, 200))
        }
        column.addView(message, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        column.addView(dots, LinearLayout.LayoutParams(-1, dp(28)).apply { topMargin = dp(28); bottomMargin = dp(8) })

        // Keypad fills the remaining space, centred.
        column.addView(View(activity), LinearLayout.LayoutParams(1, 0, 1f))
        column.addView(buildKeypad(), LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        column.addView(View(activity), LinearLayout.LayoutParams(1, 0, 0.6f))

        if (mode == Mode.UNLOCK) {
            column.addView(TextView(activity).apply {
                text = context.getString(R.string.lock_forgot)
                textSize = 14f
                typeface = font
                gravity = Gravity.CENTER
                setTextColor(ColorUtils.setAlphaComponent(Color.WHITE, 170))
                setPadding(dp(16), dp(10), dp(16), dp(10))
                setOnClickListener {
                    AlertDialog.Builder(activity)
                        .setTitle(R.string.lock_forgot)
                        .setMessage(R.string.lock_forgot_help)
                        .setPositiveButton(android.R.string.ok, null)
                        .show()
                }
            }, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
        }
        addView(column, LayoutParams(-1, -1))
        showPrompt()
        refreshDots()
    }

    private fun showPrompt() {
        val lockedOut = lock.lockoutRemainingMs()
        message.setTextColor(ColorUtils.setAlphaComponent(Color.WHITE, 200))
        message.text = when {
            lockedOut > 0 -> context.getString(R.string.lock_too_many, (lockedOut / 1000 + 1).toInt())
            mode == Mode.SET && firstEntry == null -> context.getString(R.string.lock_create_pin, LockManager.MIN_PIN)
            mode == Mode.SET -> context.getString(R.string.lock_confirm_pin)
            else -> context.getString(R.string.lock_enter_pin)
        }
        if (lockedOut > 0) handler.postDelayed({ showPrompt() }, 1000)
    }

    private fun error(text: String) {
        message.setTextColor(context.getColor(R.color.lock_error))
        message.text = text
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        refreshDots(error = true)
        dots.animate().translationX(dp(14).toFloat()).setDuration(45).withEndAction {
            dots.animate().translationX(-dp(14).toFloat()).setDuration(70).withEndAction {
                dots.animate().translationX(dp(7).toFloat()).setDuration(55).withEndAction {
                    dots.animate().translationX(0f).setDuration(45).withEndAction { refreshDots() }.start()
                }.start()
            }.start()
        }.start()
    }

    private fun refreshDots(error: Boolean = false) {
        dots.removeAllViews()
        val count = maxOf(LockManager.MIN_PIN, entered.length, if (mode == Mode.UNLOCK) lock.storedLength() else 0)
        repeat(count) { i ->
            val filled = i < entered.length
            dots.addView(View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    when {
                        error -> setColor(context.getColor(R.color.lock_error))
                        filled -> setColor(Color.WHITE)
                        else -> { setColor(ColorUtils.setAlphaComponent(Color.WHITE, 30)); setStroke(dp(2), ColorUtils.setAlphaComponent(Color.WHITE, 140)) }
                    }
                }
                if (filled && i == entered.length - 1 && !error) {
                    scaleX = 0.4f; scaleY = 0.4f
                    animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                }
            }, LinearLayout.LayoutParams(dp(16), dp(16)).apply { marginStart = dp(9); marginEnd = dp(9); gravity = Gravity.CENTER_VERTICAL })
        }
    }

    private fun glass(): RippleDrawable {
        val shape = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(Color.WHITE, 30))
            setStroke(dp(1), ColorUtils.setAlphaComponent(Color.WHITE, 46))
        }
        return RippleDrawable(ColorStateList.valueOf(ColorUtils.setAlphaComponent(Color.WHITE, 90)), shape, null)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun pressEffect(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.9f).scaleY(0.9f).setDuration(70).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
            }
            false
        }
    }

    private fun digitKey(d: String): View = TextView(context).apply {
        text = d
        tag = "key_$d"
        contentDescription = "key_$d"
        textSize = 30f
        typeface = font
        gravity = Gravity.CENTER
        includeFontPadding = false
        setTextColor(Color.WHITE)
        background = glass()
        pressEffect(this)
        setOnClickListener { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); digit(d) }
    }

    private fun iconKey(res: Int, tag: String, desc: String, filled: Boolean = false, onClick: () -> Unit): View = ImageView(context).apply {
        setImageResource(res)
        this.tag = tag
        contentDescription = tag
        imageTintList = ColorStateList.valueOf(if (filled) dark else Color.WHITE)
        scaleType = ImageView.ScaleType.CENTER
        background = if (filled) GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) } else null
        tooltipText = desc
        pressEffect(this)
        setOnClickListener { performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); onClick() }
    }

    private fun buildKeypad(): View {
        val size = dp(74)
        val gap = dp(14)
        val grid = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        fun row(vararg keys: View) = LinearLayout(context).apply {
            gravity = Gravity.CENTER
            keys.forEachIndexed { i, k ->
                addView(k, LinearLayout.LayoutParams(size, size).apply { if (i > 0) marginStart = gap * 2 })
            }
        }
        fun addRow(r: View, first: Boolean = false) = grid.addView(r, LinearLayout.LayoutParams(-2, -2).apply { if (!first) topMargin = gap })
        addRow(row(digitKey("1"), digitKey("2"), digitKey("3")), first = true)
        addRow(row(digitKey("4"), digitKey("5"), digitKey("6")))
        addRow(row(digitKey("7"), digitKey("8"), digitKey("9")))
        val leading = if (mode == Mode.UNLOCK && biometricAvailable()) {
            iconKey(R.drawable.ic_fingerprint, "key_bio", context.getString(R.string.lock_use_biometric)) { showBiometric() }
        } else {
            iconKey(R.drawable.ic_check, "key_ok", context.getString(android.R.string.ok), filled = true) { submit() }
        }
        val back = iconKey(R.drawable.ic_backspace, "key_back", context.getString(R.string.lock_delete)) {
            if (entered.isNotEmpty()) entered.deleteCharAt(entered.length - 1)
            refreshDots()
        }.apply { setOnLongClickListener { entered.clear(); refreshDots(); true } }
        addRow(row(leading, digitKey("0"), back))
        return grid
    }

    private fun digit(d: String) {
        if (finishing || lock.lockoutRemainingMs() > 0) return
        if (entered.length < LockManager.MAX_PIN) entered.append(d)
        refreshDots()
        // Unlock as soon as the PIN reaches its stored length (no OK needed).
        if (mode == Mode.UNLOCK && entered.length == lock.storedLength()) submit()
    }

    private fun submit() {
        if (finishing) return
        val pin = entered.toString()
        when (mode) {
            Mode.UNLOCK -> {
                if (lock.lockoutRemainingMs() > 0) { showPrompt(); return }
                if (lock.verify(pin)) finish(true)
                else {
                    entered.clear()
                    if (lock.lockoutRemainingMs() > 0) { refreshDots(); showPrompt() } else error(context.getString(R.string.lock_wrong_pin))
                }
            }
            Mode.SET -> {
                if (pin.length < LockManager.MIN_PIN) { error(context.getString(R.string.lock_create_pin, LockManager.MIN_PIN)); return }
                val first = firstEntry
                if (first == null) {
                    firstEntry = pin; entered.clear(); refreshDots(); showPrompt()
                } else if (first == pin) {
                    lock.setPin(pin)
                    finish(true)
                } else {
                    firstEntry = null; entered.clear()
                    error(context.getString(R.string.lock_pins_differ))
                }
            }
        }
    }

    private fun finish(ok: Boolean) {
        if (finishing) return
        finishing = true
        handler.removeCallbacksAndMessages(null)
        animate().alpha(0f).setDuration(160).withEndAction { onDone(ok) }.start()
    }

    private fun biometricAvailable() = lock.biometricEnabled &&
        BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    fun showBiometric() {
        if (finishing || mode != Mode.UNLOCK || !biometricAvailable() || lock.lockoutRemainingMs() > 0) return
        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(context), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                lock.markUnlocked()
                finish(true)
            }
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setNegativeButtonText(context.getString(R.string.lock_use_pin))
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build(),
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        alpha = 0f
        animate().alpha(1f).setDuration(180).start()
        if (mode == Mode.UNLOCK) post { showBiometric() }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}

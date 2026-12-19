package com.example.homevault.security

import android.content.Context
import android.os.SystemClock
import com.example.homevault.util.AppConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * App lock that relies on the phone's own screen lock (PIN, pattern, password, fingerprint or face).
 * HomeVault stores no secret of its own: it only remembers whether the lock is on.
 * Auto-lock timing uses elapsed realtime so changing the phone's clock can't skip it.
 */
class AppLock(context: Context) {
    private val sp = context.getSharedPreferences("applock", Context.MODE_PRIVATE)

    init {
        // Earlier builds kept their own PIN; carry "on" over and drop the old secret.
        if (sp.contains("pin_hash")) {
            sp.edit().clear().putBoolean(KEY_ON, true).apply()
        }
    }

    private val _enabled = MutableStateFlow(sp.getBoolean(KEY_ON, false))
    val enabled: StateFlow<Boolean> = _enabled

    private val _autoLockMs = MutableStateFlow(sp.getLong(KEY_AUTO, 0L))
    /** How long the app may sit in the background before it locks again. */
    val autoLockMs: StateFlow<Long> = _autoLockMs

    private val _locked = MutableStateFlow(_enabled.value)
    val locked: StateFlow<Boolean> = _locked

    private var backgroundedAt: Long? = null
    /** When [expectReturn] was last called (elapsed realtime); null if it wasn't, or has been used up. */
    private var expectedAt: Long? = null
    /** The app was left for the camera, a picker… that [expectReturn] announced. */
    private var leftForExpected = false

    /** True while the system unlock prompt is up; the PIN/pattern screen is a separate activity. */
    var promptShowing = false

    /** Whether the lock screen has already raised the prompt by itself for this lock. */
    var autoPrompted = false

    fun setEnabled(on: Boolean) {
        sp.edit().putBoolean(KEY_ON, on).apply()
        _enabled.value = on
        if (!on) _locked.value = false
    }

    fun setAutoLock(ms: Long) {
        sp.edit().putLong(KEY_AUTO, ms).apply()
        _autoLockMs.value = ms
    }

    fun unlock() {
        _locked.value = false
    }

    /** Call before opening the camera, a file picker, a viewer… so coming back doesn't lock. */
    fun expectReturn() {
        expectedAt = SystemClock.elapsedRealtime()
    }

    /** The screen announced by [expectReturn] didn't open after all (e.g. no camera app). */
    fun cancelExpectReturn() {
        expectedAt = null
    }

    fun onAppBackgrounded() {
        // Leaving for the system's own PIN/pattern screen isn't leaving the app.
        if (promptShowing) return
        val now = SystemClock.elapsedRealtime()
        backgroundedAt = now
        // Only a hand-off made just now counts: a stale one must not excuse a later, ordinary exit.
        leftForExpected = expectedAt?.let { now - it <= AppConfig.EXPECT_RETURN_WINDOW_MS } == true
        expectedAt = null
    }

    fun onAppForegrounded() {
        val since = backgroundedAt ?: return
        backgroundedAt = null
        val away = SystemClock.elapsedRealtime() - since
        val forExpected = leftForExpected
        leftForExpected = false
        if (shouldLockOnReturn(_enabled.value, away, _autoLockMs.value, forExpected)) {
            autoPrompted = false
            _locked.value = true
        }
    }

    private companion object {
        const val KEY_ON = "enabled"
        const val KEY_AUTO = "auto_lock_ms"
    }
}

/**
 * Whether coming back after [awayMs] locks the app. A trip to the camera, a picker or a viewer that the
 * app started itself doesn't lock, but only for up to [AppConfig.EXPECTED_AWAY_MAX_MS]: past that the
 * user may have left the phone from inside the other app, so the usual rule applies.
 */
fun shouldLockOnReturn(enabled: Boolean, awayMs: Long, autoLockMs: Long, leftForExpected: Boolean): Boolean {
    if (!enabled) return false
    if (leftForExpected && awayMs < AppConfig.EXPECTED_AWAY_MAX_MS) return false
    return awayMs >= autoLockMs
}

package com.example.homevault.security

import android.content.Context
import android.os.SystemClock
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
    private var expectingReturn = false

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
        expectingReturn = true
    }

    fun onAppBackgrounded() {
        // Leaving for the system's own PIN/pattern screen isn't leaving the app.
        if (promptShowing) return
        backgroundedAt = SystemClock.elapsedRealtime()
    }

    fun onAppForegrounded() {
        val since = backgroundedAt ?: return
        backgroundedAt = null
        if (expectingReturn) {
            expectingReturn = false
            return
        }
        if (_enabled.value && SystemClock.elapsedRealtime() - since >= _autoLockMs.value) {
            autoPrompted = false
            _locked.value = true
        }
    }

    private companion object {
        const val KEY_ON = "enabled"
        const val KEY_AUTO = "auto_lock_ms"
    }
}

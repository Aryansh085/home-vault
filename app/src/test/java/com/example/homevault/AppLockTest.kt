package com.example.homevault

import com.example.homevault.security.shouldLockOnReturn
import com.example.homevault.util.AppConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockTest {
    @Test
    fun ordinaryExitLocksAfterTheAutoLockTime() {
        assertFalse(shouldLockOnReturn(enabled = true, awayMs = 30_000, autoLockMs = 60_000, leftForExpected = false))
        assertTrue(shouldLockOnReturn(enabled = true, awayMs = 60_000, autoLockMs = 60_000, leftForExpected = false))
        assertTrue(shouldLockOnReturn(enabled = true, awayMs = 1, autoLockMs = 0, leftForExpected = false))
    }

    @Test
    fun shortTripToTheCameraDoesNotLock() {
        assertFalse(shouldLockOnReturn(enabled = true, awayMs = 90_000, autoLockMs = 0, leftForExpected = true))
    }

    @Test
    fun longTripThroughTheCameraStillLocks() {
        // Left from inside the camera app and came back much later: the hand-off no longer excuses it.
        assertTrue(shouldLockOnReturn(enabled = true, awayMs = AppConfig.EXPECTED_AWAY_MAX_MS, autoLockMs = 0, leftForExpected = true))
        assertTrue(shouldLockOnReturn(enabled = true, awayMs = 3 * 60 * 60_000L, autoLockMs = 300_000, leftForExpected = true))
    }

    @Test
    fun lockOffNeverLocks() {
        assertFalse(shouldLockOnReturn(enabled = false, awayMs = Long.MAX_VALUE / 2, autoLockMs = 0, leftForExpected = false))
    }
}

package com.example.homevault

import com.example.homevault.data.isUnusedVaultFile
import com.example.homevault.data.relocatedPath
import com.example.homevault.util.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultTidyTest {
    private val here = "/data/user/0/com.example.homevault/files/vault"

    @Test
    fun pathFromAnotherProfileIsRepointedHere() {
        assertEquals("$here/doc_1.jpg", relocatedPath("/data/user/10/com.example.homevault/files/vault/doc_1.jpg", here))
        assertEquals("$here/photo_2.jpg", relocatedPath("/data/data/com.example.homevault/files/vault/photo_2.jpg", "$here/"))
    }

    @Test
    fun pathAlreadyHereOrNotInAVaultIsLeftAlone() {
        assertNull(relocatedPath("$here/doc_1.jpg", here))
        assertNull(relocatedPath("/sdcard/Download/bill.pdf", here))
        assertNull(relocatedPath("/data/user/10/x/files/vault/", here))
    }

    @Test
    fun onlyOldFilesNothingUsesAreDeleted() {
        val now = 100L * 24 * 60 * 60_000
        val old = now - (AppConfig.VAULT_ORPHAN_DAYS + 1) * 24 * 60 * 60_000
        val used = setOf("doc_1.jpg")
        assertTrue(isUnusedVaultFile("photo_9.jpg", old, used, now))
        assertFalse(isUnusedVaultFile("doc_1.jpg", old, used, now)) // still attached
        assertFalse(isUnusedVaultFile("photo_9.jpg", now - 60_000, used, now)) // may belong to an edit in progress
    }
}

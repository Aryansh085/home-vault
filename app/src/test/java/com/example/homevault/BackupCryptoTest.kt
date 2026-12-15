package com.example.homevault

import com.example.homevault.backup.BackupCrypto
import com.example.homevault.backup.BadBackupException
import com.example.homevault.backup.WrongPasswordException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.random.Random

class BackupCryptoTest {
    // Low iteration count keeps the tests fast; the app uses BackupCrypto.DEFAULT_ITERATIONS.
    private fun seal(data: ByteArray, pw: String): ByteArray {
        val bytes = ByteArrayOutputStream()
        BackupCrypto.encrypt(bytes, pw.toCharArray(), iterations = 10_000).use { it.write(data) }
        return bytes.toByteArray()
    }

    private fun unseal(file: ByteArray, pw: String): ByteArray {
        val input = ByteArrayInputStream(file)
        val header = BackupCrypto.readHeader(input)
        return BackupCrypto.decrypt(input, header, pw.toCharArray()).readBytes()
    }

    // Spans several 64 KB chunks, plus a partial one.
    private val data = Random(42).nextBytes(200_000)

    @Test
    fun roundTrip() {
        assertArrayEquals(data, unseal(seal(data, "correct horse"), "correct horse"))
        assertArrayEquals(ByteArray(0), unseal(seal(ByteArray(0), "pw123456"), "pw123456"))
    }

    @Test
    fun wrongPassword() {
        val file = seal(data, "correct horse")
        assertThrows(WrongPasswordException::class.java) { unseal(file, "wrong horse") }
    }

    @Test
    fun tamperingIsDetected() {
        val file = seal(data, "correct horse")
        // Flip one byte deep inside the second chunk.
        val bad = file.copyOf().also { it[70_000] = (it[70_000].toInt() xor 1).toByte() }
        assertThrows(BadBackupException::class.java) { unseal(bad, "correct horse") }
    }

    @Test
    fun truncationIsDetected() {
        val file = seal(data, "correct horse")
        // Cut exactly at a chunk boundary: the final chunk is missing.
        val firstChunkEnd = 33 + 1 + 4 + (64 * 1024 + 16)
        assertThrows(BadBackupException::class.java) { unseal(file.copyOf(firstChunkEnd), "correct horse") }
        assertThrows(BadBackupException::class.java) { unseal(file.copyOf(file.size - 10), "correct horse") }
    }

    @Test
    fun notABackup() {
        assertThrows(BadBackupException::class.java) { unseal("hello, this is a photo".toByteArray(), "x") }
        assertThrows(BadBackupException::class.java) { unseal(ByteArray(3), "x") }
    }

    @Test
    fun plaintextAndPasswordNotInFile() {
        val secret = "Plumber Raju 98xxxxxx10".toByteArray()
        val file = seal(secret, "correct horse")
        val text = String(file, Charsets.ISO_8859_1)
        assertFalse(text.contains("Plumber"))
        assertFalse(text.contains("correct horse"))
    }
}

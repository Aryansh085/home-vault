package com.example.homevault.backup

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class WrongPasswordException : Exception("Wrong password")
class BadBackupException(message: String) : Exception(message)

/**
 * Backup file layout:
 *
 *   header  = "HVBK" | version (1 byte) | PBKDF2 iterations (int) | salt (16) | nonce prefix (8)
 *   chunk*  = final flag (1 byte) | length (int) | AES-256-GCM ciphertext+tag
 *
 * Each chunk's nonce is the prefix plus its index, and its authenticated data is the header plus
 * the final flag, so chunks can't be altered, reordered, dropped, or the file cut short unnoticed.
 * Chunking keeps memory flat however many photos the backup holds.
 */
object BackupCrypto {
    private val MAGIC = byteArrayOf('H'.code.toByte(), 'V'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte())
    private const val VERSION: Byte = 1
    const val DEFAULT_ITERATIONS = 150_000
    internal const val CHUNK = 64 * 1024
    private const val SALT_LEN = 16
    private const val PREFIX_LEN = 8
    private const val HEADER_LEN = 4 + 1 + 4 + SALT_LEN + PREFIX_LEN
    private const val TAG_BITS = 128

    class Header(val bytes: ByteArray, val iterations: Int, val salt: ByteArray, val noncePrefix: ByteArray)

    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int): SecretKey {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    /** Wraps [out]; everything written is encrypted with a key derived from [password]. Close to finish. */
    fun encrypt(out: OutputStream, password: CharArray, iterations: Int = DEFAULT_ITERATIONS): OutputStream {
        val rnd = SecureRandom()
        val salt = ByteArray(SALT_LEN).also(rnd::nextBytes)
        val prefix = ByteArray(PREFIX_LEN).also(rnd::nextBytes)
        val header = ByteBuffer.allocate(HEADER_LEN).put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(prefix).array()
        out.write(header)
        return EncryptingStream(out, deriveKey(password, salt, iterations), header, prefix)
    }

    /** Reads and checks the header; throws [BadBackupException] if this isn't a HomeVault backup. */
    fun readHeader(input: InputStream): Header {
        val bytes = ByteArray(HEADER_LEN)
        try {
            DataInputStream(input).readFully(bytes)
        } catch (e: EOFException) {
            throw BadBackupException("This isn't a HomeVault backup file.")
        }
        val b = ByteBuffer.wrap(bytes)
        val magic = ByteArray(4).also { b.get(it) }
        if (!magic.contentEquals(MAGIC)) throw BadBackupException("This isn't a HomeVault backup file.")
        val version = b.get()
        if (version != VERSION) throw BadBackupException("This backup was made by a newer HomeVault. Update the app first.")
        val iterations = b.int
        if (iterations !in 10_000..10_000_000) throw BadBackupException("This backup file is damaged.")
        val salt = ByteArray(SALT_LEN).also { b.get(it) }
        val prefix = ByteArray(PREFIX_LEN).also { b.get(it) }
        return Header(bytes, iterations, salt, prefix)
    }

    /** Decrypting view of [input] (positioned just after the header). */
    fun decrypt(input: InputStream, header: Header, password: CharArray): InputStream =
        DecryptingStream(input, deriveKey(password, header.salt, header.iterations), header)

    internal fun nonce(prefix: ByteArray, index: Int): ByteArray =
        ByteBuffer.allocate(12).put(prefix).putInt(index).array()

    internal fun cipher(mode: Int, key: SecretKey, prefix: ByteArray, index: Int, header: ByteArray, final: Boolean): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, key, GCMParameterSpec(TAG_BITS, nonce(prefix, index)))
            updateAAD(header)
            updateAAD(byteArrayOf(if (final) 1 else 0))
        }
}

private class EncryptingStream(
    out: OutputStream,
    private val key: SecretKey,
    private val header: ByteArray,
    private val prefix: ByteArray,
) : OutputStream() {
    private val out = DataOutputStream(out)
    private val buf = ByteArray(BackupCrypto.CHUNK)
    private var pos = 0
    private var index = 0
    private var closed = false

    override fun write(b: Int) {
        if (pos == buf.size) flushChunk(false)
        buf[pos++] = b.toByte()
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        var o = off
        var left = len
        while (left > 0) {
            if (pos == buf.size) flushChunk(false)
            val n = minOf(left, buf.size - pos)
            System.arraycopy(b, o, buf, pos, n)
            pos += n; o += n; left -= n
        }
    }

    private fun flushChunk(final: Boolean) {
        val ct = BackupCrypto.cipher(Cipher.ENCRYPT_MODE, key, prefix, index++, header, final).doFinal(buf, 0, pos)
        out.writeByte(if (final) 1 else 0)
        out.writeInt(ct.size)
        out.write(ct)
        pos = 0
    }

    override fun flush() = out.flush()

    override fun close() {
        if (closed) return
        closed = true
        flushChunk(true)
        out.close()
    }
}

private class DecryptingStream(
    input: InputStream,
    private val key: SecretKey,
    private val header: BackupCrypto.Header,
) : InputStream() {
    private val input = DataInputStream(input)
    private var buf = ByteArray(0)
    private var pos = 0
    private var index = 0
    private var done = false

    /** Loads the next chunk; false at the (authenticated) end. */
    private fun next(): Boolean {
        if (done) return false
        val flag: Int
        val len: Int
        try {
            flag = input.readUnsignedByte()
            len = input.readInt()
        } catch (e: EOFException) {
            throw BadBackupException("This backup file is incomplete.")
        }
        if (flag > 1 || len < 16 || len > BackupCrypto.CHUNK + 16) throw BadBackupException("This backup file is damaged.")
        val ct = ByteArray(len)
        try {
            input.readFully(ct)
        } catch (e: EOFException) {
            throw BadBackupException("This backup file is incomplete.")
        }
        val final = flag == 1
        buf = try {
            BackupCrypto.cipher(Cipher.DECRYPT_MODE, key, header.noncePrefix, index, header.bytes, final).doFinal(ct)
        } catch (e: AEADBadTagException) {
            // The very first chunk failing almost always means the password is wrong.
            if (index == 0) throw WrongPasswordException() else throw BadBackupException("This backup file is damaged.")
        }
        index++
        pos = 0
        if (final) done = true
        return true
    }

    override fun read(): Int {
        while (pos >= buf.size) if (!next()) return -1
        return buf[pos++].toInt() and 0xFF
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        while (pos >= buf.size) if (!next()) return -1
        val n = minOf(len, buf.size - pos)
        System.arraycopy(buf, pos, b, off, n)
        pos += n
        return n
    }

    override fun close() = input.close()
}

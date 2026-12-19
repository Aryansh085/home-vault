package com.example.homevault.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.example.homevault.HomeVaultApp
import com.example.homevault.data.PREF_RESTORED_AT
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** What a backup holds, shown before restoring. */
data class BackupSummary(
    val createdAt: Long,
    val dbVersion: Int,
    val items: Int,
    val notes: Int,
    val files: Int,
) {
    companion object
}

/** A backup that has been decrypted and checked, waiting for the user to confirm the restore. */
class StagedRestore(val summary: BackupSummary, internal val dir: File)

/**
 * Makes and restores backups. Everything happens on the phone: the backup is one encrypted file the
 * user saves wherever they like (see [BackupCrypto]). Nothing is ever sent anywhere by HomeVault.
 *
 * Inside the encrypted file is a zip of: manifest.json, db/homevault.db, prefs.json and files/vault/…
 */
class BackupManager(private val app: HomeVaultApp) {
    private val context: Context get() = app

    private val dbFile get() = context.getDatabasePath(DB_NAME)
    private val vaultDir get() = File(context.filesDir, "vault")
    private val prefs get() = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ---- Export ------------------------------------------------------------------------------

    suspend fun export(uri: Uri, password: CharArray): BackupSummary = withContext(Dispatchers.IO) {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw BadBackupException("Couldn't write to that location.")
        out.use { write(it, password) }
    }

    /** Writes a complete encrypted backup to [raw] (which the caller closes). */
    fun write(raw: OutputStream, password: CharArray): BackupSummary {
        val summary = BackupSummary(
            createdAt = System.currentTimeMillis(),
            dbVersion = app.db.openHelper.readableDatabase.version,
            items = count("items"),
            notes = count("notes"),
            files = vaultDir.listFiles()?.count { it.isFile } ?: 0,
        )
        val enc = BackupCrypto.encrypt(raw, password)
        ZipOutputStream(enc).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(summary.toJson().toString().toByteArray())
            zip.closeEntry()

            zip.putNextEntry(ZipEntry(PREFS))
            zip.write(prefsToJson().toString().toByteArray())
            zip.closeEntry()

            snapshotDb { file ->
                zip.putNextEntry(ZipEntry(DB_ENTRY))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }

            // Photos and PDFs are already compressed; don't waste time squeezing them again.
            zip.setLevel(Deflater.BEST_SPEED)
            vaultDir.listFiles()?.filter { it.isFile }?.forEach { f ->
                zip.putNextEntry(ZipEntry(FILES_PREFIX + f.name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return summary
    }

    /**
     * Hands [block] a consistent copy of the database file. Everything committed so far is first
     * moved into the main file; then a write transaction is held so nothing can change it mid-copy.
     */
    private fun snapshotDb(block: (File) -> Unit) {
        val db = app.db.openHelper.writableDatabase
        val wal = File(dbFile.path + "-wal")
        repeat(20) {
            // Fold everything committed into the main file. Busy if a read is mid-way; just retry.
            val busy = db.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() && it.getInt(0) != 0 }
            if (!busy) {
                db.beginTransaction()
                try {
                    // Nothing slipped in between the checkpoint and the lock: the main file is complete.
                    if (!wal.exists() || wal.length() == 0L) {
                        block(dbFile)
                        return
                    }
                } finally {
                    db.endTransaction()
                }
            }
            Thread.sleep(100)
        }
        throw BadBackupException("HomeVault was busy. Try again in a moment.")
    }

    private fun count(table: String): Int =
        app.db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $table").use { if (it.moveToFirst()) it.getInt(0) else 0 }

    // ---- Restore -----------------------------------------------------------------------------

    /**
     * Decrypts and checks the backup into a private staging folder. Nothing in the app changes yet.
     * Throws [WrongPasswordException] or [BadBackupException].
     */
    suspend fun stage(uri: Uri, password: CharArray): StagedRestore = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw BadBackupException("Couldn't open that file.")
        input.use { stage(it, password) }
    }

    fun stage(raw: InputStream, password: CharArray): StagedRestore {
        val dir = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            val header = BackupCrypto.readHeader(raw)
            val files = File(dir, "files").apply { mkdirs() }
            var summary: BackupSummary? = null
            var sawDb = false
            var sawPrefs = false
            val plain = BackupCrypto.decrypt(raw, header, password)
            ZipInputStream(plain).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    when {
                        e.isDirectory -> {}
                        e.name == MANIFEST -> summary = BackupSummary.fromJson(JSONObject(zip.readBytes().decodeToString()))
                        e.name == PREFS -> { File(dir, PREFS).writeBytes(zip.readBytes()); sawPrefs = true }
                        e.name == DB_ENTRY -> { File(dir, DB_NAME).outputStream().use { zip.copyTo(it) }; sawDb = true }
                        e.name.startsWith(FILES_PREFIX) -> {
                            val name = e.name.removePrefix(FILES_PREFIX)
                            // Only plain file names: nothing may escape the staging folder.
                            if (name.isEmpty() || name.contains('/') || name.contains('\\') || name.startsWith(".")) {
                                throw BadBackupException("This backup file is damaged.")
                            }
                            File(files, name).outputStream().use { zip.copyTo(it) }
                        }
                        else -> {} // Unknown entries from a future version are ignored.
                    }
                    zip.closeEntry()
                }
                // Read to the authenticated end so a cut-short file is caught here, not after restoring.
                // This must drain the decrypting stream itself: once the last entry is read, the zip
                // stream reports the end without reading any further.
                val rest = ByteArray(8 * 1024)
                while (plain.read(rest) != -1) Unit
            }
            val s = summary ?: throw BadBackupException("This backup file is damaged.")
            if (!sawDb || !sawPrefs) throw BadBackupException("This backup file is damaged.")
            val current = app.db.openHelper.readableDatabase.version
            if (s.dbVersion > current) throw BadBackupException("This backup was made by a newer HomeVault. Update the app first.")
            checkDb(File(dir, DB_NAME), s.dbVersion)
            return StagedRestore(s, dir)
        } catch (t: Throwable) {
            dir.deleteRecursively()
            throw t
        }
    }

    private fun checkDb(file: File, expectedVersion: Int) {
        val ok = try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                val integrity = db.rawQuery("PRAGMA quick_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
                integrity && db.version == expectedVersion
            }
        } catch (e: Exception) {
            false
        }
        if (!ok) throw BadBackupException("The data inside this backup is damaged.")
    }

    fun discard(staged: StagedRestore) {
        staged.dir.deleteRecursively()
    }

    /**
     * Replaces everything in the app with the staged backup. The database is closed for good, so
     * the caller must restart the app straight afterwards ([restartApp]).
     */
    suspend fun apply(staged: StagedRestore) = withContext(Dispatchers.IO) {
        val dir = staged.dir
        // Settings first: if anything below fails, the old database and files are still in place.
        restorePrefs(JSONObject(File(dir, PREFS).readText()))

        app.db.close()
        listOf("", "-wal", "-shm", "-journal").forEach { File(dbFile.path + it).delete() }
        File(dir, DB_NAME).copyTo(dbFile, overwrite = true)

        val old = File(context.filesDir, "vault-old")
        old.deleteRecursively()
        if (vaultDir.exists()) vaultDir.renameTo(old)
        val incoming = File(dir, "files")
        if (!incoming.renameTo(vaultDir)) {
            incoming.copyRecursively(vaultDir, overwrite = true)
        }
        old.deleteRecursively()
        dir.deleteRecursively()
    }

    // ---- Settings ------------------------------------------------------------------------------

    private fun prefsToJson(): JSONObject {
        val o = JSONObject()
        prefs.all.forEach { (k, v) ->
            val entry = when (v) {
                is Boolean -> JSONObject().put("t", "b").put("v", v)
                is Int -> JSONObject().put("t", "i").put("v", v)
                is Long -> JSONObject().put("t", "l").put("v", v)
                is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                is String -> JSONObject().put("t", "s").put("v", v)
                is Set<*> -> JSONObject().put("t", "ss").put("v", JSONArray(v.map { it.toString() }))
                else -> null
            }
            if (entry != null) o.put(k, entry)
        }
        return o
    }

    private fun restorePrefs(o: JSONObject) {
        val e = prefs.edit().clear()
        o.keys().forEach { k ->
            val entry = o.getJSONObject(k)
            when (entry.getString("t")) {
                "b" -> e.putBoolean(k, entry.getBoolean("v"))
                "i" -> e.putInt(k, entry.getInt("v"))
                "l" -> e.putLong(k, entry.getLong("v"))
                "f" -> e.putFloat(k, entry.getDouble("v").toFloat())
                "s" -> e.putString(k, entry.getString("v"))
                "ss" -> e.putStringSet(k, entry.getJSONArray("v").let { a -> (0 until a.length()).map(a::getString).toSet() })
            }
        }
        e.putLong(PREF_RESTORED_AT, System.currentTimeMillis())
        e.commit()
    }

    companion object {
        const val DB_NAME = "homevault.db"
        const val PREFS_NAME = "homevault"
        private const val MANIFEST = "manifest.json"
        private const val PREFS = "prefs.json"
        private const val DB_ENTRY = "db/$DB_NAME"
        private const val FILES_PREFIX = "files/vault/"

        fun fileName(auto: Boolean = false, at: Long = System.currentTimeMillis()): String {
            val stamp = java.text.SimpleDateFormat("yyyy-MM-dd_HHmm", java.util.Locale.US).format(java.util.Date(at))
            return if (auto) "HomeVault-auto-$stamp.hvbackup" else "HomeVault-$stamp.hvbackup"
        }
    }
}

private fun BackupSummary.toJson() = JSONObject()
    .put("format", 1)
    .put("app", "HomeVault")
    .put("createdAt", createdAt)
    .put("dbVersion", dbVersion)
    .put("items", items)
    .put("notes", notes)
    .put("files", files)

private fun BackupSummary.Companion.fromJson(o: JSONObject): BackupSummary {
    if (o.optString("app") != "HomeVault") throw BadBackupException("This isn't a HomeVault backup file.")
    return BackupSummary(
        createdAt = o.getLong("createdAt"),
        dbVersion = o.getInt("dbVersion"),
        items = o.optInt("items"),
        notes = o.optInt("notes"),
        files = o.optInt("files"),
    )
}

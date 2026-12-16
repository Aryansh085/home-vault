package com.example.homevault.backup

import com.example.homevault.util.AppConfig
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.homevault.HomeVaultApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Weekly automatic backup into a folder the user picked. The backup password is kept encrypted
 * with a key that lives in the phone's Android Keystore and can't be copied off the phone.
 */
object AutoBackup {
    private const val WORK = "auto-backup"
    private const val PREFS = "backup"
    private const val KEY_FOLDER = "folder"
    private const val KEY_SECRET = "secret"
    private const val KEY_LAST = "last_backup"
    private const val KEY_LAST_ERROR = "last_error"
    private const val KEY_ALIAS = "homevault_backup_password"
    const val KEEP = AppConfig.AUTO_BACKUP_KEEP

    data class Status(val folder: Uri?, val lastBackup: Long?, val lastError: String?)

    private val _status = MutableStateFlow(Status(null, null, null))
    val status: StateFlow<Status> = _status

    private fun sp(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun refresh(context: Context) {
        val sp = sp(context)
        _status.value = Status(
            folder = sp.getString(KEY_FOLDER, null)?.let(Uri::parse),
            lastBackup = sp.getLong(KEY_LAST, 0L).takeIf { it > 0 },
            lastError = sp.getString(KEY_LAST_ERROR, null),
        )
    }

    fun enabled(context: Context) = sp(context).getString(KEY_FOLDER, null) != null

    /** Turns weekly backups on into [folder] (a tree uri from the system folder picker). */
    fun enable(context: Context, folder: Uri, password: CharArray) {
        context.contentResolver.takePersistableUriPermission(
            folder, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        sp(context).edit()
            .putString(KEY_FOLDER, folder.toString())
            .putString(KEY_SECRET, seal(String(password)))
            .remove(KEY_LAST_ERROR)
            .apply()
        schedule(context, ExistingPeriodicWorkPolicy.UPDATE)
        refresh(context)
    }

    fun disable(context: Context) {
        sp(context).getString(KEY_FOLDER, null)?.let { f ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(f), Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        sp(context).edit().remove(KEY_FOLDER).remove(KEY_SECRET).remove(KEY_LAST_ERROR).apply()
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(KEY_ALIAS) }
        refresh(context)
    }

    fun ensureScheduled(context: Context) {
        refresh(context)
        if (enabled(context)) schedule(context, ExistingPeriodicWorkPolicy.KEEP)
    }

    private fun schedule(context: Context, policy: ExistingPeriodicWorkPolicy) {
        val req = PeriodicWorkRequestBuilder<AutoBackupWorker>(AppConfig.AUTO_BACKUP_EVERY_DAYS, TimeUnit.DAYS)
            // Turning it on makes a backup straight away, so the first scheduled one is a week later.
            .setInitialDelay(AppConfig.AUTO_BACKUP_EVERY_DAYS, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, policy, req)
    }

    fun recordManual(context: Context) {
        sp(context).edit().putLong(KEY_LAST, System.currentTimeMillis()).apply()
        refresh(context)
    }

    /** Writes one backup into the chosen folder and keeps only the newest [KEEP] automatic ones. */
    private val running = Mutex()

    suspend fun runNow(app: HomeVaultApp) = running.withLock { backup(app) }

    private suspend fun backup(app: HomeVaultApp) {
        val sp = sp(app)
        val folder = sp.getString(KEY_FOLDER, null)?.let(Uri::parse) ?: return
        val password = sp.getString(KEY_SECRET, null)?.let(::open) ?: throw BadBackupException("Backup password is missing.")
        try {
            val resolver = app.contentResolver
            val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
            val doc = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", BackupManager.fileName(auto = true))
                ?: throw BadBackupException("Couldn't create a file in the backup folder.")
            try {
                BackupManager(app).export(doc, password.toCharArray())
            } catch (t: Throwable) {
                runCatching { DocumentsContract.deleteDocument(resolver, doc) } // Don't leave half a backup behind.
                throw t
            }
            prune(app, folder)
            sp.edit().putLong(KEY_LAST, System.currentTimeMillis()).remove(KEY_LAST_ERROR).apply()
        } catch (t: Throwable) {
            sp.edit().putString(KEY_LAST_ERROR, t.message ?: "Backup failed").apply()
            throw t
        } finally {
            refresh(app)
        }
    }

    private fun prune(context: Context, folder: Uri) {
        val resolver = context.contentResolver
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val autos = mutableListOf<Pair<String, String>>() // name, documentId
        resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                if (name.startsWith("HomeVault-auto-") && name.endsWith(".hvbackup")) autos += name to c.getString(1)
            }
        }
        // Names carry the date and time, so sorting by name sorts by age.
        autos.sortedByDescending { it.first }.drop(KEEP).forEach { (_, id) ->
            runCatching { DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(folder, id)) }
        }
    }

    // ---- Keystore-sealed password -----------------------------------------------------------

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }.generateKey()
    }

    private fun seal(text: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val ct = c.doFinal(text.toByteArray())
        return Base64.encodeToString(c.iv + ct, Base64.NO_WRAP)
    }

    private fun open(sealed: String): String {
        val all = Base64.decode(sealed, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, 12))
        }
        return String(c.doFinal(all, 12, all.size - 12))
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        AutoBackup.runNow(applicationContext as HomeVaultApp)
        Result.success()
    } catch (t: Throwable) {
        if (runAttemptCount < 2) Result.retry() else Result.failure()
    }
}

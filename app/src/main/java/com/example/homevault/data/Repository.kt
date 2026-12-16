package com.example.homevault.data

import com.example.homevault.util.AppConfig
import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import com.example.homevault.util.daysFromToday
import java.io.File
import java.time.LocalDate

class Repository(private val context: Context, db: AppDatabase) {
    val items = db.itemDao()
    val documents = db.documentDao()
    val amcs = db.amcDao()
    val services = db.serviceDao()
    val notes = db.noteDao()
    val tasks = db.taskDao()

    val dueEvents: Flow<List<DueEvent>> =
        combine(items.observeAll(), amcs.observeAll(), services.observeAll(), ::buildDueEvents)

    suspend fun dueEventsNow(): List<DueEvent> = dueEvents.first()

    /** What needs attention right now, honouring each event's reminder window, Done and Snooze. */
    fun alerts(prefs: Prefs): Flow<List<Alert>> =
        combine(dueEvents, prefs.leadDays, prefs.done, prefs.snoozed) { events, _, done, snoozed ->
            alertsFor(events, { it.date.daysFromToday() }, prefs::leadFor, done, snoozed, System.currentTimeMillis())
        }

    /** Deletes the item, its rows (by cascade) and every file that belonged to it. */
    suspend fun deleteItem(item: Item) {
        val files = documents.forItemOnce(item.id).map { it.filePath } + listOfNotNull(item.photoPath)
        items.delete(item)
        withContext(Dispatchers.IO) { files.forEach { File(it).delete() } }
    }

    suspend fun deleteDocument(doc: ItemDocument) {
        documents.delete(doc)
        withContext(Dispatchers.IO) { File(doc.filePath).delete() }
    }

    // ---- Files -------------------------------------------------------------------------------

    private fun vaultDir(): File = File(context.filesDir, "vault").apply { mkdirs() }

    fun newFile(prefix: String, ext: String): File =
        File(vaultDir(), "${prefix}_${System.currentTimeMillis()}.$ext")

    /** A content:// uri other apps (camera, viewers) can use for a file in the vault. */
    fun shareableUri(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun mimeOf(uri: Uri): String = context.contentResolver.getType(uri) ?: "application/octet-stream"

    /** Copies a picked file into the vault so it survives the original being deleted. */
    suspend fun importFile(uri: Uri, prefix: String): Pair<File, String>? = withContext(Dispatchers.IO) {
        val mime = mimeOf(uri)
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
        val dest = newFile(prefix, ext)
        runCatching {
            context.contentResolver.openInputStream(uri)!!.use { input ->
                dest.outputStream().use { input.copyTo(it) }
            }
            dest to mime
        }.onFailure { dest.delete() }.getOrNull()
    }

    suspend fun deleteFile(path: String) = withContext(Dispatchers.IO) { File(path).delete() }

    /**
     * Tasks are kept for a month, matching the day strip in My tasks: anything planned [AppConfig.TASK_KEEP_DAYS]
     * or more days ago is deleted, done or not. Returns how many were deleted.
     */
    suspend fun deleteOldTasks(today: Long = LocalDate.now().toEpochDay()): Int = tasks.deleteUpTo(oldestTaskDayToDelete(today))
}

/** The latest day whose tasks are deleted (today - [AppConfig.TASK_KEEP_DAYS]). */
fun oldestTaskDayToDelete(today: Long): Long = today - AppConfig.TASK_KEEP_DAYS

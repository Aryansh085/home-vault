package com.example.homevault.ui.settings

import androidx.compose.material.icons.filled.Backup
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.homevault.HomeVaultApp
import com.example.homevault.MainActivity
import com.example.homevault.backup.AutoBackup
import com.example.homevault.backup.BackupManager
import com.example.homevault.backup.StagedRestore
import com.example.homevault.backup.WrongPasswordException
import com.example.homevault.security.askScreenLock
import com.example.homevault.security.screenLockAvailable
import com.example.homevault.ui.appViewModel
import com.example.homevault.ui.theme.StatusColors
import com.example.homevault.util.asDate
import com.example.homevault.util.relativeTime
import kotlinx.coroutines.launch

private const val MIN_PASSWORD = 8

sealed interface BackupStep {
    data object Idle : BackupStep
    data class ExportPassword(val uri: Uri) : BackupStep
    data class AutoPassword(val folder: Uri) : BackupStep
    data class RestorePassword(val uri: Uri, val error: String? = null) : BackupStep
    data class ConfirmRestore(val staged: StagedRestore) : BackupStep
    data class Working(val message: String) : BackupStep
    data class Message(val title: String, val text: String, val isError: Boolean = false) : BackupStep
}

class BackupViewModel(private val app: HomeVaultApp) : ViewModel() {
    private val manager = BackupManager(app)
    var step by mutableStateOf<BackupStep>(BackupStep.Idle)

    /** Set after a successful restore; the screen then restarts the app. */
    var restartNeeded by mutableStateOf(false)
        private set

    fun export(uri: Uri, password: CharArray) {
        step = BackupStep.Working("Encrypting and saving your backup…")
        viewModelScope.launch {
            step = try {
                val s = manager.export(uri, password)
                AutoBackup.recordManual(app)
                val size = sizeOf(uri)?.let { " (${Formatter.formatShortFileSize(app, it)})" } ?: ""
                BackupStep.Message(
                    "Backup saved",
                    "${count(s.items, "item")}, ${count(s.notes, "note")} and ${count(s.files, "bill or photo", "bills & photos")} saved$size.\n\n" +
                        "Keep the password safe: without it this backup can't be opened.",
                )
            } catch (t: Throwable) {
                runCatching { DocumentsContract.deleteDocument(app.contentResolver, uri) }
                BackupStep.Message("Backup failed", t.message ?: "Something went wrong.", isError = true)
            } finally {
                password.fill(' ')
            }
        }
    }

    fun stage(uri: Uri, password: CharArray) {
        step = BackupStep.Working("Checking backup…")
        viewModelScope.launch {
            step = try {
                BackupStep.ConfirmRestore(manager.stage(uri, password))
            } catch (e: WrongPasswordException) {
                BackupStep.RestorePassword(uri, "Wrong password. Try again.")
            } catch (t: Throwable) {
                BackupStep.Message("Can't restore", t.message ?: "This file couldn't be read.", isError = true)
            } finally {
                password.fill(' ')
            }
        }
    }

    fun cancelRestore(staged: StagedRestore) {
        manager.discard(staged)
        step = BackupStep.Idle
    }

    fun restore(staged: StagedRestore) {
        step = BackupStep.Working("Restoring… HomeVault will restart.")
        viewModelScope.launch {
            try {
                manager.apply(staged)
                restartNeeded = true
            } catch (t: Throwable) {
                // The database may already be closed: restart anyway so the app reopens cleanly.
                step = BackupStep.Message("Restore failed", (t.message ?: "Something went wrong.") + "\n\nHomeVault will restart.", isError = true)
                restartNeeded = true
            }
        }
    }

    fun enableAuto(folder: Uri, password: CharArray) {
        step = BackupStep.Working("Making the first automatic backup…")
        viewModelScope.launch {
            step = try {
                AutoBackup.enable(app, folder, password)
                AutoBackup.runNow(app)
                app.prefs.clearRestored() // the after-restore reminder has done its job
                BackupStep.Message("Automatic backup is on", "A backup was just saved. From now on one is made every week, keeping the newest ${AutoBackup.KEEP}.")
            } catch (t: Throwable) {
                AutoBackup.disable(app)
                BackupStep.Message("Couldn't turn on automatic backup", t.message ?: "Something went wrong.", isError = true)
            } finally {
                password.fill(' ')
            }
        }
    }

    private fun sizeOf(uri: Uri): Long? = runCatching {
        app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null
        }
    }.getOrNull()
}

private fun restartApp(activity: Activity) {
    activity.startActivity(
        Intent(activity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )
    activity.finishAffinity()
    Runtime.getRuntime().exit(0)
}

/** Starts the backup flows; their dialogs are drawn wherever [rememberBackupActions] is called. */
class BackupActions(val backUpNow: () -> Unit, val restore: () -> Unit, val turnOnWeekly: () -> Unit)

/**
 * Everything needed to back up, restore and turn on weekly backups from any screen: the file
 * pickers, the owner check, and the dialogs, which this composable draws.
 */
@Composable
fun rememberBackupActions(): BackupActions {
    val context = LocalContext.current
    val activity = context as FragmentActivity
    val app = context.applicationContext as HomeVaultApp
    val vm = appViewModel { BackupViewModel(it) }
    LaunchedEffect(vm.restartNeeded) { if (vm.restartNeeded) { kotlinx.coroutines.delay(1200); restartApp(activity) } }

    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) vm.step = BackupStep.ExportPassword(uri)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.step = BackupStep.RestorePassword(uri)
    }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.step = BackupStep.AutoPassword(uri)
    }

    /** The backup holds everything, private notes included: confirm it's the owner first. */
    fun owner(title: String, then: () -> Unit) {
        if (screenLockAvailable(activity)) askScreenLock(activity, app.lock, title, "Confirm it's you", then) else then()
    }

    BackupDialogs(vm)

    return remember(vm) {
        BackupActions(
            backUpNow = { owner("Back up HomeVault") { app.lock.expectReturn(); create.launch(BackupManager.fileName()) } },
            restore = { owner("Restore a backup") { app.lock.expectReturn(); open.launch(arrayOf("*/*")) } },
            turnOnWeekly = { owner("Turn on automatic backup") { app.lock.expectReturn(); pickFolder.launch(null) } },
        )
    }
}

@Composable
fun BackupCard() {
    val context = LocalContext.current
    val actions = rememberBackupActions()
    val status by AutoBackup.status.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { AutoBackup.refresh(context) }
    SettingsSection(
        "Backup & restore",
        status.lastBackup?.let { "Last backup: ${it.relativeTime()}" } ?: "No backup yet: tap to set one up",
        Icons.Default.Backup,
        SectionColors.backup,
        summaryColor = if (status.lastBackup == null) StatusColors.warn else null,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Saves everything (items, bills, photos, notes and settings) into one password-protected file, " +
                    "wherever you choose: phone storage, SD card or USB drive. HomeVault itself never uploads anything.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                status.lastBackup?.let { "Last backup: ${it.relativeTime()}" } ?: "No backup yet",
                style = MaterialTheme.typography.bodyMedium,
                color = if (status.lastBackup == null) StatusColors.warn else MaterialTheme.colorScheme.onSurface,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = actions.backUpNow) { Text("Back up now") }
                OutlinedButton(onClick = actions.restore) { Text("Restore") }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Back up every week", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        status.folder?.let { "Into ${folderName(it)} · keeps the newest ${AutoBackup.KEEP}" } ?: "Into a folder you choose",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = status.folder != null, onCheckedChange = { on ->
                    if (on) actions.turnOnWeekly()
                    else AutoBackup.disable(context)
                })
            }
            status.lastError?.takeIf { status.folder != null }?.let {
                Text("Last automatic backup failed: $it", style = MaterialTheme.typography.bodySmall, color = StatusColors.bad)
            }
        }
    }
}

@Composable
private fun BackupDialogs(vm: BackupViewModel) {
    val context = LocalContext.current
    when (val s = vm.step) {
        BackupStep.Idle -> {}
        is BackupStep.ExportPassword -> NewPasswordDialog(
            title = "Protect this backup",
            onCancel = {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, s.uri) }
                vm.step = BackupStep.Idle
            },
            onConfirm = { vm.export(s.uri, it) },
        )
        is BackupStep.AutoPassword -> NewPasswordDialog(
            title = "Password for automatic backups",
            onCancel = { vm.step = BackupStep.Idle },
            onConfirm = { vm.enableAuto(s.folder, it) },
        )
        is BackupStep.RestorePassword -> RestorePasswordDialog(
            error = s.error,
            onCancel = { vm.step = BackupStep.Idle },
            onConfirm = { vm.stage(s.uri, it) },
        )
        is BackupStep.ConfirmRestore -> {
            val sum = s.staged.summary
            AlertDialog(
                onDismissRequest = { vm.cancelRestore(s.staged) },
                title = { Text("Replace everything?") },
                text = {
                    Text(
                        "Backup from ${sum.createdAt.asDate()}: ${count(sum.items, "item")}, ${count(sum.notes, "note")}, " +
                            "${count(sum.files, "bill or photo", "bills & photos")}.\n\n" +
                            "Everything currently in HomeVault on this phone will be replaced by this backup. HomeVault will then restart.",
                    )
                },
                confirmButton = { TextButton(onClick = { vm.restore(s.staged) }) { Text("Replace & restore", color = StatusColors.bad) } },
                dismissButton = { TextButton(onClick = { vm.cancelRestore(s.staged) }) { Text("Cancel") } },
            )
        }
        is BackupStep.Working -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Please wait") },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(s.message)
                }
            },
            confirmButton = {},
        )
        is BackupStep.Message -> AlertDialog(
            onDismissRequest = { vm.step = BackupStep.Idle },
            title = { Text(s.title, color = if (s.isError) StatusColors.bad else MaterialTheme.colorScheme.onSurface) },
            text = { Text(s.text) },
            confirmButton = { TextButton(onClick = { vm.step = BackupStep.Idle }) { Text("OK") } },
        )
    }
}

private fun count(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

private fun folderName(tree: Uri): String =
    runCatching { DocumentsContract.getTreeDocumentId(tree).substringAfterLast(':').substringAfterLast('/').ifBlank { "your folder" } }
        .getOrDefault("your folder")

@Composable
private fun NewPasswordDialog(title: String, onCancel: () -> Unit, onConfirm: (CharArray) -> Unit) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "The backup is encrypted with this password. You'll need it to restore. " +
                        "If you forget it, the backup can't be opened by anyone, including you.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                PasswordField(first, { first = it; error = null }, "Password (at least $MIN_PASSWORD characters)")
                PasswordField(second, { second = it; error = null }, "Confirm password")
                error?.let { Text(it, color = StatusColors.bad, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                error = when {
                    first.length < MIN_PASSWORD -> "Use at least $MIN_PASSWORD characters."
                    first != second -> "The passwords don't match."
                    else -> null
                }
                if (error == null) onConfirm(first.toCharArray())
            }) { Text("Continue") }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

@Composable
private fun RestorePasswordDialog(error: String?, onCancel: () -> Unit, onConfirm: (CharArray) -> Unit) {
    var pw by remember(error) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Backup password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Enter the password this backup was made with.", style = MaterialTheme.typography.bodyMedium)
                PasswordField(pw, { pw = it }, "Password")
                error?.let { Text(it, color = StatusColors.bad, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(onClick = { if (pw.isNotEmpty()) onConfirm(pw.toCharArray()) }) { Text("Open") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { show = !show }) {
                Icon(if (show) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (show) "Hide password" else "Show password")
            }
        },
    )
}

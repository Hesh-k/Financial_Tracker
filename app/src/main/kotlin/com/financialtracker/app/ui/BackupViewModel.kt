package com.financialtracker.app.ui

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.financialtracker.app.FinancialTrackerApp
import com.financialtracker.app.backup.BackupError
import com.financialtracker.app.backup.BackupState
import com.financialtracker.app.backup.BackupWorker
import com.financialtracker.app.backup.DriveAccess
import com.financialtracker.app.backup.DriveBackup
import com.financialtracker.app.backup.DriveBackupFile
import com.financialtracker.app.backup.Frequency
import com.financialtracker.app.backup.InvalidBackupException
import com.financialtracker.app.data.LedgerData
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import java.io.IOException
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun BackupError.message(): String = when (this) {
    BackupError.RECONNECT -> "Google Drive needs to be connected again."
    BackupError.OFFLINE -> "Couldn't reach Google Drive. Check the internet connection."
    BackupError.DRIVE_FULL -> "Your Google Drive is full."
    BackupError.OTHER -> "Google Drive reported a problem. Try again later."
}

class BackupViewModel(private val app: FinancialTrackerApp) : ViewModel() {
    val state: StateFlow<BackupState?> =
        app.backupSettings.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    /** What is happening now, or null when idle. Only one action runs at a time. */
    var busy by mutableStateOf<String?>(null)
        private set

    /** One message to show and then clear. */
    var message by mutableStateOf<String?>(null)

    /** Google's consent screen, waiting to be opened. */
    var consent by mutableStateOf<PendingIntent?>(null)

    /** Backups to choose from, or null when not choosing. */
    var choices by mutableStateOf<List<DriveBackupFile>?>(null)

    /** A checked backup, waiting for the user to confirm replacing the current data. */
    var readyToRestore by mutableStateOf<LedgerData?>(null)

    fun connect() = work("Connecting…") { finishConnecting(app.driveAuth.access()) }

    fun onConsentResult(result: Intent?) = work("Connecting…") {
        finishConnecting(app.driveAuth.accessFrom(result))
    }

    private suspend fun finishConnecting(access: DriveAccess) {
        when (access) {
            is DriveAccess.NeedsConsent -> consent = access.screen
            is DriveAccess.Granted -> {
                app.backupSettings.setConnected(true)
                BackupWorker.schedule(app, app.backupSettings)
                busy = "Backing up…"
                message = app.driveBackup.run()?.message() ?: "Connected and backed up"
            }
        }
    }

    fun disconnect() = work("Disconnecting…") {
        app.backupSettings.setConnected(false)
        BackupWorker.schedule(app, app.backupSettings)
    }

    fun setSchedule(frequency: Frequency, time: LocalTime) {
        viewModelScope.launch {
            app.backupSettings.setSchedule(frequency, time)
            BackupWorker.schedule(app, app.backupSettings)
        }
    }

    fun backUpNow() = work("Backing up…") {
        message = app.driveBackup.run()?.message() ?: "Backed up to Google Drive"
    }

    fun chooseFromDrive() = work("Loading backups…") {
        val found = app.driveBackup.list()
        if (found.isEmpty()) message = "There are no backups in Google Drive yet" else choices = found
    }

    fun openFromDrive(backup: DriveBackupFile) {
        choices = null
        work("Checking the backup…") { readyToRestore = app.driveBackup.read(backup) }
    }

    fun saveToFile(uri: Uri) = work("Saving…") {
        val snapshot = app.snapshots.create()
        try {
            withContext(Dispatchers.IO) {
                val output = app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot write")
                output.use { out -> snapshot.inputStream().use { it.copyTo(out) } }
            }
        } finally {
            snapshot.delete()
        }
        message = "Backup file saved"
    }

    fun openFile(uri: Uri) = work("Checking the backup…") {
        readyToRestore = withContext(Dispatchers.IO) {
            val input = app.contentResolver.openInputStream(uri) ?: throw IOException("Cannot read")
            input.use { app.snapshots.read(it) }
        }
    }

    fun restore(data: LedgerData) {
        readyToRestore = null
        work("Restoring…") {
            app.snapshots.restore(data)
            message = "Backup restored"
        }
    }

    private fun work(label: String, action: suspend () -> Unit) {
        if (busy != null) return
        busy = label
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: InvalidBackupException) {
                message = "That file isn't a usable backup. Nothing was changed."
            } catch (e: Exception) {
                message = describe(e)
            } finally {
                busy = null
            }
        }
    }

    private fun describe(e: Exception): String = when {
        e is ApiException && e.statusCode == CommonStatusCodes.CANCELED -> "Google Drive was not connected"
        e is ApiException && e.statusCode == CommonStatusCodes.DEVELOPER_ERROR ->
            "Google doesn't recognise this app yet. Finish the Google Cloud setup first."
        else -> DriveBackup.errorFor(e).message()
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { BackupViewModel(this[APPLICATION_KEY] as FinancialTrackerApp) }
        }
    }
}

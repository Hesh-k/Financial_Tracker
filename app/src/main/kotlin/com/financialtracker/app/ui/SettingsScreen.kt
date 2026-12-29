package com.financialtracker.app.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.financialtracker.app.backup.BackupState
import com.financialtracker.app.backup.DriveBackupFile
import com.financialtracker.app.backup.Frequency
import com.financialtracker.app.data.LedgerData
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

private fun Frequency.label() = when (this) {
    Frequency.OFF -> "Off"
    Frequency.DAILY -> "Daily"
    Frequency.WEEKLY -> "Weekly, on Sunday"
}

@Composable
fun SettingsScreen(
    backup: BackupViewModel,
    onBack: () -> Unit,
    open: (Screen) -> Unit,
    showMessage: (String) -> Unit,
) {
    val state = backup.state.collectAsStateWithLifecycle().value ?: return
    val idle = backup.busy == null

    val consentScreen = rememberLauncherForActivityResult(StartIntentSenderForResult()) {
        if (it.resultCode == Activity.RESULT_OK) {
            backup.onConsentResult(it.data)
        } else {
            backup.message = "Google Drive was not connected"
        }
    }
    val saveFile = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) {
        if (it != null) backup.saveToFile(it)
    }
    val openFile = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) backup.openFile(it) }

    LaunchedEffect(backup.consent) {
        backup.consent?.let {
            backup.consent = null
            consentScreen.launch(IntentSenderRequest.Builder(it.intentSender).build())
        }
    }
    LaunchedEffect(backup.message) {
        backup.message?.let {
            backup.message = null
            showMessage(it)
        }
    }

    FormScreen("Settings", onBack) {
        Card { SettingRow("Categories", "Add, rename or delete") { open(Screen.Categories) } }

        Section("Google Drive backup") {
            Status(state, backup.busy)
            if (state.connected) {
                Schedule(state, backup::setSchedule)
                HorizontalDivider()
                SettingRow("Back up now", enabled = idle, onClick = backup::backUpNow)
                SettingRow("Restore from Google Drive", enabled = idle, onClick = backup::chooseFromDrive)
                SettingRow("Reconnect", enabled = idle, onClick = backup::connect)
                SettingRow("Disconnect", "Existing backups stay in Drive", idle, backup::disconnect)
            } else {
                SettingRow("Connect Google Drive", "The app can only see its own backups", idle, backup::connect)
            }
        }

        Section("Backup file") {
            SettingRow("Save a backup file", "Works without the internet", idle) {
                saveFile.launch("finance-${LocalDate.now()}.db")
            }
            SettingRow("Restore from a file", enabled = idle) { openFile.launch(arrayOf("*/*")) }
        }
    }

    backup.choices?.let { choices ->
        ChooseBackup(choices, onChoose = backup::openFromDrive, onDismiss = { backup.choices = null })
    }
    backup.readyToRestore?.let { data ->
        ConfirmRestore(data, onConfirm = { backup.restore(data) }, onDismiss = { backup.readyToRestore = null })
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Card(content)
    }
}

@Composable
private fun SettingRow(title: String, details: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            title,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
        if (details != null) Label(details)
    }
}

@Composable
private fun Status(state: BackupState, busy: String?) {
    Column(Modifier.padding(16.dp)) {
        Text(
            text = busy
                ?: state.lastSuccessAt?.let { "Last backup: " + momentLabel(it) }
                ?: "No backup yet",
            style = MaterialTheme.typography.titleMedium,
        )
        val error = state.lastError
        if (busy == null && state.connected && error != null) {
            Text("Last try failed. " + error.message(), color = MaterialTheme.colorScheme.error)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Schedule(state: BackupState, onChange: (Frequency, LocalTime) -> Unit) {
    var choosingTime by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Choice(
            label = "Back up automatically",
            options = Frequency.entries,
            selected = { it == state.frequency },
            onSelect = { onChange(it, state.time) },
            text = { it.label() },
        )
    }
    if (state.frequency != Frequency.OFF) {
        SettingRow("At " + timeLabel(state.time), "Android may run it a little later, once online") {
            choosingTime = true
        }
    }
    if (choosingTime) {
        val picker = rememberTimePickerState(state.time.hour, state.time.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { choosingTime = false },
            title = { Text("Backup time") },
            text = { TimeInput(picker) },
            confirmButton = {
                TextButton(onClick = {
                    onChange(state.frequency, LocalTime.of(picker.hour, picker.minute))
                    choosingTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { choosingTime = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ChooseBackup(
    choices: List<DriveBackupFile>,
    onChoose: (DriveBackupFile) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a backup") },
        text = {
            LazyColumn {
                items(choices, key = { it.id }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { onChoose(it) }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(momentLabel(Instant.parse(it.createdAt).toEpochMilli()), Modifier.weight(1f))
                        Label("${(it.size + 1023) / 1024} KB")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ConfirmRestore(data: LedgerData, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val dates = data.entries.map { it.date } + data.transfers.map { it.date }
    val latest = dates.maxOrNull()?.let { ", the latest from ${dayLabel(it)}" }.orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Replace everything?") },
        text = {
            Text(
                "This backup has ${data.accounts.size} accounts and ${dates.size} entries$latest. " +
                    "It will replace all the data in the app now. This can't be undone."
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Replace") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

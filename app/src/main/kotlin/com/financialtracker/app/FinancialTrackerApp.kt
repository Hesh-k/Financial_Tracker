package com.financialtracker.app

import android.app.Application
import androidx.work.Configuration
import com.financialtracker.app.backup.BackupSettings
import com.financialtracker.app.backup.DriveAuth
import com.financialtracker.app.backup.DriveBackup
import com.financialtracker.app.backup.Snapshots
import com.financialtracker.app.data.AppDatabase
import com.financialtracker.app.data.AppSettings

/** Holds the app's shared objects. Each is created on first use, to keep startup fast. */
class FinancialTrackerApp : Application(), Configuration.Provider {
    val database by lazy { AppDatabase.create(this) }
    val settings by lazy { AppSettings(this) }
    val backupSettings by lazy { BackupSettings(this) }
    val snapshots by lazy { Snapshots(this, database) }
    val driveAuth by lazy { DriveAuth(this) }
    val driveBackup by lazy { DriveBackup(driveAuth, snapshots, backupSettings) }

    override val workManagerConfiguration get() = Configuration.Builder().build()
}

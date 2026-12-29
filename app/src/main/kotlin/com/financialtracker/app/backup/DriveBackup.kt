package com.financialtracker.app.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.financialtracker.app.FinancialTrackerApp
import com.financialtracker.app.data.LedgerData
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How many backups stay in Drive. Older ones are removed after a new upload is confirmed. */
private const val KEEP = 30

private class ConsentRequired : Exception()

class DriveBackup(
    private val auth: DriveAuth,
    private val snapshots: Snapshots,
    private val settings: BackupSettings,
) {
    private val oneAtATime = Mutex()

    /** Uploads a backup and records the result. Returns null on success. */
    suspend fun run(): BackupError? = oneAtATime.withLock {
        try {
            val file = snapshots.create()
            try {
                val name = "finance-" + LocalDateTime.now().format(FILE_TIME) + ".db"
                withDrive { it.upload(file, name) }
            } finally {
                file.delete()
            }
            settings.recordSuccess(System.currentTimeMillis())
            removeOldBackups()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorFor(e).also { settings.recordFailure(it) }
        }
    }

    suspend fun list(): List<DriveBackupFile> = withDrive { it.backups() }

    suspend fun read(backup: DriveBackupFile): LedgerData {
        val bytes = withDrive { drive -> drive.download(backup.id) { it.readBytes() } }
        return snapshots.read(bytes.inputStream())
    }

    /** The backup itself already succeeded, so a failed clean-up just waits for the next run. */
    private suspend fun removeOldBackups() {
        try {
            withDrive { drive -> drive.backups().drop(KEEP).forEach { drive.delete(it.id) } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private suspend fun <T> withDrive(work: (DriveApi) -> T): T = withContext(Dispatchers.IO) {
        val token = token()
        try {
            work(DriveApi(token))
        } catch (e: DriveException) {
            if (e.status != 401) throw e
            // The cached token expired or was revoked. Get a new one and try once more.
            auth.forget(token)
            work(DriveApi(token()))
        }
    }

    private suspend fun token(): String = when (val access = auth.access()) {
        is DriveAccess.Granted -> access.token
        is DriveAccess.NeedsConsent -> throw ConsentRequired()
    }

    companion object {
        private val FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")

        fun errorFor(e: Exception): BackupError = when {
            e is ConsentRequired -> BackupError.RECONNECT
            e is DriveException && e.status == 401 -> BackupError.RECONNECT
            e is DriveException && e.reason == "storageQuotaExceeded" -> BackupError.DRIVE_FULL
            e is DriveException -> BackupError.OTHER
            e is ApiException && e.statusCode == CommonStatusCodes.NETWORK_ERROR -> BackupError.OFFLINE
            e is IOException -> BackupError.OFFLINE
            else -> BackupError.OTHER
        }
    }
}

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FinancialTrackerApp
        return when (app.driveBackup.run()) {
            null -> Result.success()
            BackupError.OFFLINE -> if (runAttemptCount < 3) Result.retry() else Result.failure()
            else -> Result.failure()
        }
    }

    companion object {
        private const val NAME = "drive-backup"

        /** Android decides the exact moment, so a backup can run somewhat later than the set time. */
        suspend fun schedule(context: Context, settings: BackupSettings) {
            val state = settings.state.first()
            val work = WorkManager.getInstance(context)
            if (!state.connected || state.frequency == Frequency.OFF) {
                work.cancelUniqueWork(NAME)
                return
            }
            val days = if (state.frequency == Frequency.WEEKLY) 7L else 1L
            val delay = delayUntilNext(ZonedDateTime.now(), state.frequency, state.time)
            val request = PeriodicWorkRequestBuilder<BackupWorker>(days, TimeUnit.DAYS)
                .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
        }
    }
}

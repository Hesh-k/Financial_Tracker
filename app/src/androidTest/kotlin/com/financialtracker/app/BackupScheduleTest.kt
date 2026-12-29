package com.financialtracker.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.financialtracker.app.backup.BackupWorker
import com.financialtracker.app.backup.Frequency
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupScheduleTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as FinancialTrackerApp
    private val settings = app.backupSettings

    private fun active() = WorkManager.getInstance(app).getWorkInfosForUniqueWork("drive-backup").get()
        .filter { it.state == WorkInfo.State.ENQUEUED }

    @After
    fun reset() = runBlocking {
        settings.setConnected(false)
        BackupWorker.schedule(app, settings)
    }

    @Test
    fun runsAtTheChosenTimeOnlyWhenConnected() = runBlocking {
        val time = LocalTime.of(6, 30)
        settings.setConnected(false)
        settings.setSchedule(Frequency.DAILY, time)
        BackupWorker.schedule(app, settings)
        assertEquals(0, active().size)

        settings.setConnected(true)
        BackupWorker.schedule(app, settings)
        val next = Instant.ofEpochMilli(active().single().nextScheduleTimeMillis).atZone(ZoneId.systemDefault())
        assertTrue("planned for $next", abs(next.toLocalTime().toSecondOfDay() - time.toSecondOfDay()) < 60)

        settings.setSchedule(Frequency.OFF, time)
        BackupWorker.schedule(app, settings)
        assertEquals(0, active().size)
    }
}

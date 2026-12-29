package com.financialtracker.app.backup

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.time.Duration
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class Frequency { OFF, DAILY, WEEKLY }

enum class BackupError { RECONNECT, OFFLINE, DRIVE_FULL, OTHER }

data class BackupState(
    val connected: Boolean = false,
    val frequency: Frequency = Frequency.DAILY,
    val time: LocalTime = LocalTime.of(21, 0),
    /** Epoch milliseconds of the last upload that was confirmed by Drive. */
    val lastSuccessAt: Long? = null,
    /** Why the most recent attempt failed, or null if it succeeded. */
    val lastError: BackupError? = null,
)

private val Context.dataStore by preferencesDataStore("backup")

class BackupSettings(private val context: Context) {
    val state: Flow<BackupState> = context.dataStore.data.map { stored ->
        val default = BackupState()
        BackupState(
            connected = stored[CONNECTED] ?: default.connected,
            frequency = stored[FREQUENCY]?.let(Frequency::valueOf) ?: default.frequency,
            time = stored[MINUTE_OF_DAY]?.let { LocalTime.of(it / 60, it % 60) } ?: default.time,
            lastSuccessAt = stored[LAST_SUCCESS_AT],
            lastError = stored[LAST_ERROR]?.let(BackupError::valueOf),
        )
    }

    suspend fun setConnected(connected: Boolean) = edit {
        it[CONNECTED] = connected
        it.remove(LAST_ERROR)
    }

    suspend fun setSchedule(frequency: Frequency, time: LocalTime) = edit {
        it[FREQUENCY] = frequency.name
        it[MINUTE_OF_DAY] = time.hour * 60 + time.minute
    }

    suspend fun recordSuccess(at: Long) = edit {
        it[LAST_SUCCESS_AT] = at
        it.remove(LAST_ERROR)
    }

    suspend fun recordFailure(error: BackupError) = edit { it[LAST_ERROR] = error.name }

    private suspend fun edit(change: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { change(it) }
    }

    private companion object {
        val CONNECTED = booleanPreferencesKey("connected")
        val FREQUENCY = stringPreferencesKey("frequency")
        val MINUTE_OF_DAY = intPreferencesKey("minute_of_day")
        val LAST_SUCCESS_AT = longPreferencesKey("last_success_at")
        val LAST_ERROR = stringPreferencesKey("last_error")
    }
}

/** Time until the next backup at [time]: today or tomorrow, or the next Sunday if weekly. */
fun delayUntilNext(now: ZonedDateTime, frequency: Frequency, time: LocalTime): Duration {
    val today = now.with(time)
    val next = when (frequency) {
        Frequency.WEEKLY -> {
            val sunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
            if (sunday.isAfter(now)) sunday else sunday.plusWeeks(1)
        }
        else -> if (today.isAfter(now)) today else today.plusDays(1)
    }
    return Duration.between(now, next)
}

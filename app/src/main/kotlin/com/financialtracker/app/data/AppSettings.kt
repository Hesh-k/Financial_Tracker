package com.financialtracker.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore("settings")

class AppSettings(private val context: Context) {
    /** The day a budgeting month starts, such as payday. */
    val monthStartDay: Flow<Int> = context.settingsStore.data.map { it[MONTH_START_DAY] ?: 1 }

    suspend fun setMonthStartDay(day: Int) {
        require(day in 1..31)
        context.settingsStore.edit { it[MONTH_START_DAY] = day }
    }

    private companion object {
        val MONTH_START_DAY = intPreferencesKey("month_start_day")
    }
}

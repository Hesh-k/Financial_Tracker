package com.financialtracker.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.financialtracker.app.FinancialTrackerApp
import com.financialtracker.app.data.EntryDao
import com.financialtracker.app.data.Totals
import java.time.YearMonth
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

class HomeViewModel(entries: EntryDao) : ViewModel() {
    /** Null until loaded. The month is read again each time the screen comes back. */
    val totals: StateFlow<Totals?> = flow {
        val month = YearMonth.now()
        emitAll(entries.observeTotals(month.atDay(1), month.atEndOfMonth()))
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FinancialTrackerApp
                HomeViewModel(app.database.entryDao())
            }
        }
    }
}

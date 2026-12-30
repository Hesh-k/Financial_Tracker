package com.financialtracker.app.ui

import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.financialtracker.app.FinancialTrackerApp
import com.financialtracker.app.data.Account
import com.financialtracker.app.data.AccountBalance
import com.financialtracker.app.data.AccountType
import com.financialtracker.app.data.ActivityFilter
import com.financialtracker.app.data.ActivityItem
import com.financialtracker.app.data.AppSettings
import com.financialtracker.app.data.Category
import com.financialtracker.app.data.CategorySpending
import com.financialtracker.app.data.CategoryType
import com.financialtracker.app.data.Entry
import com.financialtracker.app.data.LedgerDao
import com.financialtracker.app.data.Period
import com.financialtracker.app.data.Recurring
import com.financialtracker.app.data.RecurringItem
import com.financialtracker.app.data.Totals
import com.financialtracker.app.data.Transfer
import com.financialtracker.app.data.likePattern
import com.financialtracker.app.data.own
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeState(
    val period: Period,
    val accounts: List<AccountBalance>,
    val totals: Totals,
    val recent: List<ActivityItem>,
) {
    val totalMinor: Long get() = accounts.sumOf { it.balanceMinor }
}

data class SummaryState(
    val period: Period,
    val isCurrent: Boolean,
    val totals: Totals,
    val spending: List<CategorySpending>,
)

data class HistoryQuery(val text: String = "", val filter: ActivityFilter = ActivityFilter.ALL)

/** All reading and changing of money data. Every flow is null until its first load. */
@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModel(private val ledger: LedgerDao, private val settings: AppSettings) : ViewModel() {

    val accounts: StateFlow<List<AccountBalance>?> = ledger.observeAccounts().asState()
    val categories: StateFlow<List<Category>?> = ledger.observeCategories().asState()

    val recurring: StateFlow<List<RecurringItem>?> = ledger.observeRecurring().asState()
    val monthStartDay: StateFlow<Int?> = settings.monthStartDay.asState()

    /** Today is read again each time a screen comes back, so the month cannot go stale. */
    private val currentPeriod = settings.monthStartDay.map { Period.containing(LocalDate.now(), it) }

    val home: StateFlow<HomeState?> = currentPeriod.flatMapLatest { period ->
        combine(
            ledger.observeAccounts(),
            ledger.observeTotals(period.from, period.to),
            ledger.observeActivity(ActivityFilter.ALL, likePattern(""), RECENT),
        ) { accounts, totals, recent -> HomeState(period, accounts.own(), totals, recent) }
    }.asState()

    /** How many months back the summary is looking. */
    private val monthsBack = MutableStateFlow(0)

    val summary: StateFlow<SummaryState?> = combine(currentPeriod, monthsBack) { current, back ->
        current.plusMonths(-back.toLong()) to (back == 0)
    }.flatMapLatest { (period, isCurrent) ->
        val previous = period.plusMonths(-1)
        combine(
            ledger.observeTotals(period.from, period.to),
            ledger.observeSpending(period.from, period.to, previous.from, previous.to),
        ) { totals, spending -> SummaryState(period, isCurrent, totals, spending) }
    }.asState()

    fun showOlderSummary() = monthsBack.update { it + 1 }
    fun showNewerSummary() = monthsBack.update { maxOf(0, it - 1) }

    val historyQuery = MutableStateFlow(HistoryQuery())
    val history: StateFlow<List<ActivityItem>?> = historyQuery.flatMapLatest {
        ledger.observeActivity(it.filter, likePattern(it.text), limit = -1)
    }.asState()

    suspend fun entry(id: Long): Entry? = ledger.entry(id)
    suspend fun transfer(id: Long): Transfer? = ledger.transfer(id)
    suspend fun recurring(id: Long): Recurring? = ledger.recurring(id)
    suspend fun lastAccountId(type: CategoryType): Long? = ledger.lastAccountId(type)

    fun save(entry: Entry, onDone: () -> Unit = {}) = change(onDone) { ledger.save(entry) }
    fun save(transfer: Transfer, onDone: () -> Unit = {}) = change(onDone) { ledger.save(transfer) }
    fun save(category: Category, onDone: () -> Unit) = change(onDone) { ledger.save(category) }

    /** Saves it and, if it is due today, adds the first entry at once. */
    fun save(recurring: Recurring, onDone: () -> Unit) = change(onDone) {
        ledger.save(recurring)
        ledger.addDueEntries(LocalDate.now(), System.currentTimeMillis())
    }

    fun saveWithNewPerson(name: String, onDone: () -> Unit, transfer: (personId: Long) -> Transfer) =
        change(onDone) { ledger.saveWithNewPerson(name, transfer) }

    fun setMonthStartDay(day: Int) = change { settings.setMonthStartDay(day) }

    /** [onAdded] gets the number of recurring entries added, if there were any. */
    fun addDueEntries(onAdded: (Int) -> Unit) {
        viewModelScope.launch {
            val added = ledger.addDueEntries(LocalDate.now(), System.currentTimeMillis())
            if (added > 0) onAdded(added)
        }
    }

    fun delete(entry: Entry, onDone: () -> Unit) = change(onDone) { ledger.deleteEntry(entry.id) }
    fun delete(transfer: Transfer, onDone: () -> Unit) = change(onDone) { ledger.deleteTransfer(transfer.id) }

    fun deleteRecurring(id: Long, onDone: () -> Unit) = change(onDone) { ledger.deleteRecurring(id) }

    fun addBank(name: String, balanceMinor: Long, onDone: () -> Unit) = change(onDone) {
        ledger.insert(Account(name = name, type = AccountType.BANK, openingMinor = balanceMinor))
    }

    fun updateAccount(id: Long, name: String, balanceMinor: Long, onDone: () -> Unit) = change(onDone) {
        ledger.updateAccount(id, name, balanceMinor, LocalDate.now(), System.currentTimeMillis())
    }

    /** [onResult] gets false if the account is in use and so was kept. */
    fun deleteAccount(id: Long, onResult: (Boolean) -> Unit) =
        deleteIfUnused(onResult) { ledger.deleteAccount(id) }

    /** [onResult] gets false if the category is in use and so was kept. */
    fun deleteCategory(id: Long, onResult: (Boolean) -> Unit) =
        deleteIfUnused(onResult) { ledger.deleteCategory(id) }

    private fun deleteIfUnused(onResult: (Boolean) -> Unit, delete: suspend () -> Unit) {
        viewModelScope.launch {
            val deleted = try {
                delete()
                true
            } catch (_: SQLiteConstraintException) {
                false
            }
            onResult(deleted)
        }
    }

    private fun change(onDone: () -> Unit = {}, work: suspend () -> Unit) {
        viewModelScope.launch {
            work()
            onDone()
        }
    }

    private fun <T> Flow<T>.asState(): StateFlow<T?> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(), null)

    companion object {
        private const val RECENT = 5

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FinancialTrackerApp
                LedgerViewModel(app.database.ledger(), app.settings)
            }
        }
    }
}

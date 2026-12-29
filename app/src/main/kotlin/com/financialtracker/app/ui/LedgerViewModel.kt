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
import com.financialtracker.app.data.Category
import com.financialtracker.app.data.CategoryType
import com.financialtracker.app.data.Entry
import com.financialtracker.app.data.LedgerDao
import com.financialtracker.app.data.Totals
import com.financialtracker.app.data.Transfer
import com.financialtracker.app.data.likePattern
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeState(
    val month: YearMonth,
    val accounts: List<AccountBalance>,
    val totals: Totals,
    val recent: List<ActivityItem>,
) {
    val totalMinor: Long get() = accounts.sumOf { it.balanceMinor }
}

data class HistoryQuery(val text: String = "", val filter: ActivityFilter = ActivityFilter.ALL)

/** All reading and changing of money data. Every flow is null until its first load. */
@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModel(private val ledger: LedgerDao) : ViewModel() {

    val accounts: StateFlow<List<AccountBalance>?> = ledger.observeAccounts().asState()
    val categories: StateFlow<List<Category>?> = ledger.observeCategories().asState()

    /** The month is read again each time the screen comes back, so it cannot go stale. */
    val home: StateFlow<HomeState?> = flow {
        val month = YearMonth.now()
        emitAll(
            combine(
                ledger.observeAccounts(),
                ledger.observeTotals(month.atDay(1), month.atEndOfMonth()),
                ledger.observeActivity(ActivityFilter.ALL, likePattern(""), RECENT),
            ) { accounts, totals, recent -> HomeState(month, accounts, totals, recent) }
        )
    }.asState()

    val historyQuery = MutableStateFlow(HistoryQuery())
    val history: StateFlow<List<ActivityItem>?> = historyQuery.flatMapLatest {
        ledger.observeActivity(it.filter, likePattern(it.text), limit = -1)
    }.asState()

    suspend fun entry(id: Long): Entry? = ledger.entry(id)
    suspend fun transfer(id: Long): Transfer? = ledger.transfer(id)
    suspend fun lastAccountId(type: CategoryType): Long? = ledger.lastAccountId(type)

    fun save(entry: Entry, onDone: () -> Unit = {}) = change(onDone) { ledger.save(entry) }
    fun save(transfer: Transfer, onDone: () -> Unit = {}) = change(onDone) { ledger.save(transfer) }
    fun save(category: Category) = change { ledger.save(category) }
    fun delete(entry: Entry, onDone: () -> Unit) = change(onDone) { ledger.deleteEntry(entry.id) }
    fun delete(transfer: Transfer, onDone: () -> Unit) = change(onDone) { ledger.deleteTransfer(transfer.id) }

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
            initializer { LedgerViewModel((this[APPLICATION_KEY] as FinancialTrackerApp).database.ledger()) }
        }
    }
}

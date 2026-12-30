package com.financialtracker.app

import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.financialtracker.app.backup.InvalidBackupException
import com.financialtracker.app.backup.Snapshots
import com.financialtracker.app.data.Account
import com.financialtracker.app.data.AccountType
import com.financialtracker.app.data.ActivityFilter
import com.financialtracker.app.data.AppDatabase
import com.financialtracker.app.data.CategoryType
import com.financialtracker.app.data.CategorySpending
import com.financialtracker.app.data.Entry
import com.financialtracker.app.data.Period
import com.financialtracker.app.data.Recurring
import com.financialtracker.app.data.Totals
import com.financialtracker.app.data.Transfer
import com.financialtracker.app.data.likePattern
import com.financialtracker.app.data.own
import com.financialtracker.app.data.people
import java.io.InputStream
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Uses its own database file, never the app's. */
@RunWith(AndroidJUnit4::class)
class LedgerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "ledger-test.db"
    private lateinit var database: AppDatabase
    private val ledger get() = database.ledger()
    private val today = LocalDate.of(2026, 12, 29)
    private var clock = 0L

    @Before
    fun open() {
        context.deleteDatabase(name)
        database = AppDatabase.create(context, name)
    }

    @After
    fun close() {
        database.close()
        context.deleteDatabase(name)
    }

    private suspend fun category(type: CategoryType) = ledger.observeCategories().first().first { it.type == type }.id
    private suspend fun cash() = ledger.observeAccounts().first().single { it.type == AccountType.CASH }.id
    private suspend fun bank(opening: Long) =
        ledger.insert(Account(name = "BOC", type = AccountType.BANK, openingMinor = opening))

    private suspend fun add(type: CategoryType, account: Long, amount: Long, date: LocalDate = today, note: String = "") =
        ledger.save(Entry(0, amount, category(type), account, date, note, clock++))

    private suspend fun totals() = ledger.observeTotals(today.withDayOfMonth(1), today.withDayOfMonth(31)).first()
    private suspend fun search(text: String, filter: ActivityFilter = ActivityFilter.ALL) =
        ledger.observeActivity(filter, likePattern(text), -1).first()

    @Test
    fun balancesFollowCreditsDebitsAndTransfers() = runBlocking {
        val cash = cash()
        val bank = bank(opening = 100_000)
        add(CategoryType.INCOME, bank, 50_000)
        add(CategoryType.EXPENSE, cash, 2_500)
        ledger.save(Transfer(0, 10_000, bank, cash, today, "ATM", clock++))

        assertEquals(140_000L, ledger.balance(bank))
        assertEquals(7_500L, ledger.balance(cash))
        assertEquals("a transfer is not income or spending", Totals(50_000, 2_500), totals())
    }

    @Test
    fun totalsCoverWholeMonthOnly() = runBlocking {
        val cash = cash()
        add(CategoryType.EXPENSE, cash, 1, LocalDate.of(2026, 11, 30))
        add(CategoryType.EXPENSE, cash, 10, LocalDate.of(2026, 12, 1))
        add(CategoryType.EXPENSE, cash, 100, LocalDate.of(2026, 12, 31))
        add(CategoryType.EXPENSE, cash, 1_000, LocalDate.of(2027, 1, 1))
        assertEquals(Totals(0, 110), totals())
    }

    @Test
    fun firstBalanceIsNotCountedAsIncome() = runBlocking {
        val cash = cash()
        ledger.updateAccount(cash, "Cash", 5_000, today, clock++)
        assertEquals(5_000L, ledger.balance(cash))
        assertEquals(Totals(0, 0), totals())
    }

    @Test
    fun laterCorrectionsAreRecorded() = runBlocking {
        val bank = bank(opening = 10_000)
        add(CategoryType.EXPENSE, bank, 1_000)
        ledger.updateAccount(bank, "BOC Savings", 8_500, today, clock++)

        assertEquals(8_500L, ledger.balance(bank))
        val newest = search("").first()
        assertEquals(500L, newest.amountMinor)
        assertEquals(true, newest.isCorrection)
        assertEquals("BOC Savings", newest.accountName)
    }

    @Test
    fun usedAccountsAndCategoriesCannotBeDeleted() = runBlocking {
        val bank = bank(opening = 0)
        add(CategoryType.EXPENSE, bank, 1_000)
        assertThrows(SQLiteConstraintException::class.java) { runBlocking { ledger.deleteAccount(bank) } }
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { ledger.deleteCategory(category(CategoryType.EXPENSE)) }
        }
        assertEquals(-1_000L, ledger.balance(bank))
    }

    @Test
    fun undoPutsBackTheSameEntry() = runBlocking {
        add(CategoryType.EXPENSE, cash(), 1_000, note = "Lunch")
        val entry = ledger.allEntries().single()
        ledger.deleteEntry(entry.id)
        assertEquals(0, ledger.allEntries().size)
        ledger.save(entry)
        assertEquals(listOf(entry), ledger.allEntries())
    }

    @Test
    fun historySearchesAndFilters() = runBlocking {
        val bank = bank(opening = 0)
        add(CategoryType.EXPENSE, cash(), 100, today.minusDays(1), "50% off")
        add(CategoryType.INCOME, bank, 200)
        ledger.save(Transfer(0, 300, bank, cash(), today, "", clock++))

        assertEquals(listOf(300L, 200L, 100L), search("").map { it.amountMinor })
        assertEquals("% is an ordinary character", listOf(100L), search("0% o").map { it.amountMinor })
        assertEquals(0, search("5_%").size)
        assertEquals(listOf(300L, 200L), search("boc").map { it.amountMinor })
        assertEquals(listOf(300L), search("", ActivityFilter.TRANSFER).map { it.amountMinor })
        assertEquals(listOf(100L), search("", ActivityFilter.EXPENSE).map { it.amountMinor })
    }

    @Test
    fun remembersTheLastAccountForEachDirection() = runBlocking {
        val bank = bank(opening = 0)
        assertEquals(null, ledger.lastAccountId(CategoryType.EXPENSE))
        add(CategoryType.EXPENSE, bank, 100)
        add(CategoryType.INCOME, cash(), 100)
        assertEquals(bank, ledger.lastAccountId(CategoryType.EXPENSE))
    }

    @Test
    fun lendingIsNotSpending() = runBlocking {
        val cash = cash()
        ledger.updateAccount(cash, "Cash", 10_000, today, clock++)
        ledger.saveWithNewPerson("Nimal") { Transfer(0, 3_000, cash, it, today, "", clock++) }
        val nimal = ledger.observeAccounts().first().people().single()
        assertEquals("they owe the money", 3_000L, nimal.balanceMinor)
        ledger.save(Transfer(0, 1_000, nimal.id, cash, today, "", clock++))

        assertEquals(8_000L, ledger.observeAccounts().first().own().sumOf { it.balanceMinor })
        assertEquals(2_000L, ledger.balance(nimal.id))
        assertEquals(Totals(0, 0), totals())
        val (got, gave) = search("nimal")
        assertEquals(listOf(true, false, false, true), listOf(got.fromPerson, got.toPerson, gave.fromPerson, gave.toPerson))
    }

    @Test
    fun recurringEntriesCatchUpOnce() = runBlocking {
        val start = LocalDate.of(2026, 10, 31)
        ledger.save(Recurring(0, 500, category(CategoryType.EXPENSE), cash(), 31, "Rent", start))
        assertEquals(0, ledger.addDueEntries(start.minusDays(1), clock++))
        assertEquals(2, ledger.addDueEntries(today, clock++))
        assertEquals(0, ledger.addDueEntries(today, clock++))
        assertEquals(listOf(start, LocalDate.of(2026, 11, 30)), ledger.allEntries().map { it.date })
        assertEquals("a short month does not move the day", LocalDate.of(2026, 12, 31), ledger.allRecurring().single().nextDate)
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { ledger.deleteCategory(category(CategoryType.EXPENSE)) }
        }
        Unit
    }

    @Test
    fun spendingIsGroupedWithBudgets() = runBlocking {
        val food = ledger.observeCategories().first().first { it.type == CategoryType.EXPENSE }
        ledger.save(food.copy(budgetMinor = 5_000))
        add(CategoryType.EXPENSE, cash(), 700)
        add(CategoryType.EXPENSE, cash(), 300, today.withDayOfMonth(1))
        add(CategoryType.EXPENSE, cash(), 250, LocalDate.of(2026, 11, 30))
        add(CategoryType.EXPENSE, cash(), 999, LocalDate.of(2026, 10, 31))
        add(CategoryType.INCOME, cash(), 9_999)

        val month = Period.containing(today, 1)
        val previous = month.plusMonths(-1)
        val spending = ledger.observeSpending(month.from, month.to, previous.from, previous.to).first()
        assertEquals(CategorySpending(food.id, food.name, 5_000, 1_000, 250), spending.first())
        assertEquals(1_000L, spending.sumOf { it.spentMinor })
    }

    @Test
    fun backupRestoresEverything() = runBlocking {
        val snapshots = Snapshots(context, database)
        val bank = bank(opening = 7_000)
        add(CategoryType.EXPENSE, bank, 1_234, note = "රු. lunch")
        ledger.save(Transfer(0, 300, bank, cash(), today, "", clock++))
        ledger.save(Recurring(0, 500, category(CategoryType.EXPENSE), bank, 25, "Rent", today.plusDays(20)))
        val original = ledger.readAll()

        val file = snapshots.create()
        add(CategoryType.EXPENSE, bank, 999)
        val restored = file.inputStream().use { snapshots.read(it) }
        assertEquals(original, restored)

        snapshots.restore(restored)
        assertEquals(original, ledger.readAll())
        assertEquals(7_000L - 1_234 - 300, ledger.balance(bank))
        file.delete()
        Unit
    }

    @Test
    fun damagedBackupsAreRefusedAndChangeNothing() = runBlocking {
        val snapshots = Snapshots(context, database)
        repeat(200) { add(CategoryType.EXPENSE, cash(), 1_000L + it, note = "Entry number $it") }
        val before = ledger.readAll()
        val file = snapshots.create()
        val good = file.readBytes()
        file.delete()

        fun refuse(what: String, input: InputStream) {
            assertThrows(what, InvalidBackupException::class.java) { runBlocking { snapshots.read(input) } }
        }
        refuse("empty", ByteArray(0).inputStream())
        refuse("not a database", "hello".repeat(1_000).byteInputStream())
        refuse("cut short", good.copyOf(good.size / 2).inputStream())
        refuse("overwritten", good.copyOf().apply { fill(0x55, size / 3, size / 2) }.inputStream())
        refuse("newer version", good.copyOf().apply { this[63] = 99 }.inputStream())
        assertEquals(before, ledger.readAll())
    }
}

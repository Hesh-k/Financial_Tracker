package com.financialtracker.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RewriteQueriesToDropUnusedColumns
import androidx.room.Transaction
import androidx.room.Upsert
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow

private const val BALANCE = """
    a.opening_minor
    + COALESCE((SELECT SUM(CASE c.type WHEN 'INCOME' THEN e.amount_minor ELSE -e.amount_minor END)
        FROM entry e JOIN category c ON c.id = e.category_id WHERE e.account_id = a.id), 0)
    + COALESCE((SELECT SUM(t.amount_minor) FROM `transfer` t WHERE t.to_account_id = a.id), 0)
    - COALESCE((SELECT SUM(t.amount_minor) FROM `transfer` t WHERE t.from_account_id = a.id), 0)
"""

@Dao
interface LedgerDao {

    // Reading

    @Query("SELECT a.id, a.name, a.type, $BALANCE AS balanceMinor FROM account a ORDER BY a.type != 'CASH', a.id")
    fun observeAccounts(): Flow<List<AccountBalance>>

    @Query("SELECT * FROM category WHERE is_correction = 0 ORDER BY id")
    fun observeCategories(): Flow<List<Category>>

    /** Totals between two dates, both inclusive. */
    @Query(
        """
        SELECT
            COALESCE(SUM(CASE WHEN c.type = 'INCOME' THEN e.amount_minor END), 0) AS incomeMinor,
            COALESCE(SUM(CASE WHEN c.type = 'EXPENSE' THEN e.amount_minor END), 0) AS spentMinor
        FROM entry e JOIN category c ON c.id = e.category_id
        WHERE e.date BETWEEN :from AND :to
        """
    )
    fun observeTotals(from: LocalDate, to: LocalDate): Flow<Totals>

    /** Every debit category, with the most spent first. All dates are inclusive. */
    @Query(
        """
        SELECT c.id AS id, c.name AS name, c.budget_minor AS budgetMinor,
            COALESCE(SUM(CASE WHEN e.date BETWEEN :from AND :to THEN e.amount_minor END), 0) AS spentMinor,
            COALESCE(SUM(CASE WHEN e.date BETWEEN :previousFrom AND :previousTo THEN e.amount_minor END), 0)
                AS previousMinor
        FROM category c LEFT JOIN entry e ON e.category_id = c.id AND e.date BETWEEN :previousFrom AND :to
        WHERE c.type = 'EXPENSE'
        GROUP BY c.id
        ORDER BY spentMinor DESC, c.id
        """
    )
    fun observeSpending(
        from: LocalDate,
        to: LocalDate,
        previousFrom: LocalDate,
        previousTo: LocalDate,
    ): Flow<List<CategorySpending>>

    @Query(
        """
        SELECT r.id AS id, r.amount_minor AS amountMinor, c.name AS categoryName, c.type AS type,
            a.name AS accountName, r.note AS note, r.next_date AS nextDate
        FROM recurring r
            JOIN category c ON c.id = r.category_id
            JOIN account a ON a.id = r.account_id
        ORDER BY r.next_date, r.id
        """
    )
    fun observeRecurring(): Flow<List<RecurringItem>>

    /** Newest first. [pattern] is a LIKE pattern from [likePattern]; a negative [limit] means all. */
    @Query(
        """
        SELECT 0 AS isTransfer, e.id AS id, e.amount_minor AS amountMinor, e.date AS date,
            e.note AS note, c.name AS categoryName, c.type AS type,
            c.is_correction AS isCorrection, a.name AS accountName, NULL AS toAccountName,
            0 AS fromPerson, 0 AS toPerson, e.created_at AS createdAt
        FROM entry e
            JOIN category c ON c.id = e.category_id
            JOIN account a ON a.id = e.account_id
        WHERE (:filter = 'ALL' OR :filter = c.type)
            AND (e.note LIKE :pattern ESCAPE '\' OR c.name LIKE :pattern ESCAPE '\'
                OR a.name LIKE :pattern ESCAPE '\')
        UNION ALL
        SELECT 1, t.id, t.amount_minor, t.date, t.note, NULL, NULL, 0, f.name, d.name,
            f.type = 'PERSON', d.type = 'PERSON', t.created_at
        FROM `transfer` t
            JOIN account f ON f.id = t.from_account_id
            JOIN account d ON d.id = t.to_account_id
        WHERE :filter IN ('ALL', 'TRANSFER')
            AND (t.note LIKE :pattern ESCAPE '\' OR f.name LIKE :pattern ESCAPE '\'
                OR d.name LIKE :pattern ESCAPE '\')
        ORDER BY date DESC, createdAt DESC, id DESC
        LIMIT :limit
        """
    )
    @RewriteQueriesToDropUnusedColumns
    fun observeActivity(filter: ActivityFilter, pattern: String, limit: Int): Flow<List<ActivityItem>>

    @Query("SELECT * FROM entry WHERE id = :id")
    suspend fun entry(id: Long): Entry?

    @Query("SELECT * FROM `transfer` WHERE id = :id")
    suspend fun transfer(id: Long): Transfer?

    @Query("SELECT * FROM recurring WHERE id = :id")
    suspend fun recurring(id: Long): Recurring?

    /** The account used last time for this kind of entry, so it can be preselected. */
    @Query(
        """
        SELECT e.account_id FROM entry e JOIN category c ON c.id = e.category_id
        WHERE c.type = :type AND c.is_correction = 0
        ORDER BY e.created_at DESC, e.id DESC LIMIT 1
        """
    )
    suspend fun lastAccountId(type: CategoryType): Long?

    // Writing

    @Upsert
    suspend fun save(entry: Entry)

    @Upsert
    suspend fun save(transfer: Transfer)

    @Upsert
    suspend fun save(category: Category)

    @Upsert
    suspend fun save(recurring: Recurring)

    /** Adds a new person and the money given to or received from them, together. */
    @Transaction
    suspend fun saveWithNewPerson(name: String, transfer: (personId: Long) -> Transfer) {
        save(transfer(insert(Account(name = name, type = AccountType.PERSON))))
    }

    /** Adds every recurring entry that has come due, including any missed months. Returns how many. */
    @Transaction
    suspend fun addDueEntries(today: LocalDate, now: Long): Int {
        var added = 0
        for (recurring in dueRecurring(today)) {
            var date = recurring.nextDate
            while (date <= today) {
                save(
                    Entry(
                        amountMinor = recurring.amountMinor,
                        categoryId = recurring.categoryId,
                        accountId = recurring.accountId,
                        date = date,
                        note = recurring.note,
                        createdAt = now,
                    )
                )
                added++
                date = YearMonth.from(date).plusMonths(1).dayOrLast(recurring.dayOfMonth)
            }
            save(recurring.copy(nextDate = date))
        }
        return added
    }

    @Query("SELECT * FROM recurring WHERE next_date <= :today ORDER BY next_date, id")
    suspend fun dueRecurring(today: LocalDate): List<Recurring>

    @Query("DELETE FROM recurring WHERE id = :id")
    suspend fun deleteRecurring(id: Long)

    @Query("DELETE FROM entry WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Query("DELETE FROM `transfer` WHERE id = :id")
    suspend fun deleteTransfer(id: Long)

    /** Throws SQLiteConstraintException if entries or recurring entries use the category. */
    @Query("DELETE FROM category WHERE id = :id AND is_correction = 0")
    suspend fun deleteCategory(id: Long)

    /** Throws SQLiteConstraintException if the account is in use. Cash always stays. */
    @Query("DELETE FROM account WHERE id = :id AND type != 'CASH'")
    suspend fun deleteAccount(id: Long)

    @Insert
    suspend fun insert(account: Account): Long

    /**
     * Renames the account and makes its balance match [actualMinor]. An unused account gets a new
     * opening amount. Otherwise the difference is recorded as a correction, so the history always
     * explains the balance.
     */
    @Transaction
    suspend fun updateAccount(id: Long, name: String, actualMinor: Long, date: LocalDate, now: Long) {
        rename(id, name)
        val difference = actualMinor - balance(id)
        if (difference == 0L) return
        if (hasActivity(id)) {
            val type = if (difference > 0) CategoryType.INCOME else CategoryType.EXPENSE
            save(
                Entry(
                    amountMinor = abs(difference),
                    categoryId = correctionCategoryId(type),
                    accountId = id,
                    date = date,
                    createdAt = now,
                )
            )
        } else {
            addToOpening(id, difference)
        }
    }

    @Query("SELECT $BALANCE FROM account a WHERE a.id = :id")
    suspend fun balance(id: Long): Long

    @Query(
        """
        SELECT EXISTS(SELECT 1 FROM entry WHERE account_id = :id)
            OR EXISTS(SELECT 1 FROM `transfer` WHERE :id IN (from_account_id, to_account_id))
        """
    )
    suspend fun hasActivity(id: Long): Boolean

    @Query("UPDATE account SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE account SET opening_minor = opening_minor + :difference WHERE id = :id")
    suspend fun addToOpening(id: Long, difference: Long)

    @Query("SELECT id FROM category WHERE is_correction = 1 AND type = :type")
    suspend fun correctionCategoryId(type: CategoryType): Long

    // Backup

    @Transaction
    suspend fun readAll(): LedgerData =
        LedgerData(allAccounts(), allCategories(), allEntries(), allTransfers(), allRecurring())

    /** Replaces everything in one transaction: it either all succeeds or nothing changes. */
    @Transaction
    suspend fun replaceAll(data: LedgerData) {
        clearRecurring()
        clearTransfers()
        clearEntries()
        clearCategories()
        clearAccounts()
        insertAccounts(data.accounts)
        insertCategories(data.categories)
        insertEntries(data.entries)
        insertTransfers(data.transfers)
        insertRecurring(data.recurring)
    }

    @Query("SELECT * FROM account ORDER BY id") suspend fun allAccounts(): List<Account>
    @Query("SELECT * FROM category ORDER BY id") suspend fun allCategories(): List<Category>
    @Query("SELECT * FROM entry ORDER BY id") suspend fun allEntries(): List<Entry>
    @Query("SELECT * FROM `transfer` ORDER BY id") suspend fun allTransfers(): List<Transfer>
    @Query("SELECT * FROM recurring ORDER BY id") suspend fun allRecurring(): List<Recurring>

    @Insert suspend fun insertAccounts(rows: List<Account>)
    @Insert suspend fun insertCategories(rows: List<Category>)
    @Insert suspend fun insertEntries(rows: List<Entry>)
    @Insert suspend fun insertTransfers(rows: List<Transfer>)
    @Insert suspend fun insertRecurring(rows: List<Recurring>)

    @Query("DELETE FROM account") suspend fun clearAccounts()
    @Query("DELETE FROM category") suspend fun clearCategories()
    @Query("DELETE FROM entry") suspend fun clearEntries()
    @Query("DELETE FROM `transfer`") suspend fun clearTransfers()
    @Query("DELETE FROM recurring") suspend fun clearRecurring()
}

data class LedgerData(
    val accounts: List<Account>,
    val categories: List<Category>,
    val entries: List<Entry>,
    val transfers: List<Transfer>,
    val recurring: List<Recurring>,
)

/** Matches [text] anywhere, treating %, _ and \ as ordinary characters. */
fun likePattern(text: String): String =
    "%" + text.trim().replace(Regex("""[\\%_]""")) { "\\" + it.value } + "%"

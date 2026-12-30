package com.financialtracker.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/**
 * A PERSON is someone money was lent to or borrowed from. Lending is a transfer to them, so it is
 * never counted as spending. A positive balance is what they owe the user.
 */
enum class AccountType { CASH, BANK, PERSON }

/** INCOME is shown as "Credit" and EXPENSE as "Debit". */
enum class CategoryType { INCOME, EXPENSE }

/** A place money is kept. Its balance is never stored: it is the opening amount plus all activity. */
@Entity(tableName = "account")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: AccountType,
    @ColumnInfo(name = "opening_minor") val openingMinor: Long = 0,
)

@Entity(tableName = "category")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: CategoryType,
    /** The two built-in categories used when a balance is corrected. Not offered in pickers. */
    @ColumnInfo(name = "is_correction", defaultValue = "0") val isCorrection: Boolean = false,
    /** Monthly spending limit, or null for none. */
    @ColumnInfo(name = "budget_minor") val budgetMinor: Long? = null,
)

/** One credit or debit. Its direction comes from the category; the amount is always positive. */
@Entity(
    tableName = "entry",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = Account::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("date"), Index("category_id"), Index("account_id")],
)
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "account_id") val accountId: Long,
    val date: LocalDate,
    val note: String = "",
    /** Epoch milliseconds, used only to order activity within a day. */
    @ColumnInfo(name = "created_at") val createdAt: Long,
) {
    init {
        require(amountMinor > 0) { "amountMinor must be positive" }
    }
}

/** Money moved between two accounts. It is neither income nor spending. */
@Entity(
    tableName = "transfer",
    foreignKeys = [
        ForeignKey(
            entity = Account::class,
            parentColumns = ["id"],
            childColumns = ["from_account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = Account::class,
            parentColumns = ["id"],
            childColumns = ["to_account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("date"), Index("from_account_id"), Index("to_account_id")],
)
data class Transfer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "from_account_id") val fromAccountId: Long,
    @ColumnInfo(name = "to_account_id") val toAccountId: Long,
    val date: LocalDate,
    val note: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
) {
    init {
        require(amountMinor > 0) { "amountMinor must be positive" }
        require(fromAccountId != toAccountId) { "a transfer needs two different accounts" }
    }
}

/** A credit or debit that is added by itself every month. */
@Entity(
    tableName = "recurring",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = Account::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("category_id"), Index("account_id")],
)
data class Recurring(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    @ColumnInfo(name = "account_id") val accountId: Long,
    /** In shorter months the last day is used instead. */
    @ColumnInfo(name = "day_of_month") val dayOfMonth: Int,
    val note: String = "",
    /** The first date that has not been added yet. */
    @ColumnInfo(name = "next_date") val nextDate: LocalDate,
) {
    init {
        require(amountMinor > 0) { "amountMinor must be positive" }
        require(dayOfMonth in 1..31) { "dayOfMonth must be a day" }
    }
}

data class RecurringItem(
    val id: Long,
    val amountMinor: Long,
    val categoryName: String,
    val type: CategoryType,
    val accountName: String,
    val note: String,
    val nextDate: LocalDate,
)

/** What was spent in one category, in a period and in the one before it. */
data class CategorySpending(
    val id: Long,
    val name: String,
    val budgetMinor: Long?,
    val spentMinor: Long,
    val previousMinor: Long,
)

data class AccountBalance(
    val id: Long,
    val name: String,
    val type: AccountType,
    val balanceMinor: Long,
)

/** Cash and banks: the user's own money. */
fun List<AccountBalance>.own() = filter { it.type != AccountType.PERSON }
fun List<AccountBalance>.people() = filter { it.type == AccountType.PERSON }

data class Totals(val incomeMinor: Long, val spentMinor: Long)

/** One row of history: an entry or a transfer. */
data class ActivityItem(
    val isTransfer: Boolean,
    val id: Long,
    val amountMinor: Long,
    val date: LocalDate,
    val note: String,
    val categoryName: String?,
    val type: CategoryType?,
    val isCorrection: Boolean,
    val accountName: String,
    val toAccountName: String?,
    val fromPerson: Boolean,
    val toPerson: Boolean,
)

enum class ActivityFilter { ALL, INCOME, EXPENSE, TRANSFER }

package com.financialtracker.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

enum class AccountType { CASH, BANK }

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

data class AccountBalance(
    val id: Long,
    val name: String,
    val type: AccountType,
    val balanceMinor: Long,
)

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
)

enum class ActivityFilter { ALL, INCOME, EXPENSE, TRANSFER }

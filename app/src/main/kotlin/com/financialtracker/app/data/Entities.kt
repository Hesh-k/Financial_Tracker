package com.financialtracker.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

enum class CategoryType { INCOME, EXPENSE }

@Entity(tableName = "category")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: CategoryType,
)

/** One income or expense. Its direction comes from the category; the amount is always positive. */
@Entity(
    tableName = "entry",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("date"), Index("category_id")],
)
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "amount_minor") val amountMinor: Long,
    @ColumnInfo(name = "category_id") val categoryId: Long,
    val date: LocalDate,
    val note: String = "",
) {
    init {
        require(amountMinor > 0) { "amountMinor must be positive" }
    }
}

data class Totals(val incomeMinor: Long, val spentMinor: Long) {
    val balanceMinor: Long get() = incomeMinor - spentMinor
}

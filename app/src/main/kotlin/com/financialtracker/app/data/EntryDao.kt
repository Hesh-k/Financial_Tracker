package com.financialtracker.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {
    @Insert
    suspend fun insert(entry: Entry): Long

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
}

package com.financialtracker.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate

@Database(entities = [Category::class, Entry::class], version = 1)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun entryDao(): EntryDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "finance.db")
                .addCallback(SeedCategories)
                .build()
    }
}

class Converters {
    @TypeConverter
    fun toEpochDay(date: LocalDate): Long = date.toEpochDay()

    @TypeConverter
    fun fromEpochDay(day: Long): LocalDate = LocalDate.ofEpochDay(day)
}

private object SeedCategories : RoomDatabase.Callback() {
    private val expense =
        listOf("Food", "Transport", "Bills", "Shopping", "Health", "Leisure", "Other")
    private val income = listOf("Salary", "Other income")

    override fun onCreate(db: SupportSQLiteDatabase) {
        expense.forEach { db.insertCategory(it, CategoryType.EXPENSE) }
        income.forEach { db.insertCategory(it, CategoryType.INCOME) }
    }

    private fun SupportSQLiteDatabase.insertCategory(name: String, type: CategoryType) =
        execSQL("INSERT INTO category (name, type) VALUES (?, ?)", arrayOf(name, type.name))
}

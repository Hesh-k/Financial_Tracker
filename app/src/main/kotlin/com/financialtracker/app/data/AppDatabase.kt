package com.financialtracker.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate

@Database(
    entities = [Account::class, Category::class, Entry::class, Transfer::class, Recurring::class],
    version = AppDatabase.VERSION,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ledger(): LedgerDao

    companion object {
        const val VERSION = 3

        fun create(context: Context, name: String = "finance.db"): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .addCallback(SeedData)
                .build()
    }
}

class Converters {
    @TypeConverter
    fun toEpochDay(date: LocalDate): Long = date.toEpochDay()

    @TypeConverter
    fun fromEpochDay(day: Long): LocalDate = LocalDate.ofEpochDay(day)
}

private object SeedData : RoomDatabase.Callback() {
    private val expense =
        listOf("Food", "Transport", "Bills", "Shopping", "Health", "Leisure", "Other")
    private val income = listOf("Salary", "Other income")

    override fun onCreate(db: SupportSQLiteDatabase) {
        val insert = "INSERT INTO category (name, type) VALUES (?, ?)"
        expense.forEach { db.execSQL(insert, arrayOf(it, CategoryType.EXPENSE.name)) }
        income.forEach { db.execSQL(insert, arrayOf(it, CategoryType.INCOME.name)) }
        db.seedCashAndCorrections()
    }
}

private fun SupportSQLiteDatabase.seedCashAndCorrections() {
    execSQL("INSERT INTO account (id, name, type, opening_minor) VALUES (1, 'Cash', 'CASH', 0)")
    execSQL(
        "INSERT INTO category (name, type, is_correction) VALUES " +
            "('Balance correction', 'INCOME', 1), ('Balance correction', 'EXPENSE', 1)"
    )
}

/** Adds accounts and transfers. Entries recorded before accounts existed become cash. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE `account` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `type` TEXT NOT NULL, `opening_minor` INTEGER NOT NULL)"
        )
        db.execSQL("ALTER TABLE `category` ADD COLUMN `is_correction` INTEGER NOT NULL DEFAULT 0")
        db.seedCashAndCorrections()

        db.execSQL(
            "CREATE TABLE `entry_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`amount_minor` INTEGER NOT NULL, `category_id` INTEGER NOT NULL, " +
                "`account_id` INTEGER NOT NULL, `date` INTEGER NOT NULL, `note` TEXT NOT NULL, " +
                "`created_at` INTEGER NOT NULL, " +
                "FOREIGN KEY(`category_id`) REFERENCES `category`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`account_id`) REFERENCES `account`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT )"
        )
        db.execSQL(
            "INSERT INTO `entry_new` (id, amount_minor, category_id, account_id, date, note, created_at) " +
                "SELECT id, amount_minor, category_id, 1, date, note, 0 FROM `entry`"
        )
        db.execSQL("DROP TABLE `entry`")
        db.execSQL("ALTER TABLE `entry_new` RENAME TO `entry`")
        db.execSQL("CREATE INDEX `index_entry_date` ON `entry` (`date`)")
        db.execSQL("CREATE INDEX `index_entry_category_id` ON `entry` (`category_id`)")
        db.execSQL("CREATE INDEX `index_entry_account_id` ON `entry` (`account_id`)")

        db.execSQL(
            "CREATE TABLE `transfer` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`amount_minor` INTEGER NOT NULL, `from_account_id` INTEGER NOT NULL, " +
                "`to_account_id` INTEGER NOT NULL, `date` INTEGER NOT NULL, `note` TEXT NOT NULL, " +
                "`created_at` INTEGER NOT NULL, " +
                "FOREIGN KEY(`from_account_id`) REFERENCES `account`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`to_account_id`) REFERENCES `account`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT )"
        )
        db.execSQL("CREATE INDEX `index_transfer_date` ON `transfer` (`date`)")
        db.execSQL("CREATE INDEX `index_transfer_from_account_id` ON `transfer` (`from_account_id`)")
        db.execSQL("CREATE INDEX `index_transfer_to_account_id` ON `transfer` (`to_account_id`)")
    }
}

/** Adds budgets and recurring entries. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `category` ADD COLUMN `budget_minor` INTEGER")
        db.execSQL(
            "CREATE TABLE `recurring` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`amount_minor` INTEGER NOT NULL, `category_id` INTEGER NOT NULL, " +
                "`account_id` INTEGER NOT NULL, `day_of_month` INTEGER NOT NULL, " +
                "`note` TEXT NOT NULL, `next_date` INTEGER NOT NULL, " +
                "FOREIGN KEY(`category_id`) REFERENCES `category`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`account_id`) REFERENCES `account`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT )"
        )
        db.execSQL("CREATE INDEX `index_recurring_category_id` ON `recurring` (`category_id`)")
        db.execSQL("CREATE INDEX `index_recurring_account_id` ON `recurring` (`account_id`)")
    }
}

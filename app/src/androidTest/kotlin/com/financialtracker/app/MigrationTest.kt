package com.financialtracker.app

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.financialtracker.app.data.AppDatabase
import com.financialtracker.app.data.MIGRATION_1_2
import com.financialtracker.app.data.MIGRATION_2_3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun version1EntriesBecomeCash() {
        helper.createDatabase("migration-test.db", 1).use {
            it.execSQL("INSERT INTO category (id, name, type) VALUES (1, 'Food', 'EXPENSE')")
            it.execSQL("INSERT INTO entry (id, amount_minor, category_id, date, note) VALUES (7, 1234, 1, 20000, 'Tea')")
        }
        // Also checks that the result matches the schema Room expects.
        helper.runMigrationsAndValidate("migration-test.db", 3, true, MIGRATION_1_2, MIGRATION_2_3).use { db ->
            db.query(
                "SELECT e.id, e.amount_minor, e.date, e.note, a.name FROM entry e JOIN account a ON a.id = e.account_id"
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals(listOf("7", "1234", "20000", "Tea", "Cash"), List(5, it::getString))
                assertEquals(1, it.count)
            }
            db.query("SELECT COUNT(*) FROM category WHERE is_correction = 1").use {
                it.moveToFirst()
                assertEquals(2, it.getInt(0))
            }
        }
    }

    @Test
    fun version2KeepsItsData() {
        helper.createDatabase("migration-test.db", 2).use {
            it.execSQL("INSERT INTO account (id, name, type, opening_minor) VALUES (1, 'Cash', 'CASH', 500)")
            it.execSQL("INSERT INTO category (id, name, type) VALUES (1, 'Food', 'EXPENSE')")
            it.execSQL(
                "INSERT INTO entry (id, amount_minor, category_id, account_id, date, note, created_at) " +
                    "VALUES (7, 1234, 1, 1, 20000, 'Tea', 5)"
            )
        }
        helper.runMigrationsAndValidate("migration-test.db", 3, true, MIGRATION_2_3).use { db ->
            db.query(
                "SELECT e.amount_minor, c.name, c.budget_minor, a.opening_minor FROM entry e " +
                    "JOIN category c ON c.id = e.category_id JOIN account a ON a.id = e.account_id"
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals(listOf("1234", "Food", null, "500"), List(4, it::getString))
            }
        }
    }
}

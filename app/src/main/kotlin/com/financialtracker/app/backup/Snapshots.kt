package com.financialtracker.app.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import com.financialtracker.app.data.AppDatabase
import com.financialtracker.app.data.LedgerData
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InvalidBackupException(cause: Throwable? = null) : Exception("Not a usable backup file", cause)

/** Makes backup files from the live database, and reads them back. */
class Snapshots(private val context: Context, private val database: AppDatabase) {

    /** A complete, consistent copy, including data not yet merged from the write-ahead log. */
    suspend fun create(): File = withContext(Dispatchers.IO) {
        val file = tempFile("snapshot.db")
        database.openHelper.writableDatabase.execSQL("VACUUM INTO ?", arrayOf(file.path))
        file
    }

    /**
     * Checks a backup and reads its contents without touching the live data. Works on a private
     * copy, because opening an older backup migrates it.
     */
    suspend fun read(source: InputStream): LedgerData = withContext(Dispatchers.IO) {
        val name = "restore-check.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        try {
            file.outputStream().use { source.copyTo(it) }
            check(file)
            val backup = AppDatabase.create(context, name)
            try {
                backup.ledger().readAll()
            } finally {
                backup.close()
            }
        } catch (e: SQLiteException) {
            throw InvalidBackupException(e)
        } catch (e: IllegalStateException) { // Room found a different table layout.
            throw InvalidBackupException(e)
        } catch (e: IllegalArgumentException) { // A row broke a rule, such as a negative amount.
            throw InvalidBackupException(e)
        } finally {
            context.deleteDatabase(name)
        }
    }

    suspend fun restore(data: LedgerData) = database.ledger().replaceAll(data)

    /**
     * Must run before Room opens the file. Android's default reaction to a damaged database is to
     * delete it and start empty, which would then look like a valid backup with nothing in it.
     */
    private fun check(file: File) {
        val doNotDelete = { _: SQLiteDatabase -> }
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY, doNotDelete)
            .use { db ->
                if (db.version !in 1..AppDatabase.VERSION) throw InvalidBackupException()
                val result = db.rawQuery("PRAGMA integrity_check", null).use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
                if (result != "ok") throw InvalidBackupException()
                val broken = db.rawQuery("PRAGMA foreign_key_check", null).use { it.count }
                if (broken > 0) throw InvalidBackupException()
            }
    }

    private fun tempFile(name: String): File =
        File(context.cacheDir, "backup").apply { mkdirs() }.resolve(name).apply { delete() }
}

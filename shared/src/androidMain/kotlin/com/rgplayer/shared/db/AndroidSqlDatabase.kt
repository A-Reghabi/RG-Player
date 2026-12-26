package com.rgplayer.shared.db

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File

class AndroidSqlDatabase(override val dbPath: String) : SqlDatabase {
    private val db: SQLiteDatabase

    init {
        File(dbPath).parentFile?.mkdirs()
        db = SQLiteDatabase.openOrCreateDatabase(dbPath, null)
        db.enableWriteAheadLogging()
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun execute(sql: String, args: List<Any?>) {
        if (args.isEmpty()) {
            db.execSQL(sql)
        } else {
            db.execSQL(sql, args.toTypedArray())
        }
    }

    override fun <T> query(sql: String, args: List<Any?>, mapper: (SqlRow) -> T): List<T> {
        val stringArgs = args.map { it?.toString() ?: "" }.toTypedArray()
        val results = mutableListOf<T>()
        db.rawQuery(sql, if (args.isEmpty()) null else stringArgs).use { cursor ->
            val row = AndroidSqlRow(cursor)
            while (cursor.moveToNext()) {
                results += mapper(row)
            }
        }
        return results
    }

    override fun <T> transaction(block: () -> T): T {
        db.beginTransaction()
        return try {
            val result = block()
            db.setTransactionSuccessful()
            result
        } finally {
            db.endTransaction()
        }
    }

    override fun checkpoint() {
        db.rawQuery("PRAGMA wal_checkpoint(FULL);", null).use { it.moveToFirst() }
    }

    override fun close() {
        checkpoint()
        db.close()
    }
}

private class AndroidSqlRow(private val cursor: Cursor) : SqlRow {
    override fun getString(column: String): String? {
        val idx = cursor.getColumnIndex(column)
        return if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else null
    }

    override fun getLong(column: String): Long? {
        val idx = cursor.getColumnIndex(column)
        return if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
    }

    override fun getInt(column: String): Int? {
        val idx = cursor.getColumnIndex(column)
        return if (idx >= 0 && !cursor.isNull(idx)) cursor.getInt(idx) else null
    }

    override fun getDouble(column: String): Double? {
        val idx = cursor.getColumnIndex(column)
        return if (idx >= 0 && !cursor.isNull(idx)) cursor.getDouble(idx) else null
    }
}

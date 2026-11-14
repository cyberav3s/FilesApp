package com.cyberav3s.feature.docs.impl

import android.database.sqlite.SQLiteDatabase
import com.cyberav3s.core.docs.Sheet
import java.io.File

internal object SqliteReader {
    private const val MAX_ROWS = 2000
    private const val MAX_TABLES = 40

    fun read(file: File): List<Sheet>? {
        val header = runCatching { file.inputStream().use { i -> ByteArray(16).also { i.read(it) } } }.getOrNull() ?: return null
        if (String(header, Charsets.US_ASCII) != "SQLite format 3\u0000") return null
        val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
        return db.use { d ->
            val tables = ArrayList<String>()
            d.rawQuery("SELECT name FROM sqlite_master WHERE type IN ('table','view') AND name NOT LIKE 'sqlite_%' ORDER BY type, name", null).use { c ->
                while (c.moveToNext() && tables.size < MAX_TABLES) tables += c.getString(0)
            }
            tables.map { name ->
                runCatching {
                    d.rawQuery("SELECT * FROM \"${name.replace("\"", "\"\"")}\" LIMIT ${MAX_ROWS + 1}", null).use { c ->
                        val rows = ArrayList<List<String>>()
                        rows += c.columnNames.toList()
                        while (c.moveToNext() && rows.size <= MAX_ROWS) {
                            rows += (0 until c.columnCount).map { i ->
                                when (c.getType(i)) {
                                    android.database.Cursor.FIELD_TYPE_NULL -> "NULL"
                                    android.database.Cursor.FIELD_TYPE_BLOB -> "BLOB (${c.getBlob(i)?.size ?: 0} B)"
                                    else -> c.getString(i).orEmpty().take(500)
                                }
                            }
                        }
                        Sheet(name, rows.take(MAX_ROWS + 1), c.count > MAX_ROWS)
                    }
                }.getOrElse { Sheet(name, listOf(listOf(it.message ?: "Couldn't read table")), false) }
            }
        }
    }
}

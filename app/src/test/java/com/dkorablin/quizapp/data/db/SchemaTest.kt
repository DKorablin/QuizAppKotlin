package com.dkorablin.quizapp.data.db

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет, что сущности Room и `database/schema.sql` описывают одну и ту же базу. */
@RunWith(AndroidJUnit4::class)
class SchemaTest {
    @Test
    fun `схема Room совпадает со schema sql`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val room = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val script = SQLiteDatabase.create(null)
        try {
            // Комментарии убираются до разбиения: в них тоже встречается точка с запятой.
            File("../database/schema.sql").readLines()
                .joinToString("\n") { it.substringBefore("--") }
                .split(";")
                .filter { it.isNotBlank() }
                .forEach(script::execSQL)

            val expected = readSchema { sql -> script.rawQuery(sql, null) }
            val actual = readSchema(room.openHelper.writableDatabase::query)

            assertEquals(TABLE_COUNT, expected.size)
            assertEquals(expected.keys, actual.keys)
            expected.forEach { (table, sql) -> assertEquals(table, sql, actual[table]) }
        } finally {
            script.close()
            room.close()
        }
    }

    /** Таблица -> нормализованные команды создания самой таблицы и её индексов. */
    private fun readSchema(query: (String) -> Cursor): Map<String, List<String>> {
        val result = sortedMapOf<String, MutableList<String>>()
        query("SELECT tbl_name, sql FROM sqlite_master WHERE sql IS NOT NULL ORDER BY type DESC, name").use { cursor ->
            while (cursor.moveToNext()) {
                val table = cursor.getString(0)
                if (table !in SERVICE_TABLES) result.getOrPut(table) { mutableListOf() } += normalize(cursor.getString(1))
            }
        }
        return result
    }

    /** Убирает различия записи: кавычки, пробелы и регистр. */
    private fun normalize(sql: String): String = sql.replace("`", "").replace(Regex("\\s+"), "").lowercase()

    private companion object {
        const val TABLE_COUNT = 14
        val SERVICE_TABLES = setOf("android_metadata", "room_master_table", "sqlite_sequence")
    }
}

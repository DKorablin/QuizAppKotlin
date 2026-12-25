package com.dkorablin.quizapp.data.db

import android.content.Context
import android.database.Cursor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет стартовую базу `assets/database/quiz.db` так, как её открывает приложение. */
@RunWith(AndroidJUnit4::class)
class StartDatabaseTest {
    @get:Rule
    val empty = DatabaseRule()

    // Room сверяет схему файла с сущностями при первом запросе и выбрасывает исключение при расхождении.
    private val start = AppDatabase.open(ApplicationProvider.getApplicationContext<Context>())

    @After
    fun tearDown() = start.close()

    @Test
    fun `в базе есть роли, пользователи и типы вопросов`(): Unit = runBlocking {
        val users = start.userDao().observeAll().first()
        assertEquals(
            mapOf("admin" to UserRole.ADMIN, "student" to UserRole.STUDENT, "teacher" to UserRole.TEACHER),
            users.associate { it.user.login to it.role }
        )
        assertEquals(listOf("admin"), users.filter { it.user.mustChangePassword }.map { it.user.login })
        assertTrue(users.none { it.user.isBlocked })
        assertEquals(QuestionTypeCode.entries.toList(), start.questionTypeDao().getAll().map { it.code })
        assertTrue(start.testDao().observeList().first().isEmpty())
    }

    @Test
    fun `данные базы совпадают с seed sql`() {
        val expected = empty.db.openHelper.writableDatabase
        sqlStatements("seed.sql").forEach(expected::execSQL)
        val actual = start.openHelper.readableDatabase
        TABLES.forEach { table ->
            val query = "SELECT * FROM $table ORDER BY Id"
            val rows = expected.query(query).use(::readRows)
            assertTrue(table, rows.isNotEmpty())
            assertEquals("$table: пересоберите quiz.db", rows, actual.query(query).use(::readRows))
        }
    }

    private fun readRows(cursor: Cursor): List<List<String?>> = buildList {
        while (cursor.moveToNext()) add(List(cursor.columnCount) { cursor.getString(it) })
    }

    private companion object {
        val TABLES = listOf("Roles", "Users", "Languages", "Topics", "QuestionTypes", "Sources")
    }
}

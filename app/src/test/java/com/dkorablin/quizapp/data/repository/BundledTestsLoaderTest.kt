package com.dkorablin.quizapp.data.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.core.catalog.CatalogEntry
import com.dkorablin.quizapp.core.catalog.TestCatalog
import com.dkorablin.quizapp.core.parsing.TestExporter
import com.dkorablin.quizapp.core.parsing.TestParser
import com.dkorablin.quizapp.data.AssetTestSource
import com.dkorablin.quizapp.data.db.AppDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет первую загрузку встроенных тестов в настоящую стартовую базу. */
@RunWith(AndroidJUnit4::class)
class BundledTestsLoaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = AppDatabase.open(context)
    private val catalog = TestCatalog(AssetTestSource(context.assets))

    @After
    fun tearDown() = db.close()

    @Test
    fun `все встроенные тесты попадают в свои темы без потерь`(): Unit = runBlocking {
        newLoader().ensureLoaded()

        val saved = db.testDao().observeList().first()
        assertEquals(
            mapOf(
                "kotlin-basics" to "Основы Kotlin",
                "html-basics" to "Основы HTML",
                "js-ts-basics" to "Основы JavaScript и TypeScript",
                "csharp-basics" to "Основы C#",
                "cicd-actions" to "CI/CD"
            ),
            saved.associate { it.test.externalId to it.topicName }
        )
        val expected = catalog.load().map { (it as CatalogEntry.Valid).test }
        assertEquals(expected, saved.map { it.test.toQuizTest(db.questionDao().getByTest(it.test.id)) })
        val teacher = db.userDao().findByLogin("teacher")?.user?.id
        assertEquals(setOf(teacher), saved.map { it.test.authorId }.toSet())
    }

    @Test
    fun `тесты из базы после экспорта и разбора не меняются`(): Unit = runBlocking {
        newLoader().ensureLoaded()

        val tests = db.testDao().observeList().first().map { it.test.toQuizTest(db.questionDao().getByTest(it.test.id)) }
        assertEquals(5, tests.size)
        assertEquals(tests, tests.map { TestParser().parse(TestExporter().toBytes(it)) })
    }

    @Test
    fun `удалённый тест не возвращается при следующем запуске`(): Unit = runBlocking {
        newLoader().ensureLoaded()
        val test = checkNotNull(db.testDao().findByExternalId("html-basics"))
        db.testDao().deleteById(test.id)

        newLoader().ensureLoaded()
        assertNull(db.testDao().findByExternalId("html-basics"))
        assertEquals(4, db.testDao().observeList().first().size)
    }

    @Test
    fun `одновременные вызовы загружают тесты один раз`(): Unit = runBlocking {
        val loader = newLoader()
        val jobs = List(3) { launch { loader.ensureLoaded() } }
        jobs.forEach { it.join() }
        assertEquals(5, db.testDao().observeList().first().size)
    }

    @Test
    fun `после загрузки тесты записаны в файл базы, а не только в журнал`(): Unit = runBlocking {
        newLoader().ensureLoaded()
        // Файл без журнала WAL - худший случай внезапного отключения питания.
        val copy = context.getDatabasePath(AppDatabase.FILE_NAME).copyTo(context.getDatabasePath("copy.db"), overwrite = true)
        SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { file ->
            val count = file.rawQuery("SELECT COUNT(*) FROM Tests", null).use { cursor ->
                cursor.moveToFirst()
                cursor.getInt(0)
            }
            assertEquals(5, count)
        }
    }

    private fun newLoader(): BundledTestsLoader {
        val preferences = context.getSharedPreferences("test", Context.MODE_PRIVATE)
        return BundledTestsLoader(db, catalog, TestImporter(db), preferences)
    }
}

package com.dkorablin.quizapp.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.core.catalog.TestCatalog
import com.dkorablin.quizapp.data.AssetTestSource
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.entity.TestStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет, какие тесты репозиторий отдаёт экранам. */
@RunWith(AndroidJUnit4::class)
class RoomTestRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = AppDatabase.open(context)
    private val repository = RoomTestRepository(
        db,
        BundledTestsLoader(
            db,
            TestCatalog(AssetTestSource(context.assets)),
            TestImporter(db),
            context.getSharedPreferences("test", Context.MODE_PRIVATE)
        )
    )

    @After
    fun tearDown() = db.close()

    @Test
    fun `первое чтение загружает встроенные тесты в порядке списка`(): Unit = runBlocking {
        val tests = repository.observePublished().first()
        assertEquals(
            listOf("kotlin-basics", "html-basics", "js-ts-basics", "csharp-basics", "cicd-actions"),
            tests.map { it.test.externalId }
        )
        assertEquals(tests.first().questionCount, repository.loadForRun(tests.first().test.id)?.questionCount)
    }

    @Test
    fun `черновик, пустой и удалённый тест пройти нельзя`(): Unit = runBlocking {
        val tests = repository.observePublished().first().map { it.test }
        db.testDao().update(tests[0].copy(status = TestStatus.DRAFT))
        db.questionDao().deleteByTest(tests[1].id)
        db.testDao().deleteById(tests[2].id)

        assertEquals(3, repository.observePublished().first().size)
        tests.take(3).forEach { assertNull(repository.loadForRun(it.id)) }
    }
}

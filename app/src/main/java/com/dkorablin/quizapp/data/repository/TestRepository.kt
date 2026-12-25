package com.dkorablin.quizapp.data.repository

import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.dao.TestSummary
import com.dkorablin.quizapp.data.db.entity.TestStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/** Доступ экранов к тестам. */
interface TestRepository {
    /** Опубликованные тесты для списка; список обновляется при изменении данных. */
    fun observePublished(): Flow<List<TestSummary>>

    /** Тест с вопросами, готовый к прохождению, или `null`, если он удалён, не опубликован или пуст. */
    suspend fun loadForRun(testId: Long): QuizTest?
}

/** Тесты из базы данных. Перед первым чтением в базу загружаются тесты, встроенные в APK. */
class RoomTestRepository(private val db: AppDatabase, private val bundledTests: BundledTestsLoader) : TestRepository {
    override fun observePublished(): Flow<List<TestSummary>> = flow {
        bundledTests.ensureLoaded()
        emitAll(db.testDao().observeList(status = TestStatus.PUBLISHED))
    }

    override suspend fun loadForRun(testId: Long): QuizTest? {
        val test = db.testDao().findById(testId)?.takeIf { it.status == TestStatus.PUBLISHED } ?: return null
        return test.toQuizTest(db.questionDao().getByTest(testId)).takeIf { it.questions.isNotEmpty() }
    }
}

package com.dkorablin.quizapp.data.repository

import androidx.room.withTransaction
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus

/** Файл в источнике GitHub: [sourceId] - источник, [sha] - версия содержимого файла. */
data class RemoteFile(val sourceId: Long, val sha: String)

/**
 * Итог импорта одного теста.
 *
 * @property testId идентификатор теста в базе.
 * @property isNew `true`, если тест добавлен, `false`, если обновлён существующий.
 */
data class ImportResult(val testId: Long, val isNew: Boolean)

/**
 * Записывает [QuizTest] в базу. Используется для всех видов импорта: встроенных тестов, файлов и GitHub.
 *
 * Тест находится по полю `id` из JSON, поэтому повторный импорт обновляет его, а не создаёт дубликат.
 */
class TestImporter(private val db: AppDatabase, private val now: () -> Long = System::currentTimeMillis) {
    /**
     * Добавляет или обновляет тест в одной транзакции: при ошибке база остаётся прежней.
     *
     * При обновлении заменяются содержимое и вопросы, а тема, автор, статус и обложка сохраняются.
     *
     * @param topicId тема нового теста.
     * @param authorId автор нового теста.
     * @param remote файл GitHub, из которого загружен тест, или `null` для других источников.
     * @param newStatus статус нового теста.
     */
    suspend fun import(
        test: QuizTest,
        topicId: Long,
        authorId: Long,
        remote: RemoteFile? = null,
        newStatus: TestStatus = TestStatus.PUBLISHED
    ): ImportResult = db.withTransaction {
        val existing = db.testDao().findByExternalId(test.id)
        val timestamp = now()
        val base = existing ?: TestEntity(
            externalId = test.id,
            topicId = topicId,
            authorId = authorId,
            title = test.title,
            description = test.description,
            timeLimitSeconds = test.timeLimitSeconds,
            passPercent = test.passPercent,
            sortOrder = test.order,
            shuffleQuestions = test.shuffleQuestions,
            shuffleOptions = test.shuffleOptions,
            showCorrectAnswers = test.showCorrectAnswers,
            status = newStatus,
            createdAt = timestamp,
            updatedAt = timestamp
        )
        val entity = base.copy(
            title = test.title,
            description = test.description,
            timeLimitSeconds = test.timeLimitSeconds,
            passPercent = test.passPercent,
            sortOrder = test.order,
            shuffleQuestions = test.shuffleQuestions,
            shuffleOptions = test.shuffleOptions,
            showCorrectAnswers = test.showCorrectAnswers,
            sourceId = remote?.sourceId ?: base.sourceId,
            remoteSha = remote?.sha ?: base.remoteSha,
            updatedAt = timestamp
        )

        val testId = if (existing == null) {
            db.testDao().insert(entity)
        } else {
            db.testDao().update(entity)
            db.questionDao().deleteByTest(existing.id)
            existing.id
        }
        insertQuestions(testId, test)
        ImportResult(testId, isNew = existing == null)
    }

    private suspend fun insertQuestions(testId: Long, test: QuizTest) {
        val typeIds = db.questionTypeDao().getAll().associate { it.code to it.id }
        test.questions.forEach { question ->
            val questionId = db.questionDao().insert(question.toEntity(testId, typeIds.getValue(question.typeCode)))
            db.optionDao().insertAll(question.toOptionEntities(questionId))
            db.acceptedAnswerDao().insertAll(question.toAcceptedAnswerEntities(questionId))
        }
    }
}

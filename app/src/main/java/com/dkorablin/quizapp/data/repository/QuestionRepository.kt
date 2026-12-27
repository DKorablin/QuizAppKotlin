package com.dkorablin.quizapp.data.repository

import androidx.room.withTransaction
import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.dao.QuestionWithAnswers
import com.dkorablin.quizapp.data.db.entity.TestStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

/** Вопросы тестов, которые может изменять текущий пользователь. */
interface QuestionRepository {
    /** Вопросы теста по порядку; список обновляется при изменении данных. Для недоступного теста он пуст. */
    fun observeByTest(testId: Long): Flow<List<QuestionWithAnswers>>

    /** Вопрос по идентификатору или `null`, если он удалён либо текущий пользователь не может его изменять. */
    suspend fun find(id: Long): Question?

    /**
     * Добавляет вопрос в конец теста (идентификатор 0) или заменяет содержимое существующего.
     *
     * Номер вопроса определяет база, поэтому [Question.number] не используется.
     */
    suspend fun save(testId: Long, id: Long, question: Question): ChangeResult

    /**
     * Удаляет вопрос, номера следующих вопросов уменьшаются на один.
     *
     * Единственный вопрос опубликованного теста удалить нельзя ([ChangeResult.IN_USE]): студенты получили бы пустой тест.
     */
    suspend fun delete(id: Long): ChangeResult
}

/**
 * Вопросы в базе данных. Права проверяются по автору теста до изменения данных.
 *
 * @param currentUser возвращает пользователя, который работает с приложением.
 * @param now возвращает текущее время в миллисекундах: оно становится временем изменения теста.
 */
class RoomQuestionRepository(
    private val db: AppDatabase,
    private val now: () -> Long = System::currentTimeMillis,
    private val currentUser: () -> CurrentUser?
) : QuestionRepository {
    private val questions = db.questionDao()

    override fun observeByTest(testId: Long): Flow<List<QuestionWithAnswers>> = flow {
        emitAll(if (canEdit(testId)) questions.observeByTest(testId) else flowOf(emptyList()))
    }

    override suspend fun find(id: Long): Question? = questions.findById(id)?.takeIf { canEdit(it.question.testId) }?.toQuestion()

    override suspend fun save(testId: Long, id: Long, question: Question): ChangeResult = change {
        val old = if (id == 0L) null else questions.findById(id)?.question?.takeIf { it.testId == testId }
        when {
            db.testDao().findById(testId) == null || (id != 0L && old == null) -> ChangeResult.NOT_FOUND
            !canEdit(testId) -> ChangeResult.DENIED
            else -> {
                val typeId = checkNotNull(db.questionTypeDao().findByCode(question.typeCode)).id
                val entity = question.toEntity(testId, typeId)
                val questionId = if (old == null) {
                    questions.insert(entity.copy(position = questions.lastPosition(testId) + 1))
                } else {
                    questions.update(entity.copy(id = old.id, position = old.position))
                    db.optionDao().deleteByQuestion(old.id)
                    db.acceptedAnswerDao().deleteByQuestion(old.id)
                    old.id
                }
                db.optionDao().insertAll(question.toOptionEntities(questionId))
                db.acceptedAnswerDao().insertAll(question.toAcceptedAnswerEntities(questionId))
                markChanged(testId)
                ChangeResult.DONE
            }
        }
    }

    override suspend fun delete(id: Long): ChangeResult = change {
        val question = questions.findById(id)?.question
        when {
            question == null -> ChangeResult.NOT_FOUND
            !canEdit(question.testId) -> ChangeResult.DENIED
            isLastPublished(question.testId) -> ChangeResult.IN_USE
            else -> {
                questions.deleteById(id)
                questions.closeGap(question.testId, question.position)
                markChanged(question.testId)
                ChangeResult.DONE
            }
        }
    }

    /** Выполняет изменение [block] в транзакции, если роль пользователя вообще позволяет вести тесты. */
    private suspend fun change(block: suspend () -> ChangeResult): ChangeResult =
        if (AccessPolicy.canCreateTests(currentUser())) db.withTransaction { block() } else ChangeResult.DENIED

    private suspend fun canEdit(testId: Long): Boolean {
        val test = db.testDao().findById(testId) ?: return false
        return AccessPolicy.canEditTest(currentUser(), test.authorId)
    }

    private suspend fun isLastPublished(testId: Long): Boolean =
        db.testDao().findById(testId)?.status == TestStatus.PUBLISHED && questions.getByTest(testId).size == 1

    private suspend fun markChanged(testId: Long) {
        db.testDao().findById(testId)?.let { db.testDao().update(it.copy(updatedAt = now())) }
    }
}

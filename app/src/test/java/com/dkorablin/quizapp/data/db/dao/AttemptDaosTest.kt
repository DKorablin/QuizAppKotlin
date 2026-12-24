package com.dkorablin.quizapp.data.db.dao

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.core.scoring.QuestionStatus
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.AttemptAnswerEntity
import com.dkorablin.quizapp.data.db.entity.AttemptAnswerOptionEntity
import com.dkorablin.quizapp.data.db.entity.AttemptEntity
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет DAO попыток на базе в памяти. */
@RunWith(AndroidJUnit4::class)
class AttemptDaosTest {
    @get:Rule
    val database = DatabaseRule()

    private val attempts get() = database.db.attemptDao()
    private val answers get() = database.db.attemptAnswerDao()

    @Test
    fun `история показывает только свои попытки, начиная с последней`(): Unit = runBlocking {
        val testId = addTest()
        val ivan = database.addUser("ivan", UserRole.STUDENT)
        val anna = database.addUser("anna", UserRole.STUDENT)
        val first = attempts.insert(attempt(ivan, testId, percent = 40, startedAt = 100))
        val last = attempts.insert(attempt(ivan, testId, percent = 80, startedAt = 200))
        val other = attempts.insert(attempt(anna, testId, percent = 60, startedAt = 150))

        assertEquals(listOf(last, first), attempts.observeByUser(ivan).first().map { it.id })
        val byTest = attempts.observeByTest(testId).first()
        assertEquals(listOf(last, other, first), byTest.map { it.attempt.id })
        assertEquals(listOf("ivan", "anna", "ivan"), byTest.map { it.login })
    }

    @Test
    fun `средний процент считается по тесту`(): Unit = runBlocking {
        val testId = addTest()
        val student = database.addUser("student", UserRole.STUDENT)
        assertNull(attempts.observeAveragePercent(testId).first())
        attempts.insert(attempt(student, testId, percent = 40))
        attempts.insert(attempt(student, testId, percent = 75))
        attempts.insert(attempt(student, testId = null, percent = 100))
        assertEquals(57.5, checkNotNull(attempts.observeAveragePercent(testId).first()), 0.001)
    }

    @Test
    fun `комментарий преподавателя сохраняется и удаляется`(): Unit = runBlocking {
        val id = attempts.insert(attempt(database.addUser("student", UserRole.STUDENT), testId = null))
        assertEquals(1, attempts.updateComment(id, "Повторите тему"))
        assertEquals("Повторите тему", attempts.findById(id)?.teacherComment)
        attempts.updateComment(id, null)
        assertNull(attempts.findById(id)?.teacherComment)
    }

    @Test
    fun `разбор попытки сохраняется после удаления теста`(): Unit = runBlocking {
        val testId = addTest()
        val question = checkNotNull(database.db.questionDao().findById(database.addQuestion(testId)))
        val attemptId = attempts.insert(attempt(database.addUser("student", UserRole.STUDENT), testId))
        val answerId = answers.insert(
            AttemptAnswerEntity(
                attemptId = attemptId,
                questionId = question.question.id,
                typeId = question.type.id,
                position = 1,
                questionNumber = 1,
                questionText = question.question.text,
                explanation = null,
                answerText = null,
                correctText = null,
                status = QuestionStatus.INCORRECT
            )
        )
        database.db.attemptAnswerOptionDao().insertAll(
            question.options.map {
                AttemptAnswerOptionEntity(
                    attemptAnswerId = answerId,
                    optionId = it.id,
                    position = it.position,
                    text = it.text,
                    isSelected = !it.isCorrect,
                    isCorrect = it.isCorrect
                )
            }
        )

        database.db.testDao().deleteById(testId)

        assertNull(checkNotNull(attempts.findById(attemptId)).testId)
        val saved = answers.getByAttempt(attemptId).single()
        assertNull(saved.answer.questionId)
        assertEquals("Вопрос 1", saved.answer.questionText)
        assertEquals(QuestionStatus.INCORRECT, saved.answer.status)
        assertEquals(QuestionTypeCode.RADIO_BOX, saved.type.code)
        val options = saved.options.sortedBy { it.position }
        assertEquals(listOf("Да", "Нет"), options.map { it.text })
        assertEquals(listOf(false, true), options.map { it.isSelected })
        assertEquals(listOf(null, null), options.map { it.optionId })
    }

    private suspend fun addTest(): Long = database.addTest("test", database.addTopic(), database.addUser("teacher"))

    private fun attempt(userId: Long, testId: Long?, percent: Int = 50, startedAt: Long = 0) = AttemptEntity(
        userId = userId,
        testId = testId,
        testTitle = "Тест",
        passPercent = 70,
        showCorrectAnswers = true,
        totalCount = 1,
        correctCount = 0,
        incorrectCount = 1,
        unansweredCount = 0,
        percent = percent,
        isPassed = percent >= 70,
        isTimedOut = false,
        startedAt = startedAt,
        elapsedMillis = 1000
    )
}

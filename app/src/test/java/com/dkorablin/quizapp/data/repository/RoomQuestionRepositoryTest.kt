package com.dkorablin.quizapp.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.QuestionTypeEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет добавление, изменение и удаление вопросов и права на них. */
@RunWith(AndroidJUnit4::class)
class RoomQuestionRepositoryTest {
    @get:Rule
    val rule = DatabaseRule()

    private var user: CurrentUser? = null
    private val repository by lazy { RoomQuestionRepository(rule.db, now = { NOW }) { user } }
    private var ownId = 0L
    private var foreignId = 0L

    @Before
    fun setUp(): Unit = runBlocking {
        QuestionTypeCode.entries.forEach { rule.db.questionTypeDao().insert(QuestionTypeEntity(code = it, name = it.code)) }
        val topic = rule.addTopic()
        val author = rule.addUser("author")
        ownId = rule.addTest("own", topic, author)
        foreignId = rule.addTest("foreign", topic, rule.addUser("other"), status = TestStatus.PUBLISHED)
        user = CurrentUser(author, "author", "Автор", UserRole.TEACHER)
    }

    @Test
    fun `вопросы трёх типов добавляются по порядку без потерь`(): Unit = runBlocking {
        QUESTIONS.forEach { assertEquals(ChangeResult.DONE, repository.save(ownId, 0, it)) }
        assertEquals(QUESTIONS, questions())
        assertEquals(NOW, rule.db.testDao().findById(ownId)?.updatedAt)
    }

    @Test
    fun `смена типа заменяет варианты, номер вопроса сохраняется`(): Unit = runBlocking {
        QUESTIONS.forEach { repository.save(ownId, 0, it) }
        val ids = ids()
        assertEquals(ChangeResult.DONE, repository.save(ownId, ids[0], TEXT))
        assertEquals(TEXT.copy(number = 1), repository.find(ids[0]))
        assertEquals(0, rule.db.questionDao().findById(ids[0])?.options?.size)
        assertEquals(ids, ids())

        assertEquals(ChangeResult.DONE, repository.save(ownId, ids[0], SINGLE))
        assertEquals(0, rule.db.questionDao().findById(ids[0])?.acceptedAnswers?.size)
        assertEquals(QUESTIONS, questions())
    }

    @Test
    fun `после удаления номера идут подряд`(): Unit = runBlocking {
        QUESTIONS.forEach { repository.save(ownId, 0, it) }
        val ids = ids()
        assertEquals(ChangeResult.DONE, repository.delete(ids[0]))
        assertEquals(listOf(MULTIPLE.copy(number = 1), TEXT.copy(number = 2)), questions())
        assertEquals(ChangeResult.NOT_FOUND, repository.delete(ids[0]))
        assertEquals(ChangeResult.NOT_FOUND, repository.save(ownId, ids[0], SINGLE))
    }

    @Test
    fun `единственный вопрос остаётся только у опубликованного теста`(): Unit = runBlocking {
        user = ADMIN
        val first = rule.addQuestion(foreignId)
        assertEquals(ChangeResult.IN_USE, repository.delete(first))
        rule.addQuestion(foreignId, position = 2)
        assertEquals(ChangeResult.DONE, repository.delete(first))

        assertEquals(ChangeResult.DONE, repository.delete(rule.addQuestion(ownId)))
    }

    @Test
    fun `вопросы чужого теста преподавателю недоступны`(): Unit = runBlocking {
        val question = rule.addQuestion(foreignId)
        checkDenied(question)
        // Чужой вопрос нельзя изменить и через свой тест.
        assertEquals(ChangeResult.NOT_FOUND, repository.save(ownId, question, TEXT))
        assertEquals(ChangeResult.NOT_FOUND, repository.save(999, 0, TEXT))
    }

    @Test
    fun `студент и работа без входа не видят и не меняют вопросы`(): Unit = runBlocking {
        val question = rule.addQuestion(foreignId)
        listOf(CurrentUser(1, "student", "Студент", UserRole.STUDENT), null).forEach {
            user = it
            checkDenied(question)
        }
    }

    private suspend fun checkDenied(question: Long) {
        assertEquals(0, repository.observeByTest(foreignId).first().size)
        assertNull(repository.find(question))
        assertEquals(ChangeResult.DENIED, repository.save(foreignId, question, TEXT))
        assertEquals(ChangeResult.DENIED, repository.save(foreignId, 0, TEXT))
        assertEquals(ChangeResult.DENIED, repository.delete(question))
        assertEquals("Вопрос 1", rule.db.questionDao().getByTest(foreignId).single().question.text)
    }

    private suspend fun questions(): List<Question> = repository.observeByTest(ownId).first().map { it.toQuestion() }

    private suspend fun ids(): List<Long> = repository.observeByTest(ownId).first().map { it.question.id }

    private companion object {
        const val NOW = 1_000L
        val ADMIN = CurrentUser(100, "admin", "Администратор", UserRole.ADMIN)
        val SINGLE = SingleChoice(1, "Один", "Пояснение", listOf(QuizOption(1, "Да", true), QuizOption(2, "Нет", false)))
        val MULTIPLE = MultipleChoice(2, "Несколько", null, listOf(QuizOption(1, "А", true), QuizOption(2, "Б", true)))
        val TEXT = TextAnswer(3, "Ввод", null, listOf("val", "var"), caseSensitive = true, placeholder = "Слово")
        val QUESTIONS = listOf(SINGLE, MULTIPLE, TEXT)
    }
}

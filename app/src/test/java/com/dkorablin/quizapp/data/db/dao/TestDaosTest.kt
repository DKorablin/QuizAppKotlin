package com.dkorablin.quizapp.data.db.dao

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.AcceptedAnswerEntity
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.db.isRejected
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет DAO тестов, вопросов и вариантов на базе в памяти. */
@RunWith(AndroidJUnit4::class)
class TestDaosTest {
    @get:Rule
    val database = DatabaseRule()

    private val tests get() = database.db.testDao()
    private val questions get() = database.db.questionDao()

    @Test
    fun `список фильтруется и сортируется по порядку, затем по названию`(): Unit = runBlocking {
        val basics = database.addTopic("Основы")
        val other = database.addTopic("Другое")
        val teacher = database.addUser("teacher")
        val colleague = database.addUser("colleague")
        database.addTest("b", basics, teacher)
        database.addTest("a", basics, teacher, status = TestStatus.PUBLISHED)
        val ordered = database.addTest("z", other, colleague, status = TestStatus.PUBLISHED, sortOrder = 10)
        database.addQuestion(ordered)

        val all = tests.observeList().first()
        assertEquals(listOf("z", "a", "b"), all.map { it.test.externalId })
        assertEquals(1, all.first().questionCount)
        assertEquals("Другое", all.first().topicName)
        assertEquals(0, all.last().questionCount)

        assertEquals(listOf("z", "a"), tests.observeList(status = TestStatus.PUBLISHED).first().map { it.test.externalId })
        assertEquals(listOf("a", "b"), tests.observeList(authorId = teacher).first().map { it.test.externalId })
        assertEquals(listOf("z"), tests.observeList(topicId = other).first().map { it.test.externalId })
    }

    @Test
    fun `тест ищется по внешнему идентификатору и обновляется`(): Unit = runBlocking {
        val topic = database.addTopic()
        val teacher = database.addUser("teacher")
        val id = database.addTest("git-basics", topic, teacher)
        assertTrue(isRejected { database.addTest("git-basics", topic, teacher) })
        assertNull(tests.findByExternalId("нет"))

        val test = checkNotNull(tests.findByExternalId("git-basics"))
        assertEquals(1, tests.update(test.copy(title = "Git", status = TestStatus.PUBLISHED)))
        assertEquals("Git", tests.findById(id)?.title)
        assertEquals(TestStatus.PUBLISHED, tests.findById(id)?.status)
    }

    @Test
    fun `вопрос читается с типом, вариантами и допустимыми ответами`(): Unit = runBlocking {
        val testId = addTest()
        val id = database.addQuestion(testId)
        database.db.acceptedAnswerDao().insertAll(listOf(AcceptedAnswerEntity(questionId = id, position = 1, text = "да")))

        val question = checkNotNull(questions.findById(id))
        assertEquals(QuestionTypeCode.RADIO_BOX, question.type.code)
        assertEquals(listOf("Да", "Нет"), question.options.sortedBy { it.position }.map { it.text })
        assertEquals(listOf("да"), question.acceptedAnswers.map { it.text })

        assertEquals(1, questions.update(question.question.copy(text = "Новый текст")))
        assertEquals(2, database.db.optionDao().deleteByQuestion(id))
        assertEquals(1, database.db.acceptedAnswerDao().deleteByQuestion(id))
        val cleared = questions.observeByTest(testId).first().single()
        assertEquals("Новый текст", cleared.question.text)
        assertTrue(cleared.options.isEmpty() && cleared.acceptedAnswers.isEmpty())
    }

    @Test
    fun `после удаления вопроса номера идут подряд`(): Unit = runBlocking {
        val testId = addTest()
        assertEquals(0, questions.lastPosition(testId))
        val ids = (1..3).map { database.addQuestion(testId, it) }
        assertEquals(3, questions.lastPosition(testId))

        assertEquals(1, questions.deleteById(ids[1]))
        assertEquals(1, questions.closeGap(testId, 2))
        val left = questions.getByTest(testId).map { it.question }
        assertEquals(listOf(ids[0] to 1, ids[2] to 2), left.map { it.id to it.position })
    }

    @Test
    fun `удаление теста удаляет вопросы и варианты`(): Unit = runBlocking {
        val testId = addTest()
        val questionId = database.addQuestion(testId)
        assertEquals(1, tests.deleteById(testId))
        assertTrue(questions.getByTest(testId).isEmpty())
        assertEquals(0, database.db.optionDao().deleteByQuestion(questionId))
    }

    @Test
    fun `вопросы удаляются только у указанного теста`(): Unit = runBlocking {
        val topic = database.addTopic()
        val teacher = database.addUser("teacher")
        val first = database.addTest("first", topic, teacher)
        val second = database.addTest("second", topic, teacher)
        database.addQuestion(first)
        database.addQuestion(second)
        assertEquals(1, questions.deleteByTest(first))
        assertEquals(1, questions.getByTest(second).size)
    }

    private suspend fun addTest(): Long = database.addTest("test", database.addTopic(), database.addUser("teacher"))
}

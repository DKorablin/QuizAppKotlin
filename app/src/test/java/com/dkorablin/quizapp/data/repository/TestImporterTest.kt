package com.dkorablin.quizapp.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.QuestionTypeEntity
import com.dkorablin.quizapp.data.db.entity.SourceEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.db.isRejected
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет запись теста в базу и обратное чтение. */
@RunWith(AndroidJUnit4::class)
class TestImporterTest {
    @get:Rule
    val database = DatabaseRule()

    private val db get() = database.db
    private var time = 100L
    private val importer by lazy { TestImporter(db) { time } }
    private var topicId = 0L
    private var authorId = 0L

    @Before
    fun setUp(): Unit = runBlocking {
        QuestionTypeCode.entries.forEach { db.questionTypeDao().insert(QuestionTypeEntity(code = it, name = it.code)) }
        topicId = database.addTopic()
        authorId = database.addUser("teacher")
    }

    @Test
    fun `тест со всеми типами вопросов читается из базы без потерь`(): Unit = runBlocking {
        val result = importer.import(quiz, topicId, authorId)
        assertTrue(result.isNew)
        assertEquals(quiz, read(result.testId))
        assertEquals(TestStatus.PUBLISHED, db.testDao().findById(result.testId)?.status)
    }

    @Test
    fun `повторный импорт обновляет содержимое и сохраняет тему, автора, статус и обложку`(): Unit = runBlocking {
        val id = importer.import(quiz, topicId, authorId).testId
        val saved = checkNotNull(db.testDao().findById(id))
        db.testDao().update(saved.copy(status = TestStatus.DRAFT, coverPath = "cover.jpg"))

        time = 200
        val changed = quiz.copy(title = "Новое название", order = null, questions = quiz.questions.take(1))
        val result = importer.import(changed, database.addTopic("Другая"), database.addUser("other"))

        assertFalse(result.isNew)
        assertEquals(id, result.testId)
        assertEquals(changed, read(id))
        assertEquals(1, db.testDao().observeList().first().size)
        val updated = checkNotNull(db.testDao().findById(id))
        assertEquals(topicId, updated.topicId)
        assertEquals(authorId, updated.authorId)
        assertEquals(TestStatus.DRAFT, updated.status)
        assertEquals("cover.jpg", updated.coverPath)
        assertEquals(100L, updated.createdAt)
        assertEquals(200L, updated.updatedAt)
    }

    @Test
    fun `импорт из GitHub привязывает тест к источнику, импорт из файла привязку не снимает`(): Unit = runBlocking {
        val sourceId = db.sourceDao().insert(SourceEntity(name = "s", owner = "o", repo = "r", branch = "b", path = "p"))
        val id = importer.import(quiz, topicId, authorId).testId
        assertNull(db.testDao().findById(id)?.sourceId)

        importer.import(quiz, topicId, authorId, RemoteFile(sourceId, "abc"))
        importer.import(quiz, topicId, authorId)
        val test = checkNotNull(db.testDao().findById(id))
        assertEquals(sourceId, test.sourceId)
        assertEquals("abc", test.remoteSha)
    }

    @Test
    fun `при ошибке обновления остаётся прежний тест`(): Unit = runBlocking {
        val id = importer.import(quiz, topicId, authorId).testId
        // Несуществующий источник нарушает внешний ключ.
        assertTrue(isRejected { importer.import(quiz.copy(title = "Сбой"), topicId, authorId, RemoteFile(999, "abc")) })
        assertEquals(quiz, read(id))
    }

    private suspend fun read(id: Long): QuizTest = checkNotNull(db.testDao().findById(id)).toQuizTest(db.questionDao().getByTest(id))

    private val quiz = QuizTest(
        id = "sample",
        title = "Пример",
        description = "Описание",
        timeLimitSeconds = 300,
        passPercent = 60,
        order = 5,
        shuffleQuestions = true,
        shuffleOptions = false,
        showCorrectAnswers = true,
        questions = listOf(
            SingleChoice(1, "Один", "Пояснение", listOf(QuizOption(1, "Нет", false), QuizOption(2, "Да", true))),
            MultipleChoice(2, "Несколько", null, listOf(QuizOption(1, "А", true), QuizOption(2, "Б", true), QuizOption(3, "В", false))),
            TextAnswer(3, "Текст", null, listOf("git push", "push"), caseSensitive = true, placeholder = "Команда")
        )
    )
}

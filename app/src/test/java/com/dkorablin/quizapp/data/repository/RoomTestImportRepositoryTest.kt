package com.dkorablin.quizapp.data.repository

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.QuizApplication
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.core.parsing.ErrorKind
import com.dkorablin.quizapp.core.parsing.TestExporter
import com.dkorablin.quizapp.core.parsing.TestParser
import com.dkorablin.quizapp.data.UriTestSource
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.QuestionTypeEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.db.entity.UserRole
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/** Проверяет импорт теста из файла: проверку содержимого, права и замену существующего теста. */
@RunWith(AndroidJUnit4::class)
class RoomTestImportRepositoryTest {
    @get:Rule
    val rule = DatabaseRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val resolver = ApplicationProvider.getApplicationContext<QuizApplication>().contentResolver
    private val repository by lazy {
        RoomTestImportRepository(rule.db, TestImporter(rule.db), { UriTestSource(resolver, it) }) { user }
    }
    private var user: CurrentUser? = null
    private var topicId = 0L

    @Before
    fun setUp(): Unit = runBlocking {
        QuestionTypeCode.entries.forEach { rule.db.questionTypeDao().insert(QuestionTypeEntity(code = it, name = it.code)) }
        topicId = rule.addTopic()
        user = teacher(rule.addUser("author"))
    }

    @Test
    fun `новый тест становится черновиком текущего пользователя в выбранной теме`(): Unit = runBlocking {
        assertEquals(ImportFile.Ready(TEST, replacedTitle = null), repository.open(file(TestExporter().toBytes(TEST))))
        assertEquals(0, count())

        assertEquals(ChangeResult.DONE, repository.import(TEST, topicId))
        val saved = checkNotNull(rule.db.testDao().findByExternalId(TEST.id))
        assertEquals(Triple(topicId, user?.id, TestStatus.DRAFT), Triple(saved.topicId, saved.authorId, saved.status))
        assertEquals(TEST, saved.toQuizTest(rule.db.questionDao().getByTest(saved.id)))
    }

    @Test
    fun `свой тест заменяется, тема, статус и обложка остаются`(): Unit = runBlocking {
        val id = rule.addTest(TEST.id, topicId, checkNotNull(user).id, status = TestStatus.PUBLISHED)
        repeat(2) { rule.addQuestion(id, it + 1) }
        rule.db.testDao().update(checkNotNull(rule.db.testDao().findById(id)).copy(coverPath = "covers/1.jpg"))

        assertEquals(ImportFile.Ready(TEST, replacedTitle = TEST.id), repository.open(file(TestExporter().toBytes(TEST))))
        assertEquals(ChangeResult.DONE, repository.import(TEST, topicId = null))
        val saved = checkNotNull(rule.db.testDao().findById(id))
        assertEquals(TEST, saved.toQuizTest(rule.db.questionDao().getByTest(id)))
        assertEquals(Triple(topicId, TestStatus.PUBLISHED, "covers/1.jpg"), Triple(saved.topicId, saved.status, saved.coverPath))
        assertEquals(1, count())
    }

    @Test
    fun `чужой тест может заменить только администратор`(): Unit = runBlocking {
        val author = rule.addUser("other")
        val id = rule.addTest(TEST.id, topicId, author)
        val uri = file(TestExporter().toBytes(TEST))
        assertEquals(ImportFile.Foreign, repository.open(uri))
        assertEquals(ChangeResult.DENIED, repository.import(TEST, topicId))
        assertEquals(TEST.id, rule.db.testDao().findById(id)?.title)

        user = checkNotNull(user).copy(role = UserRole.ADMIN)
        assertEquals(ImportFile.Ready(TEST, replacedTitle = TEST.id), repository.open(uri))
        assertEquals(ChangeResult.DONE, repository.import(TEST, topicId = null))
        assertEquals(author, rule.db.testDao().findById(id)?.authorId)
    }

    @Test
    fun `студент и работа без входа не импортируют`(): Unit = runBlocking {
        listOf(checkNotNull(user).copy(role = UserRole.STUDENT), null).forEach {
            user = it
            assertEquals(ChangeResult.DENIED, repository.import(TEST, topicId))
        }
        assertEquals(0, count())
    }

    @Test
    fun `без существующей темы новый тест не импортируется`(): Unit = runBlocking {
        listOf(null, 999L).forEach { assertEquals(ChangeResult.NOT_FOUND, repository.import(TEST, it)) }
        assertEquals(0, count())
    }

    @Test
    fun `неверный, слишком большой и недоступный файл возвращают ошибку`(): Unit = runBlocking {
        val noAnswer = String(TestExporter().toBytes(TEST)).replace("push", " ")
        assertEquals(ErrorKind.ACCEPTED_ANSWERS_EMPTY, errorOf(file(noAnswer.toByteArray())))
        assertEquals(ErrorKind.INVALID_JSON, errorOf(file("не json".toByteArray())))
        assertEquals(ErrorKind.FILE_TOO_LARGE, errorOf(file(ByteArray(TestParser.MAX_FILE_BYTES + 1))))
        assertEquals(ErrorKind.READ_ERROR, errorOf(Uri.fromFile(File(folder.root, "нет.json"))))
        assertEquals(0, count())
    }

    private suspend fun errorOf(uri: Uri): ErrorKind {
        val result = repository.open(uri)
        assertTrue(result.toString(), result is ImportFile.Invalid)
        return (result as ImportFile.Invalid).error.kind
    }

    private fun file(bytes: ByteArray): Uri = Uri.fromFile(folder.newFile().apply { writeBytes(bytes) })

    private suspend fun count() = rule.db.testDao().observeList().first().size

    private fun teacher(id: Long) = CurrentUser(id, "author", "Автор", UserRole.TEACHER)

    private companion object {
        val TEST = QuizTest(
            id = "from-file",
            title = "Тест из файла",
            description = null,
            timeLimitSeconds = 90,
            passPercent = 50,
            order = 3,
            shuffleQuestions = true,
            shuffleOptions = false,
            showCorrectAnswers = true,
            questions = listOf(TextAnswer(1, "Команда", null, listOf("push"), caseSensitive = true, placeholder = null))
        )
    }
}

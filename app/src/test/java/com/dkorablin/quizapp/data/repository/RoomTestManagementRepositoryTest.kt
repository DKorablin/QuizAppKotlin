package com.dkorablin.quizapp.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.core.parsing.ErrorKind
import com.dkorablin.quizapp.data.FakeCovers
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет, какие тесты может вести каждый пользователь. */
@RunWith(AndroidJUnit4::class)
class RoomTestManagementRepositoryTest {
    @get:Rule
    val rule = DatabaseRule()

    private var user: CurrentUser? = null
    private val covers = FakeCovers()
    private val repository by lazy { RoomTestManagementRepository(rule.db, covers, now = { NOW }) { user } }
    private var ownId = 0L
    private var foreignId = 0L
    private lateinit var settings: TestSettings

    @Before
    fun setUp(): Unit = runBlocking {
        val topic = rule.addTopic()
        val author = rule.addUser("author")
        ownId = rule.addTest("own", topic, author, status = TestStatus.DRAFT)
        rule.addQuestion(ownId)
        foreignId = rule.addTest("foreign", topic, rule.addUser("other"), status = TestStatus.PUBLISHED)
        settings = TestSettings(
            topicId = rule.addTopic("Новая тема"),
            title = "Название",
            description = "Описание",
            timeLimitSeconds = 1200,
            passPercent = 80,
            shuffleQuestions = true,
            shuffleOptions = true,
            showCorrectAnswers = false,
            status = TestStatus.DRAFT,
            coverPath = "covers/1.jpg"
        )
        user = CurrentUser(author, "author", "Автор", UserRole.TEACHER)
    }

    @Test
    fun `преподаватель видит только свои тесты вместе с черновиками, администратор все`(): Unit = runBlocking {
        assertEquals(listOf(ownId), visibleIds())
        user = ADMIN
        assertEquals(setOf(ownId, foreignId), visibleIds().toSet())
    }

    @Test
    fun `преподаватель удаляет свой тест с вопросами, но не чужой`(): Unit = runBlocking {
        assertEquals(ChangeResult.DENIED, repository.delete(foreignId))
        assertNotNull(rule.db.testDao().findById(foreignId))

        assertEquals(ChangeResult.DONE, repository.delete(ownId))
        assertEquals(0, rule.db.questionDao().getByTest(ownId).size)
        assertEquals(ChangeResult.NOT_FOUND, repository.delete(ownId))
    }

    @Test
    fun `администратор удаляет любой тест`(): Unit = runBlocking {
        user = ADMIN
        assertEquals(ChangeResult.DONE, repository.delete(foreignId))
    }

    @Test
    fun `студент и работа без входа не видят и не удаляют тесты`(): Unit = runBlocking {
        listOf(CurrentUser(user!!.id, "student", "Студент", UserRole.STUDENT), null).forEach {
            user = it
            assertEquals(emptyList<Long>(), visibleIds())
            assertEquals(ChangeResult.DENIED, repository.delete(ownId))
            assertEquals(ChangeResult.DENIED, repository.save(ownId, settings).result)
            assertEquals(ChangeResult.DENIED, repository.save(0, settings).result)
            assertNull(repository.find(ownId))
        }
        assertEquals("own", rule.db.testDao().findById(ownId)?.title)
    }

    @Test
    fun `новый тест становится черновиком текущего пользователя`(): Unit = runBlocking {
        repeat(2) { assertEquals(ChangeResult.DONE, repository.save(0, settings).result) }
        val created = repository.observeEditable().first().map { it.test }.filter { it.id != ownId }
        // Одинаковые названия допустимы: тесты различаются по ExternalId.
        assertEquals(2, created.map { it.externalId }.toSet().size)
        val test = created.first()
        assertEquals(TestStatus.DRAFT, test.status)
        assertEquals(user?.id, test.authorId)
        assertEquals(NOW, test.createdAt)
        assertEquals(settings, test.settings())
    }

    @Test
    fun `изменение настроек не трогает автора и вопросы`(): Unit = runBlocking {
        user = ADMIN
        rule.addQuestion(foreignId)
        val before = checkNotNull(repository.find(foreignId))
        assertEquals(ChangeResult.DONE, repository.save(foreignId, settings).result)

        val after = checkNotNull(repository.find(foreignId))
        assertEquals(settings, after.settings())
        assertEquals(NOW, after.updatedAt)
        assertEquals(
            listOf(before.externalId, before.authorId, before.createdAt),
            listOf(after.externalId, after.authorId, after.createdAt)
        )
        assertEquals(1, rule.db.questionDao().getByTest(foreignId).size)
    }

    @Test
    fun `чужой и удалённый тест изменить нельзя`(): Unit = runBlocking {
        assertNull(repository.find(foreignId))
        assertEquals(ChangeResult.DENIED, repository.save(foreignId, settings).result)
        assertEquals("foreign", rule.db.testDao().findById(foreignId)?.title)
        assertEquals(ChangeResult.NOT_FOUND, repository.save(999, settings).result)
    }

    @Test
    fun `верный тест публикуется и становится виден студентам, черновик скрыт`(): Unit = runBlocking {
        assertEquals(TestSaveResult(ChangeResult.DONE), repository.save(ownId, settings.copy(status = TestStatus.PUBLISHED)))
        assertEquals(setOf(ownId, foreignId), publishedIds())
        assertEquals(ChangeResult.DONE, repository.save(ownId, settings).result)
        assertEquals(setOf(foreignId), publishedIds())
    }

    @Test
    fun `тест с ошибками не публикуется и не меняется, ошибки указывают номера вопросов`(): Unit = runBlocking {
        val questions = rule.db.questionDao()
        listOf(2, 3).forEach { rule.addQuestion(ownId, it) }
        rule.db.optionDao().deleteByQuestion(questions.getByTest(ownId).first { it.question.position == 1 }.question.id)
        questions.update(questions.getByTest(ownId).first { it.question.position == 3 }.question.copy(text = " "))

        val saved = repository.save(ownId, settings.copy(status = TestStatus.PUBLISHED))
        assertEquals(ChangeResult.INVALID, saved.result)
        assertEquals(listOf(1 to ErrorKind.TOO_FEW_OPTIONS, 3 to ErrorKind.EMPTY_VALUE), saved.errors.map { it.question to it.kind })
        val test = checkNotNull(repository.find(ownId))
        assertEquals("own" to TestStatus.DRAFT, test.title to test.status)
        // Черновик с теми же ошибками сохранить можно.
        assertEquals(ChangeResult.DONE, repository.save(ownId, settings).result)
    }

    @Test
    fun `тест без вопросов и новый тест опубликовать нельзя`(): Unit = runBlocking {
        user = ADMIN
        listOf(foreignId, 0L).forEach {
            val saved = repository.save(it, settings.copy(status = TestStatus.PUBLISHED))
            assertEquals(ChangeResult.INVALID, saved.result)
            assertEquals(ErrorKind.OUT_OF_RANGE to "questions", saved.errors.single().let { error -> error.kind to error.field })
        }
        assertEquals(2, visibleIds().size)
    }

    @Test
    fun `чужой тест нельзя опубликовать даже без ошибок`(): Unit = runBlocking {
        rule.addQuestion(foreignId)
        assertEquals(TestSaveResult(ChangeResult.DENIED), repository.save(foreignId, settings.copy(status = TestStatus.PUBLISHED)))
    }

    @Test
    fun `прежний файл обложки удаляется при замене и вместе с тестом`(): Unit = runBlocking {
        covers.stored += listOf(OLD_COVER, NEW_COVER)
        val old = settings.copy(coverPath = OLD_COVER)
        repeat(2) { repository.save(ownId, old) }
        assertEquals(listOf(OLD_COVER, NEW_COVER), covers.stored)

        // Отказ в публикации не трогает файл.
        rule.db.questionDao().deleteById(rule.db.questionDao().getByTest(ownId).single().question.id)
        assertEquals(ChangeResult.INVALID, repository.save(ownId, settings.copy(NEW_COVER, TestStatus.PUBLISHED)).result)
        assertEquals(listOf(OLD_COVER, NEW_COVER), covers.stored)

        assertEquals(ChangeResult.DONE, repository.save(ownId, settings.copy(NEW_COVER, TestStatus.DRAFT)).result)
        assertEquals(listOf(NEW_COVER), covers.stored)
        val author = user
        user = CurrentUser(999, "other", "Другой", UserRole.TEACHER)
        assertEquals(ChangeResult.DENIED, repository.delete(ownId))
        assertEquals(listOf(NEW_COVER), covers.stored)
        user = author
        assertEquals(ChangeResult.DONE, repository.delete(ownId))
        assertEquals(emptyList<String>(), covers.stored)
    }

    private fun TestSettings.copy(cover: String, status: TestStatus) = copy(coverPath = cover, status = status)

    private suspend fun publishedIds() = rule.db.testDao().observeList(TestStatus.PUBLISHED).first().map { it.test.id }.toSet()

    private fun TestEntity.settings() = TestSettings(
        topicId,
        title,
        description,
        timeLimitSeconds,
        passPercent,
        shuffleQuestions,
        shuffleOptions,
        showCorrectAnswers,
        status,
        coverPath
    )

    private suspend fun visibleIds() = repository.observeEditable().first().map { it.test.id }

    private companion object {
        const val NOW = 1_000L
        const val OLD_COVER = "covers/old.jpg"
        const val NEW_COVER = "covers/new.jpg"
        val ADMIN = CurrentUser(100, "admin", "Администратор", UserRole.ADMIN)
    }
}

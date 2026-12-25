package com.dkorablin.quizapp.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.auth.CurrentUser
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
    private val repository by lazy { RoomTestManagementRepository(rule.db, now = { NOW }) { user } }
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
            showCorrectAnswers = false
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
            assertEquals(ChangeResult.DENIED, repository.save(ownId, settings))
            assertEquals(ChangeResult.DENIED, repository.save(0, settings))
            assertNull(repository.find(ownId))
        }
        assertEquals("own", rule.db.testDao().findById(ownId)?.title)
    }

    @Test
    fun `новый тест становится черновиком текущего пользователя`(): Unit = runBlocking {
        repeat(2) { assertEquals(ChangeResult.DONE, repository.save(0, settings)) }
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
    fun `изменение настроек не трогает статус, автора и вопросы`(): Unit = runBlocking {
        user = ADMIN
        rule.addQuestion(foreignId)
        val before = checkNotNull(repository.find(foreignId))
        assertEquals(ChangeResult.DONE, repository.save(foreignId, settings))

        val after = checkNotNull(repository.find(foreignId))
        assertEquals(settings, after.settings())
        assertEquals(NOW, after.updatedAt)
        assertEquals(
            listOf(before.externalId, before.authorId, before.status, before.createdAt),
            listOf(after.externalId, after.authorId, after.status, after.createdAt)
        )
        assertEquals(1, rule.db.questionDao().getByTest(foreignId).size)
    }

    @Test
    fun `чужой и удалённый тест изменить нельзя`(): Unit = runBlocking {
        assertNull(repository.find(foreignId))
        assertEquals(ChangeResult.DENIED, repository.save(foreignId, settings))
        assertEquals("foreign", rule.db.testDao().findById(foreignId)?.title)
        assertEquals(ChangeResult.NOT_FOUND, repository.save(999, settings))
    }

    private fun TestEntity.settings() = TestSettings(
        topicId,
        title,
        description,
        timeLimitSeconds,
        passPercent,
        shuffleQuestions,
        shuffleOptions,
        showCorrectAnswers
    )

    private suspend fun visibleIds() = repository.observeEditable().first().map { it.test.id }

    private companion object {
        const val NOW = 1_000L
        val ADMIN = CurrentUser(100, "admin", "Администратор", UserRole.ADMIN)
    }
}

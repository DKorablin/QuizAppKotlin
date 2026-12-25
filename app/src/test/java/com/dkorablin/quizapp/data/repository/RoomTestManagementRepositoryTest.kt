package com.dkorablin.quizapp.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
    private val repository by lazy { RoomTestManagementRepository(rule.db) { user } }
    private var ownId = 0L
    private var foreignId = 0L

    @Before
    fun setUp(): Unit = runBlocking {
        val topic = rule.addTopic()
        val author = rule.addUser("author")
        ownId = rule.addTest("own", topic, author, status = TestStatus.DRAFT)
        rule.addQuestion(ownId)
        foreignId = rule.addTest("foreign", topic, rule.addUser("other"), status = TestStatus.PUBLISHED)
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
        }
        assertNotNull(rule.db.testDao().findById(ownId))
    }

    private suspend fun visibleIds() = repository.observeEditable().first().map { it.test.id }

    private companion object {
        val ADMIN = CurrentUser(100, "admin", "Администратор", UserRole.ADMIN)
    }
}

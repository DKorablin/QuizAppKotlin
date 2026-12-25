package com.dkorablin.quizapp.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.auth.LoginResult
import com.dkorablin.quizapp.auth.PasswordHasher
import com.dkorablin.quizapp.auth.RoomAuthRepository
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет создание пользователей на базе в памяти. */
@RunWith(AndroidJUnit4::class)
class RoomUserRepositoryTest {
    @get:Rule
    val rule = DatabaseRule()

    private val hasher = PasswordHasher()
    private var user: CurrentUser? = CurrentUser(1, "admin", "Администратор", UserRole.ADMIN)
    private val repository by lazy { RoomUserRepository(rule.db, hasher, now = { NOW }) { user } }
    private val newUser = NewUser("ivanov", "Иванов Иван", UserRole.TEACHER, "secret1")

    @Before
    fun setUp(): Unit = runBlocking {
        rule.addUser("admin", UserRole.ADMIN)
        rule.addUser("teacher", UserRole.TEACHER)
    }

    @Test
    fun `новый пользователь входит с заданным паролем и обязан его сменить`(): Unit = runBlocking {
        assertEquals(ChangeResult.DONE, repository.create(newUser))
        val saved = checkNotNull(rule.db.userDao().findByLogin("ivanov"))
        assertEquals(NOW, saved.user.createdAt)
        assertEquals(
            LoginResult.Success(CurrentUser(saved.user.id, "ivanov", "Иванов Иван", UserRole.TEACHER, mustChangePassword = true)),
            RoomAuthRepository(rule.db.userDao(), hasher).login("ivanov", "secret1")
        )
        assertEquals(listOf("admin", "ivanov", "teacher"), repository.observeAll().first().map { it.login })
    }

    @Test
    fun `занятый логин отклоняется без учёта регистра`(): Unit = runBlocking {
        assertEquals(ChangeResult.DUPLICATE, repository.create(newUser.copy(login = "TEACHER")))
        assertEquals(2, repository.observeAll().first().size)
    }

    @Test
    fun `без прав администратора пользователи недоступны`(): Unit = runBlocking {
        val teacher = CurrentUser(2, "teacher", "Преподаватель", UserRole.TEACHER)
        listOf(teacher, teacher.copy(role = UserRole.STUDENT), null).forEach {
            user = it
            assertEquals(ChangeResult.DENIED, repository.create(newUser))
            assertTrue(repository.observeAll().first().isEmpty())
        }
        assertEquals(2, rule.db.userDao().observeAll().first().size)
    }

    private companion object {
        const val NOW = 1_000L
    }
}

package com.dkorablin.quizapp.auth

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет вход по таблице `Users`. */
@RunWith(AndroidJUnit4::class)
class RoomAuthRepositoryTest {
    @get:Rule
    val rule = DatabaseRule()

    private val hasher = PasswordHasher()
    private val repository by lazy { RoomAuthRepository(rule.db.userDao(), hasher) }

    @Before
    fun setUp(): Unit = runBlocking {
        addUser("teacher", isBlocked = false)
        addUser("blocked", isBlocked = true)
    }

    @Test
    fun `верный пароль возвращает пользователя, регистр логина не важен`(): Unit = runBlocking {
        val id = checkNotNull(rule.db.userDao().findByLogin("teacher")).user.id
        val expected = LoginResult.Success(CurrentUser(id, "teacher", "teacher", UserRole.TEACHER, mustChangePassword = true))
        assertEquals(expected, repository.login("Teacher", PASSWORD))
    }

    @Test
    fun `неизвестный логин и неверный пароль неразличимы`(): Unit = runBlocking {
        assertEquals(LoginResult.WrongCredentials, repository.login("nobody", PASSWORD))
        assertEquals(LoginResult.WrongCredentials, repository.login("teacher", "другой"))
    }

    @Test
    fun `о блокировке узнаёт только владелец пароля`(): Unit = runBlocking {
        assertEquals(LoginResult.Blocked, repository.login("blocked", PASSWORD))
        assertEquals(LoginResult.WrongCredentials, repository.login("blocked", "другой"))
    }

    @Test
    fun `после смены подходит только новый пароль и смена больше не требуется`(): Unit = runBlocking {
        val id = checkNotNull(rule.db.userDao().findByLogin("teacher")).user.id
        assertTrue(repository.changePassword(id, "Пароль-2"))
        assertEquals(LoginResult.WrongCredentials, repository.login("teacher", PASSWORD))
        assertEquals(
            LoginResult.Success(CurrentUser(id, "teacher", "teacher", UserRole.TEACHER)),
            repository.login("teacher", "Пароль-2")
        )
    }

    @Test
    fun `прежний пароль нельзя задать повторно`(): Unit = runBlocking {
        val before = checkNotNull(rule.db.userDao().findByLogin("teacher"))
        assertFalse(repository.changePassword(before.user.id, PASSWORD))
        assertEquals(before, rule.db.userDao().findByLogin("teacher"))
    }

    private suspend fun addUser(login: String, isBlocked: Boolean) {
        val id = rule.addUser(login, UserRole.TEACHER, isBlocked)
        val user = checkNotNull(rule.db.userDao().findById(id)).user
        val password = hasher.hash(PASSWORD)
        rule.db.userDao().update(user.copy(passwordHash = password.hash, passwordSalt = password.salt, mustChangePassword = true))
    }

    private companion object {
        const val PASSWORD = "Пароль-1"
    }
}

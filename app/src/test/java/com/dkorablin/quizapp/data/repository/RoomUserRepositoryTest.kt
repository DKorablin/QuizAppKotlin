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
import org.junit.Assert.assertNull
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
    fun `заблокированный пользователь не входит, после разблокировки получает новую роль`(): Unit = runBlocking {
        repository.create(newUser)
        val id = checkNotNull(rule.db.userDao().findByLogin("ivanov")).user.id
        val auth = RoomAuthRepository(rule.db.userDao(), hasher)

        assertEquals(ChangeResult.DONE, repository.updateAccess(id, UserRole.TEACHER, isBlocked = true))
        assertEquals(LoginResult.Blocked, auth.login("ivanov", "secret1"))
        assertEquals(true, repository.find(id)?.isBlocked)

        assertEquals(ChangeResult.DONE, repository.updateAccess(id, UserRole.ADMIN, isBlocked = false))
        assertEquals(UserRole.ADMIN, (auth.login("ivanov", "secret1") as LoginResult.Success).user.role)
        assertEquals(ChangeResult.NOT_FOUND, repository.updateAccess(99, UserRole.ADMIN, isBlocked = false))
    }

    @Test
    fun `администратор не меняет свою роль и не блокирует себя`(): Unit = runBlocking {
        val before = rule.db.userDao().findById(1)
        assertEquals(ChangeResult.DENIED, repository.updateAccess(1, UserRole.ADMIN, isBlocked = true))
        assertEquals(ChangeResult.DENIED, repository.updateAccess(1, UserRole.STUDENT, isBlocked = false))
        assertEquals(before, rule.db.userDao().findById(1))
    }

    @Test
    fun `после сброса подходит только временный пароль, и его нужно сменить`(): Unit = runBlocking {
        val auth = RoomAuthRepository(rule.db.userDao(), hasher)
        repository.create(newUser)
        val id = checkNotNull(rule.db.userDao().findByLogin("ivanov")).user.id
        auth.changePassword(id, "own-password")

        assertEquals(ChangeResult.DONE, repository.resetPassword(id, "temporary"))
        assertEquals(LoginResult.WrongCredentials, auth.login("ivanov", "own-password"))
        assertTrue((auth.login("ivanov", "temporary") as LoginResult.Success).user.mustChangePassword)
        assertEquals(ChangeResult.NOT_FOUND, repository.resetPassword(99, "temporary"))
    }

    @Test
    fun `без прав администратора пользователи недоступны`(): Unit = runBlocking {
        val teacher = CurrentUser(2, "teacher", "Преподаватель", UserRole.TEACHER)
        listOf(teacher, teacher.copy(role = UserRole.STUDENT), null).forEach {
            user = it
            assertEquals(ChangeResult.DENIED, repository.create(newUser))
            assertTrue(repository.observeAll().first().isEmpty())
            assertNull(repository.find(1))
            assertEquals(ChangeResult.DENIED, repository.updateAccess(1, UserRole.STUDENT, isBlocked = true))
            assertEquals(ChangeResult.DENIED, repository.resetPassword(1, "secret1"))
        }
        assertEquals(2, rule.db.userDao().observeAll().first().size)
    }

    private companion object {
        const val NOW = 1_000L
    }
}

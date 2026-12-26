package com.dkorablin.quizapp.data.db.dao

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.RoleEntity
import com.dkorablin.quizapp.data.db.entity.UserRole
import com.dkorablin.quizapp.data.db.isRejected
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет DAO ролей и пользователей на базе в памяти. */
@RunWith(AndroidJUnit4::class)
class UserDaosTest {
    @get:Rule
    val database = DatabaseRule()

    private val users get() = database.db.userDao()
    private val roles get() = database.db.roleDao()

    @Test
    fun `роли читаются по коду, повтор кода отклоняется`(): Unit = runBlocking {
        UserRole.entries.forEach { roles.insert(RoleEntity(code = it, name = it.code)) }
        assertEquals(UserRole.entries.toList(), roles.getAll().map { it.code })
        assertEquals(UserRole.ADMIN, roles.findByCode(UserRole.ADMIN)?.code)
        assertTrue(isRejected { roles.insert(RoleEntity(code = UserRole.ADMIN, name = "Повтор")) })
    }

    @Test
    fun `логин ищется без учёта регистра и не повторяется`(): Unit = runBlocking {
        val id = database.addUser("Teacher")
        val found = users.findByLogin("teacher")
        assertEquals(id, found?.user?.id)
        assertEquals(UserRole.TEACHER, found?.role)
        assertNull(users.findByLogin("нет такого"))
        assertTrue(isRejected { database.addUser("TEACHER") })
    }

    @Test
    fun `изменения пользователя видны в списке`(): Unit = runBlocking {
        val studentId = database.addUser("student", UserRole.STUDENT)
        database.addUser("admin", UserRole.ADMIN)
        val teacherRole = roles.insert(RoleEntity(code = UserRole.TEACHER, name = "Преподаватель"))

        val student = checkNotNull(users.findById(studentId)).user
        assertEquals(1, users.update(student.copy(roleId = teacherRole, isBlocked = true)))

        val list = users.observeAll().first()
        assertEquals(listOf("admin", "student"), list.map { it.user.login })
        assertEquals(UserRole.TEACHER, list.last().role)
        assertTrue(list.last().user.isBlocked)
    }

    @Test
    fun `смена пароля не затрагивает другие поля и других пользователей`(): Unit = runBlocking {
        val id = database.addUser("teacher")
        val otherId = database.addUser("other")
        val before = checkNotNull(users.findById(id)).user
        val other = users.findById(otherId)

        assertEquals(1, users.updatePassword(id, "hash2", "salt2", mustChange = true))
        val expected = before.copy(passwordHash = "hash2", passwordSalt = "salt2", mustChangePassword = true)
        assertEquals(expected, users.findById(id)?.user)
        assertEquals(other, users.findById(otherId))
        assertEquals(0, users.updatePassword(99, "hash2", "salt2", mustChange = true))
    }

    @Test
    fun `роль и блокировка меняются только у выбранного пользователя`(): Unit = runBlocking {
        val id = database.addUser("student", UserRole.STUDENT)
        val otherId = database.addUser("teacher", UserRole.TEACHER)
        val other = checkNotNull(users.findById(otherId))
        val before = checkNotNull(users.findById(id)).user

        assertEquals(1, users.updateAccess(id, other.user.roleId, isBlocked = true))
        assertEquals(before.copy(roleId = other.user.roleId, isBlocked = true), users.findById(id)?.user)
        assertEquals(other, users.findById(otherId))
        assertEquals(0, users.updateAccess(99, other.user.roleId, isBlocked = true))
    }

    @Test
    fun `заблокированные администраторы не считаются действующими`(): Unit = runBlocking {
        database.addUser("admin", UserRole.ADMIN)
        database.addUser("old", UserRole.ADMIN, isBlocked = true)
        database.addUser("student", UserRole.STUDENT)
        assertEquals(1, users.countActive(UserRole.ADMIN))
        assertEquals(0, users.countActive(UserRole.TEACHER))
    }
}

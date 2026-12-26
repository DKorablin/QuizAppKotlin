package com.dkorablin.quizapp.auth

import com.dkorablin.quizapp.data.db.entity.UserRole
import org.junit.Assert.assertEquals
import org.junit.Test

/** Проверяет матрицу прав для каждой роли и для работы без входа. */
class AccessPolicyTest {
    private val student = user(1, UserRole.STUDENT)
    private val teacher = user(2, UserRole.TEACHER)
    private val admin = user(3, UserRole.ADMIN)

    @Test
    fun `тесты проходит любой вошедший пользователь`() = assertAllowed(student, teacher, admin) { AccessPolicy.canRunTests(it) }

    @Test
    fun `справочники, импорт и создание тестов доступны преподавателю и администратору`() {
        assertAllowed(teacher, admin) { AccessPolicy.canManageReferences(it) }
        assertAllowed(teacher, admin) { AccessPolicy.canCreateTests(it) }
    }

    @Test
    fun `преподаватель изменяет только свои тесты`() {
        assertAllowed(teacher, admin) { AccessPolicy.canEditTest(it, teacher.id) }
        assertAllowed(admin) { AccessPolicy.canEditTest(it, OTHER_ID) }
        // Роль студента не даёт прав, даже если он указан автором.
        assertAllowed(admin) { AccessPolicy.canEditTest(it, student.id) }
    }

    @Test
    fun `преподаватель проверяет попытки только по своим тестам`() {
        assertAllowed(teacher, admin) { AccessPolicy.canReviewAttempts(it, teacher.id) }
        assertAllowed(admin) { AccessPolicy.canReviewAttempts(it, OTHER_ID) }
        assertAllowed(admin) { AccessPolicy.canReviewAttempts(it, null) }
    }

    @Test
    fun `свою попытку открывает каждый, чужую только проверяющий`() {
        assertAllowed(student, admin) { AccessPolicy.canViewAttempt(it, student.id, null) }
        assertAllowed(teacher, admin) { AccessPolicy.canViewAttempt(it, OTHER_ID, teacher.id) }
        assertAllowed(admin) { AccessPolicy.canViewAttempt(it, OTHER_ID, OTHER_ID) }
    }

    @Test
    fun `пользователями управляет администратор, но не блокирует себя`() {
        assertAllowed(admin) { AccessPolicy.canManageUsers(it) }
        assertAllowed(admin) { AccessPolicy.canRestrictUser(it, OTHER_ID) }
        assertAllowed { AccessPolicy.canRestrictUser(it, admin.id) }
    }

    /** Проверяет, что действие разрешено только пользователям [expected], а без входа запрещено. */
    private fun assertAllowed(vararg expected: CurrentUser, action: (CurrentUser?) -> Boolean) =
        assertEquals(expected.toList(), listOf(null, student, teacher, admin).filter(action))

    private fun user(id: Long, role: UserRole) = CurrentUser(id, role.code, role.name, role)

    private companion object {
        const val OTHER_ID = 99L
    }
}

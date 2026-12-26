package com.dkorablin.quizapp.auth

import com.dkorablin.quizapp.data.db.entity.UserRole

/**
 * Матрица прав приложения.
 *
 * Репозитории обращаются к ней до записи в базу, экраны — чтобы скрыть недоступные действия.
 * Если вход не выполнен (пользователь `null`), запрещено всё.
 */
object AccessPolicy {
    /** Проходить опубликованные тесты. */
    fun canRunTests(user: CurrentUser?): Boolean = user != null

    /** Вести языки, темы и источники, импортировать тесты. */
    fun canManageReferences(user: CurrentUser?): Boolean = isStaff(user)

    /** Создавать тесты. */
    fun canCreateTests(user: CurrentUser?): Boolean = isStaff(user)

    /** Изменять, публиковать, экспортировать и удалять тест автора [authorId]: преподаватель — только свой. */
    fun canEditTest(user: CurrentUser?, authorId: Long): Boolean = ownsOrAdmin(user, authorId)

    /**
     * Просматривать все попытки по тесту автора [testAuthorId], комментировать их и выгружать в CSV.
     *
     * Если тест удалён, автор неизвестен (`null`) и доступ остаётся только у администратора.
     */
    fun canReviewAttempts(user: CurrentUser?, testAuthorId: Long?): Boolean = ownsOrAdmin(user, testAuthorId)

    /** Открыть попытку пользователя [attemptUserId]: свою может каждый, чужую — по правилам [canReviewAttempts]. */
    fun canViewAttempt(user: CurrentUser?, attemptUserId: Long, testAuthorId: Long?): Boolean =
        user?.id == attemptUserId || canReviewAttempts(user, testAuthorId)

    /** Просматривать, создавать и изменять пользователей, сбрасывать их пароли. */
    fun canManageUsers(user: CurrentUser?): Boolean = user?.role == UserRole.ADMIN

    /**
     * Блокировать пользователя [targetId] или менять его роль.
     *
     * Для себя это запрещено, поэтому в системе всегда остаётся хотя бы один администратор.
     */
    fun canRestrictUser(user: CurrentUser?, targetId: Long): Boolean = canManageUsers(user) && user?.id != targetId

    private fun isStaff(user: CurrentUser?): Boolean = when (user?.role) {
        UserRole.TEACHER, UserRole.ADMIN -> true
        UserRole.STUDENT, null -> false
    }

    private fun ownsOrAdmin(user: CurrentUser?, ownerId: Long?): Boolean = when (user?.role) {
        UserRole.ADMIN -> true
        UserRole.TEACHER -> user.id == ownerId
        UserRole.STUDENT, null -> false
    }
}

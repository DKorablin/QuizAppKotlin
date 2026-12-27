package com.dkorablin.quizapp.auth

import com.dkorablin.quizapp.data.db.entity.UserRole

/**
 * Пользователь, который вошёл в приложение. Хеш пароля сюда не попадает.
 *
 * @property mustChangePassword до начала работы пользователь обязан сменить пароль.
 */
data class CurrentUser(val id: Long, val login: String, val fullName: String, val role: UserRole, val mustChangePassword: Boolean = false)

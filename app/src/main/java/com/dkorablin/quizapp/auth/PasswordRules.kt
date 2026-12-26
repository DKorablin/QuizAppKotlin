package com.dkorablin.quizapp.auth

/** Требования к новому паролю. Начальные пароли из стартовой базы им могут не соответствовать. */
object PasswordRules {
    /** Наименьшая длина пароля. */
    const val MIN_LENGTH = 6

    /** Достаточно ли длинный пароль [password]. Строка из одних пробелов не подходит. */
    fun isLongEnough(password: String): Boolean = password.length >= MIN_LENGTH && password.isNotBlank()
}

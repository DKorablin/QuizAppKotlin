package com.dkorablin.quizapp.auth

/** Требования к логину новой учётной записи. */
object LoginRules {
    private val PATTERN = Regex("[A-Za-z0-9._-]{3,30}")

    /**
     * Подходит ли логин [login]: от 3 до 30 латинских букв, цифр, точек, дефисов и подчёркиваний.
     *
     * Кириллица запрещена, потому что база сравнивает без учёта регистра только латинские буквы.
     */
    fun isValid(login: String): Boolean = PATTERN.matches(login)
}

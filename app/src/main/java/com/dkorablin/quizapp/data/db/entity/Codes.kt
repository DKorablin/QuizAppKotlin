package com.dkorablin.quizapp.data.db.entity

/**
 * Роль пользователя.
 *
 * @property code значение столбца `Roles.Code`.
 */
enum class UserRole(val code: String) {
    /** Проходит тесты и видит свою историю. */
    STUDENT("student"),

    /** Ведёт справочники и свои тесты. */
    TEACHER("teacher"),

    /** Имеет доступ ко всем данным и управляет пользователями. */
    ADMIN("admin")
}

/**
 * Статус теста.
 *
 * @property code значение столбца `Tests.Status`.
 */
enum class TestStatus(val code: String) {
    /** Черновик: студенты его не видят. */
    DRAFT("draft"),

    /** Опубликован и доступен для прохождения. */
    PUBLISHED("published")
}

/**
 * Тип вопроса.
 *
 * @property code значение столбца `QuestionTypes.Code`.
 */
enum class QuestionTypeCode(val code: String) {
    /** Один правильный вариант. */
    RADIO_BOX("radioBox"),

    /** Несколько правильных вариантов. */
    CHECK_BOX("checkBox"),

    /** Свободный ввод текста. */
    TEXT_BOX("textBox")
}

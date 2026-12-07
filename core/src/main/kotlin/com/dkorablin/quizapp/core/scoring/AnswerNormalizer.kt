package com.dkorablin.quizapp.core.scoring

import java.util.Locale

/**
 * Нормализация текстового ответа перед сравнением (FR-20): удаление пробелов по краям,
 * схлопывание повторных пробелов, нижний регистр, «ё» → «е».
 * Флаг `caseSensitive` отключает приведение регистра.
 */
object AnswerNormalizer {
    private val whitespace = Regex("\\s+")

    /**
     * @param value исходная строка.
     * @param caseSensitive `true` — регистр сохраняется.
     */
    fun normalize(value: String, caseSensitive: Boolean): String {
        val collapsed = value.trim().replace(whitespace, " ")
        val cased = if (caseSensitive) collapsed else collapsed.lowercase(Locale.ROOT)
        return cased.replace('ё', 'е').replace('Ё', 'Е')
    }

    /** Совпадает ли [answer] с одним из допустимых ответов [accepted] после нормализации. */
    fun matches(answer: String, accepted: List<String>, caseSensitive: Boolean): Boolean {
        val normalized = normalize(answer, caseSensitive)
        return accepted.any { normalize(it, caseSensitive) == normalized }
    }
}

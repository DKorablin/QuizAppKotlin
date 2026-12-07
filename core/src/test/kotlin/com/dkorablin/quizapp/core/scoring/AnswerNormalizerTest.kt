package com.dkorablin.quizapp.core.scoring

import com.dkorablin.quizapp.core.model.Answer
import com.dkorablin.quizapp.core.model.isGiven
import com.dkorablin.quizapp.core.time.DurationParts
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AnswerNormalizerTest {
    @Test
    fun `нормализация убирает пробелы, регистр и ё`() {
        assertEquals("все хорошо", AnswerNormalizer.normalize("  Всё   ХОРОШО\t", caseSensitive = false))
        assertEquals("Все Хорошо", AnswerNormalizer.normalize(" Всё  Хорошо ", caseSensitive = true))
        assertEquals("Е", AnswerNormalizer.normalize("Ё", caseSensitive = true))
    }

    @Test
    fun `matches сравнивает с любым из допустимых ответов`() {
        assertTrue(AnswerNormalizer.matches(" МОСКВА ", listOf("Питер", "москва"), caseSensitive = false))
        assertFalse(AnswerNormalizer.matches("Казань", listOf("Питер", "москва"), caseSensitive = false))
    }

    @Test
    fun `признак данного ответа`() {
        assertFalse(Answer.Choice(emptySet()).isGiven)
        assertTrue(Answer.Choice(setOf(1)).isGiven)
        assertFalse(Answer.Text("   ").isGiven)
        assertTrue(Answer.Text(" a ").isGiven)
    }

    @Test
    fun `длительность раскладывается на часы и минуты с округлением вверх`() {
        assertEquals(DurationParts(0, 1), DurationParts.fromSeconds(60))
        assertEquals(DurationParts(0, 2), DurationParts.fromSeconds(61))
        assertEquals(DurationParts(0, 15), DurationParts.fromSeconds(900))
        assertEquals(DurationParts(1, 0), DurationParts.fromSeconds(3600))
        assertEquals(DurationParts(1, 30), DurationParts.fromSeconds(5400))
        assertEquals(DurationParts(1, 0), DurationParts.fromSeconds(3599))
        assertEquals(DurationParts(24, 0), DurationParts.fromSeconds(86_400))
    }
}

package com.dkorablin.quizapp.core.scoring

import com.dkorablin.quizapp.core.FakeClock
import com.dkorablin.quizapp.core.model.Answer
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.multiple
import com.dkorablin.quizapp.core.quiz
import com.dkorablin.quizapp.core.session.TestSession
import com.dkorablin.quizapp.core.single
import com.dkorablin.quizapp.core.text
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ScoringServiceTest {
    private val clock = FakeClock()
    private val scoring = ScoringService()

    private fun session(vararg questions: Question, passPercent: Int = 70, timeLimit: Int = 600) =
        TestSession(quiz(*questions, passPercent = passPercent, timeLimitSeconds = timeLimit), clock)

    @Test
    fun `radioBox засчитывается только при выборе правильного варианта`() {
        val s = session(single(1, 2), single(2, 2), single(3, 2))
        s.setAnswer(0, Answer.Choice(setOf(2)))
        s.setAnswer(1, Answer.Choice(setOf(1)))

        val result = scoring.score(s)

        assertEquals(
            listOf(QuestionStatus.CORRECT, QuestionStatus.INCORRECT, QuestionStatus.UNANSWERED),
            result.items.map { it.status }
        )
        assertEquals(1, result.correct)
        assertEquals(1, result.incorrect)
        assertEquals(1, result.unanswered)
    }

    @Test
    fun `частичный ответ checkBox равен нулю баллов`() {
        val s = session(multiple(1, setOf(1, 2)), multiple(2, setOf(1, 2)), multiple(3, setOf(1, 2)), multiple(4, setOf(1, 2)))
        s.setAnswer(0, Answer.Choice(setOf(1, 2)))
        s.setAnswer(1, Answer.Choice(setOf(1)))
        s.setAnswer(2, Answer.Choice(setOf(1, 2, 3)))
        s.setAnswer(3, Answer.Choice(setOf(3, 4)))

        val statuses = scoring.score(s).items.map { it.status }

        assertEquals(
            listOf(QuestionStatus.CORRECT, QuestionStatus.INCORRECT, QuestionStatus.INCORRECT, QuestionStatus.INCORRECT),
            statuses
        )
    }

    @Test
    fun `textBox сравнивается после нормализации`() {
        val s = session(text(1, "москва"), text(2, "Москва", "Санкт-Петербург"), text(3, "Ёлка"), text(4, "112"))
        s.setAnswer(0, Answer.Text("  МОСКВА "))
        s.setAnswer(1, Answer.Text("санкт-петербург"))
        s.setAnswer(2, Answer.Text("елка"))
        s.setAnswer(3, Answer.Text("113"))

        val statuses = scoring.score(s).items.map { it.status }

        assertEquals(
            listOf(QuestionStatus.CORRECT, QuestionStatus.CORRECT, QuestionStatus.CORRECT, QuestionStatus.INCORRECT),
            statuses
        )
    }

    @Test
    fun `caseSensitive отключает приведение регистра`() {
        val s = session(text(1, "Kotlin", caseSensitive = true), text(2, "Kotlin", caseSensitive = true))
        s.setAnswer(0, Answer.Text("Kotlin"))
        s.setAnswer(1, Answer.Text("kotlin"))

        assertEquals(listOf(QuestionStatus.CORRECT, QuestionStatus.INCORRECT), scoring.score(s).items.map { it.status })
    }

    @Test
    fun `результат ровно равный порогу означает сдан`() {
        val questions = (1..10).map { single(it, 1) }.toTypedArray()
        val s = session(*questions, passPercent = 70)
        repeat(7) { s.setAnswer(it, Answer.Choice(setOf(1))) }

        val result = scoring.score(s)

        assertEquals(70, result.percentRounded)
        assertTrue(result.passed)
    }

    @Test
    fun `ниже порога означает не сдан`() {
        val questions = (1..10).map { single(it, 1) }.toTypedArray()
        val s = session(*questions, passPercent = 70)
        repeat(6) { s.setAnswer(it, Answer.Choice(setOf(1))) }

        assertFalse(scoring.score(s).passed)
    }

    @Test
    fun `порог сравнивается до округления`() {
        // 2 из 3 = 66.67%, на экране 67, но порог 67% не достигнут.
        val s = session(single(1, 1), single(2, 1), single(3, 1), passPercent = 67)
        s.setAnswer(0, Answer.Choice(setOf(1)))
        s.setAnswer(1, Answer.Choice(setOf(1)))

        val result = scoring.score(s)

        assertEquals(67, result.percentRounded)
        assertFalse(result.passed)
    }

    @Test
    fun `округление процентов`() {
        fun percent(correct: Int, total: Int): Int {
            val questions = (1..total).map { single(it, 1) }.toTypedArray()
            val s = session(*questions)
            repeat(correct) { s.setAnswer(it, Answer.Choice(setOf(1))) }
            return scoring.score(s).percentRounded
        }
        assertEquals(33, percent(1, 3))
        assertEquals(67, percent(2, 3))
        assertEquals(0, percent(0, 5))
        assertEquals(100, percent(5, 5))
        assertEquals(13, percent(1, 8)) // 12.5 округляется вверх
    }

    @Test
    fun `счётчики, время и признак таймаута`() {
        val s = session(single(1, 1), single(2, 1), timeLimit = 60)
        s.setAnswer(0, Answer.Choice(setOf(1)))
        clock.advanceSeconds(90)
        s.checkTimeout()

        val result = scoring.score(s)

        assertTrue(result.timedOut)
        assertEquals(60_000, result.elapsedMillis)
        assertEquals(1, result.correct)
        assertEquals(0, result.incorrect)
        assertEquals(1, result.unanswered)
        assertEquals(2, result.total)
        assertEquals("Название", result.testTitle)
        assertTrue(result.showCorrectAnswers)
    }

    @Test
    fun `isCorrect вопрос без ответа неверен`() {
        assertFalse(scoring.isCorrect(single(1, 1), null))
        assertFalse(scoring.isCorrect(multiple(1, setOf(1, 2)), null))
        assertFalse(scoring.isCorrect(text(1, "a"), null))
        assertFalse(scoring.isCorrect(text(1, "a"), Answer.Choice(setOf(1))))
    }

    @Test
    fun `ответ после перемешивания связан с исходным номером варианта`() {
        val test = quiz(single(1, correct = 3, count = 5), shuffleOptions = true)
        val s = TestSession(test, clock, kotlin.random.Random(1))
        // Выбираем вариант по исходному номеру 3, независимо от позиции на экране.
        s.setAnswer(0, Answer.Choice(setOf(3)))

        assertTrue(scoring.score(s).passed)
    }
}

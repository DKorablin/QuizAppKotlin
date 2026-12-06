package com.dkorablin.quizapp.core.session

import com.dkorablin.quizapp.core.FakeClock
import com.dkorablin.quizapp.core.model.Answer
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.core.multiple
import com.dkorablin.quizapp.core.quiz
import com.dkorablin.quizapp.core.single
import com.dkorablin.quizapp.core.text
import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TestSessionTest {
    private val clock = FakeClock()

    private fun session(timeLimit: Int = 60) =
        TestSession(quiz(single(1, 2), multiple(2, setOf(1, 2)), text(3, "112"), timeLimitSeconds = timeLimit), clock)

    @Test
    fun `срок равен моменту старта плюс лимит, оставшееся время уменьшается`() {
        val s = session(timeLimit = 60)
        assertEquals(clock.nowMillis + 60_000, s.deadlineMillis)
        assertEquals(60_000, s.remainingMillis())

        clock.advanceSeconds(45)
        assertEquals(15_000, s.remainingMillis())
        assertEquals(45_000, s.elapsedMillis())
        assertTrue(s.isInProgress)
    }

    @Test
    fun `по истечении срока сессия переходит в TIMED_OUT один раз и блокирует ответы`() {
        val s = session()
        assertTrue(s.setAnswer(0, Answer.Choice(setOf(2))))

        clock.advanceSeconds(61)

        assertFalse(s.setAnswer(1, Answer.Choice(setOf(1, 2))))
        assertTrue(s.checkTimeout())
        assertEquals(SessionStatus.TIMED_OUT, s.status)
        assertEquals(0, s.remainingMillis())
        // Затраченное время ограничено сроком, даже если проверка случилась позже.
        assertEquals(60_000, s.elapsedMillis())
        assertEquals(SessionStatus.TIMED_OUT, s.finish())
        assertEquals(Answer.Choice(setOf(2)), s.answerAt(0))
        assertNull(s.answerAt(1))
    }

    @Test
    fun `завершение кнопкой происходит один раз`() {
        val s = session()
        clock.advanceSeconds(10)
        assertEquals(SessionStatus.FINISHED, s.finish())

        clock.advanceSeconds(100)
        assertEquals(SessionStatus.FINISHED, s.finish())
        assertFalse(s.checkTimeout())
        assertEquals(10_000, s.elapsedMillis())
        assertFalse(s.setAnswer(2, Answer.Text("112")))
    }

    @Test
    fun `завершение после истечения срока считается завершением по времени`() {
        val s = session()
        clock.advanceSeconds(60)
        assertEquals(SessionStatus.TIMED_OUT, s.finish())
    }

    @Test
    fun `прерывание не меняет уже завершённую сессию`() {
        val finished = session()
        finished.finish()
        finished.abort()
        assertEquals(SessionStatus.FINISHED, finished.status)

        val aborted = session()
        aborted.abort()
        assertEquals(SessionStatus.ABORTED, aborted.status)
        assertEquals(SessionStatus.ABORTED, aborted.finish())
        assertFalse(aborted.setAnswer(0, Answer.Choice(setOf(1))))
    }

    @Test
    fun `ответы сохраняются, заменяются и очищаются`() {
        val s = session()
        assertEquals(3, s.unansweredCount())

        assertTrue(s.setAnswer(0, Answer.Choice(setOf(1))))
        assertTrue(s.setAnswer(0, Answer.Choice(setOf(3))))
        assertEquals(Answer.Choice(setOf(3)), s.answerAt(0))
        assertTrue(s.isAnswered(0))
        assertEquals(1, s.answeredCount())

        assertTrue(s.setAnswer(0, Answer.Choice(emptySet())))
        assertFalse(s.isAnswered(0))

        assertTrue(s.setAnswer(2, Answer.Text("  ")))
        assertFalse(s.isAnswered(2))
        assertTrue(s.setAnswer(2, Answer.Text("112")))
        assertEquals(1, s.answeredCount())
        assertEquals(2, s.unansweredCount())
    }

    @Test
    fun `некорректные ответы отклоняются`() {
        val s = session()
        assertFalse(s.setAnswer(0, Answer.Choice(setOf(1, 2))), "два варианта в radioBox")
        assertFalse(s.setAnswer(0, Answer.Choice(setOf(99))), "несуществующий вариант")
        assertFalse(s.setAnswer(0, Answer.Text("a")), "текст для radioBox")
        assertFalse(s.setAnswer(1, Answer.Choice(setOf(7))))
        assertFalse(s.setAnswer(2, Answer.Choice(setOf(1))), "выбор для textBox")
        assertFalse(s.setAnswer(5, Answer.Text("a")), "позиция вне диапазона")
        assertEquals(0, s.answeredCount())
    }

    @Test
    fun `текст обрезается до 500 символов`() {
        val s = session()
        s.setAnswer(2, Answer.Text("я".repeat(TestSession.MAX_TEXT_LENGTH + 50)))
        assertEquals(TestSession.MAX_TEXT_LENGTH, (s.answerAt(2) as Answer.Text).text.length)
    }

    @Test
    fun `без shuffle порядок вопросов и вариантов исходный`() {
        val s = session()
        assertEquals(listOf(1, 2, 3), s.questions.map { it.number })
        assertEquals(listOf(1, 2, 3), (s.questions[0] as SingleChoice).options.map { it.number })
    }

    @Test
    fun `shuffle перемешивает вопросы и варианты, но сохраняет исходные номера`() {
        val questions = (1..20).map { single(it, 1, count = 6) }.toTypedArray()
        val test = quiz(*questions, shuffleQuestions = true, shuffleOptions = true)

        val s = TestSession(test, clock, Random(42))

        val numbers = s.questions.map { it.number }
        assertEquals((1..20).toList(), numbers.sorted())
        assertTrue(numbers != (1..20).toList(), "порядок вопросов должен измениться")
        val first = s.questions[0] as SingleChoice
        assertEquals((1..6).toList(), first.options.map { it.number }.sorted())
        val shuffledOptions = s.questions.count { (it as SingleChoice).options.map { o -> o.number } != (1..6).toList() }
        assertTrue(shuffledOptions > 0, "порядок вариантов должен измениться")
        // Правильный вариант по-прежнему определяется исходным номером.
        assertEquals(1, first.correctOption.number)
    }

    @Test
    fun `shuffle обрабатывает все типы вопросов`() {
        val test = quiz(single(1, 1), multiple(2, setOf(1, 2)), text(3, "a"), shuffleQuestions = true, shuffleOptions = true)
        val s = TestSession(test, clock, Random(7))
        assertEquals(3, s.size)
        assertEquals(1, s.questions.count { it is TextAnswer })
        assertEquals(1, s.questions.count { it is MultipleChoice })
    }
}

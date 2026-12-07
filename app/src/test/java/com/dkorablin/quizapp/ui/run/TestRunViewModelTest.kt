package com.dkorablin.quizapp.ui.run

import com.dkorablin.quizapp.SessionHolder
import com.dkorablin.quizapp.core.model.Answer
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.core.time.Clock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Проверяет состояние экрана прохождения: навигацию, ответы, таймер и события. */
class TestRunViewModelTest {
    private class ManualClock(var now: Long = 0L) : Clock {
        override fun elapsedRealtimeMillis(): Long = now
    }

    private val clock = ManualClock()
    private lateinit var holder: SessionHolder
    private lateinit var viewModel: TestRunViewModel

    @Before
    fun setUp() {
        holder = SessionHolder(clock)
        val session = holder.start(sampleTest())
        viewModel = TestRunViewModel(session, holder)
    }

    @Test
    fun `начальное состояние - первый вопрос и нет ответов`() {
        val progress = viewModel.progress.value
        assertEquals(0, progress.currentIndex)
        assertEquals(listOf(false, false), progress.answered)
        assertFalse(progress.isLast)
        assertEquals(120L, viewModel.timer.value.remainingSeconds)
    }

    @Test
    fun `переходы не выходят за границы теста`() {
        viewModel.previous()
        assertEquals(0, viewModel.progress.value.currentIndex)
        viewModel.next()
        assertEquals(1, viewModel.progress.value.currentIndex)
        assertTrue(viewModel.progress.value.isLast)
        viewModel.next()
        assertEquals(1, viewModel.progress.value.currentIndex)
    }

    @Test
    fun `выбор варианта помечает вопрос отвеченным и сохраняется`() {
        viewModel.selectSingle(0, 2)
        assertEquals(listOf(true, false), viewModel.progress.value.answered)
        assertEquals(Answer.Choice(setOf(2)), viewModel.answerAt(0))
        assertEquals(1, viewModel.unansweredCount())
    }

    @Test
    fun `очистка ответа возвращает вопрос в неотвеченные`() {
        viewModel.selectSingle(0, 1)
        viewModel.clearAnswer(0)
        assertEquals(listOf(false, false), viewModel.progress.value.answered)
    }

    @Test
    fun `текст из одних пробелов не считается ответом`() {
        viewModel.setText(1, "   ")
        assertFalse(viewModel.progress.value.answered[1])
        viewModel.setText(1, "112")
        assertTrue(viewModel.progress.value.answered[1])
    }

    @Test
    fun `за минуту до конца таймер переходит в предупреждение`() {
        clock.now = 59_000
        viewModel.tick()
        assertFalse(viewModel.timer.value.isWarning)
        clock.now = 60_000
        viewModel.tick()
        assertEquals(60L, viewModel.timer.value.remainingSeconds)
        assertTrue(viewModel.timer.value.isWarning)
    }

    @Test
    fun `по истечении времени открывается результат ровно один раз`() = runTest {
        clock.now = 120_000
        viewModel.tick()
        viewModel.tick()
        assertEquals(RunEvent.OpenResult, viewModel.events.first())
        assertNull(withTimeoutOrNull(1_000) { viewModel.events.first() })
        assertEquals(0L, viewModel.timer.value.remainingSeconds)
    }

    @Test
    fun `ответ после истечения времени отклоняется`() {
        clock.now = 121_000
        viewModel.selectSingle(0, 1)
        assertNull(viewModel.answerAt(0))
    }

    @Test
    fun `завершение по кнопке отправляет событие результата`() = runTest {
        viewModel.finish()
        assertEquals(RunEvent.OpenResult, viewModel.events.first())
    }

    @Test
    fun `прерывание уничтожает сессию`() {
        assertNotNull(holder.current)
        viewModel.abort()
        assertNull(holder.current)
    }

    private fun sampleTest() = QuizTest(
        id = "t",
        title = "Тест",
        description = null,
        timeLimitSeconds = 120,
        passPercent = 50,
        order = null,
        shuffleQuestions = false,
        shuffleOptions = false,
        showCorrectAnswers = true,
        questions = listOf(
            SingleChoice(1, "Вопрос 1", null, listOf(QuizOption(1, "А", true), QuizOption(2, "Б", false))),
            TextAnswer(2, "Вопрос 2", null, listOf("112"), false, null)
        )
    )
}

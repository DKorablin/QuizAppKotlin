package com.dkorablin.quizapp

import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.time.Clock
import com.dkorablin.quizapp.data.db.entity.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Проверяет, что сброс теста и выход пользователя не смешиваются. */
class SessionHolderTest {
    private val holder = SessionHolder(Clock { 0L })
    private val student = CurrentUser(1, "student", "Студент", UserRole.STUDENT)
    private val teacher = CurrentUser(2, "teacher", "Преподаватель", UserRole.TEACHER)

    @Test
    fun `сброс теста не завершает работу пользователя`() {
        assertNull(holder.user.value)
        holder.login(student)
        holder.start(test())
        assertNotNull(holder.current)
        holder.clear()
        assertNull(holder.current)
        assertEquals(student, holder.user.value)
    }

    @Test
    fun `выход сбрасывает пользователя и тест`() {
        holder.login(student)
        holder.start(test())
        holder.logout()
        assertNull(holder.user.value)
        assertNull(holder.current)
    }

    @Test
    fun `вход другого пользователя отбрасывает прежний тест`() {
        holder.login(student)
        holder.start(test())
        holder.login(teacher)
        assertEquals(teacher, holder.user.value)
        assertNull(holder.current)
    }

    private fun test() = QuizTest(
        id = "test-1",
        title = "Тест 1",
        description = null,
        timeLimitSeconds = 600,
        passPercent = 70,
        order = null,
        shuffleQuestions = false,
        shuffleOptions = false,
        showCorrectAnswers = true,
        questions = listOf(SingleChoice(1, "Вопрос", null, listOf(QuizOption(1, "Да", true), QuizOption(2, "Нет", false))))
    )
}

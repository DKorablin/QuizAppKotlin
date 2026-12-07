package com.dkorablin.quizapp.core.scoring

import com.dkorablin.quizapp.core.model.Answer
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.core.model.isGiven
import com.dkorablin.quizapp.core.session.SessionStatus
import com.dkorablin.quizapp.core.session.TestSession

/** Итог проверки одного вопроса. */
enum class QuestionStatus { CORRECT, INCORRECT, UNANSWERED }

/**
 * Результат по одному вопросу.
 *
 * @property index позиция вопроса в сессии (с 0).
 * @property answer ответ пользователя или `null`, если вопрос не отвечен.
 */
data class QuestionResult(val index: Int, val question: Question, val answer: Answer?, val status: QuestionStatus)

/**
 * Итог прохождения теста.
 *
 * @property percentRounded результат в процентах, округлённый до целого (для показа).
 * @property passed результат не ниже проходного балла; сравнение выполнено до округления (FR-21).
 * @property timedOut тест завершён по истечении времени.
 */
data class TestResult(
    val testTitle: String,
    val passPercent: Int,
    val total: Int,
    val correct: Int,
    val incorrect: Int,
    val unanswered: Int,
    val percentRounded: Int,
    val passed: Boolean,
    val elapsedMillis: Long,
    val timedOut: Boolean,
    val showCorrectAnswers: Boolean,
    val items: List<QuestionResult>
)

/** Подсчёт результата. Не зависит от интерфейса и Android (FR-22). */
class ScoringService {
    /** Считает результат по текущим ответам сессии. Каждый вопрос стоит 1 балл, частичных баллов нет. */
    fun score(session: TestSession): TestResult {
        val items = session.questions.mapIndexed { index, question ->
            val answer = session.answerAt(index)
            QuestionResult(index, question, answer, statusOf(question, answer))
        }
        val total = items.size
        val correct = items.count { it.status == QuestionStatus.CORRECT }
        val unanswered = items.count { it.status == QuestionStatus.UNANSWERED }
        val passPercent = session.test.passPercent
        return TestResult(
            testTitle = session.test.title,
            passPercent = passPercent,
            total = total,
            correct = correct,
            incorrect = total - correct - unanswered,
            unanswered = unanswered,
            percentRounded = roundedPercent(correct, total),
            // correct / total * 100 >= passPercent без дробных чисел, чтобы 70% ровно давали «сдан».
            passed = correct * PERCENT >= passPercent * total,
            elapsedMillis = session.elapsedMillis(),
            timedOut = session.status == SessionStatus.TIMED_OUT,
            showCorrectAnswers = session.test.showCorrectAnswers,
            items = items
        )
    }

    /** Верно ли отвечен вопрос. Вопрос без ответа считается неверным. */
    fun isCorrect(question: Question, answer: Answer?): Boolean = when (question) {
        is SingleChoice -> answer is Answer.Choice && answer.optionNumbers == setOf(question.correctOption.number)
        is MultipleChoice -> answer is Answer.Choice && answer.optionNumbers == question.correctNumbers
        is TextAnswer ->
            answer is Answer.Text &&
                AnswerNormalizer.matches(answer.text, question.acceptedAnswers, question.caseSensitive)
    }

    private fun statusOf(question: Question, answer: Answer?): QuestionStatus = when {
        answer == null || !answer.isGiven -> QuestionStatus.UNANSWERED
        isCorrect(question, answer) -> QuestionStatus.CORRECT
        else -> QuestionStatus.INCORRECT
    }

    private fun roundedPercent(correct: Int, total: Int): Int = if (total == 0) 0 else (correct * PERCENT * 2 + total) / (total * 2)

    private companion object {
        const val PERCENT = 100
    }
}

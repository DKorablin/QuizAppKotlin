package com.dkorablin.quizapp.core.session

import com.dkorablin.quizapp.core.model.Answer
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.core.model.isGiven
import com.dkorablin.quizapp.core.time.Clock
import kotlin.random.Random

/** Статус прохождения теста. Из [IN_PROGRESS] в любой другой статус сессия переходит ровно один раз. */
enum class SessionStatus {
    /** Тест идёт, ответы принимаются. */
    IN_PROGRESS,

    /** Завершён пользователем. */
    FINISHED,

    /** Завершён по истечении времени. */
    TIMED_OUT,

    /** Прерван пользователем, результат не показывается. */
    ABORTED
}

/**
 * Состояние одного прохождения теста: порядок вопросов, ответы, срок и статус.
 *
 * Срок равен `момент старта + timeLimitSeconds` по монотонным часам [Clock] (FR-16). Истина о времени хранится
 * здесь; таймер интерфейса используется только для отрисовки. Переход в завершённый статус происходит один раз
 * и блокирует ответы, поэтому таймер и кнопка «Завершить» не могут сработать дважды.
 *
 * Ответы привязаны к позиции вопроса в [questions] и к исходным номерам вариантов ([QuizOption.number]),
 * поэтому перемешивание не нарушает связь ответов с вопросами.
 *
 * Все методы потокобезопасны.
 */
class TestSession(val test: QuizTest, private val clock: Clock, random: Random = Random.Default) {
    /** Вопросы в порядке прохождения (с учётом `shuffleQuestions` и `shuffleOptions`). */
    val questions: List<Question> = prepareQuestions(test, random)

    /** Момент старта по монотонным часам, мс. */
    val startedAtMillis: Long = clock.elapsedRealtimeMillis()

    /** Срок окончания по монотонным часам, мс. */
    val deadlineMillis: Long = startedAtMillis + test.timeLimitSeconds * MILLIS_IN_SECOND

    private val answers = arrayOfNulls<Answer>(questions.size)
    private var currentStatus = SessionStatus.IN_PROGRESS
    private var finishedAtMillis: Long? = null

    /** Текущий статус. */
    val status: SessionStatus
        @Synchronized get() = currentStatus

    /** Количество вопросов. */
    val size: Int get() = questions.size

    /** Идёт ли тест и принимаются ли ответы. */
    val isInProgress: Boolean get() = status == SessionStatus.IN_PROGRESS

    /** Ответ на вопрос в позиции [index] или `null`, если вопрос не отвечен. */
    @Synchronized
    fun answerAt(index: Int): Answer? = answers.getOrNull(index)

    /** Отвечен ли вопрос в позиции [index]. */
    @Synchronized
    fun isAnswered(index: Int): Boolean = answers.getOrNull(index) != null

    /** Количество отвеченных вопросов. */
    @Synchronized
    fun answeredCount(): Int = answers.count { it != null }

    /** Количество неотвеченных вопросов. */
    fun unansweredCount(): Int = size - answeredCount()

    /**
     * Сохраняет ответ на вопрос в позиции [index]. Пустой выбор или пустой текст очищают ответ.
     *
     * @return `true`, если ответ принят; `false`, если тест уже завершён (в том числе по времени),
     * позиция неверна или тип ответа не подходит вопросу.
     */
    @Synchronized
    fun setAnswer(index: Int, answer: Answer): Boolean {
        updateTimeout()
        val question = questions.getOrNull(index)
        val accepted = currentStatus == SessionStatus.IN_PROGRESS && question != null && matches(question, answer)
        if (accepted) {
            answers[index] = normalize(answer).takeIf { it.isGiven }
        }
        return accepted
    }

    /** Оставшееся время в миллисекундах; 0, если срок истёк. */
    @Synchronized
    fun remainingMillis(): Long {
        if (currentStatus == SessionStatus.TIMED_OUT) return 0
        return (deadlineMillis - clock.elapsedRealtimeMillis()).coerceAtLeast(0)
    }

    /** Затраченное время в миллисекундах: до завершения — от старта до сейчас, после — до момента завершения. */
    @Synchronized
    fun elapsedMillis(): Long {
        val end = finishedAtMillis ?: minOf(clock.elapsedRealtimeMillis(), deadlineMillis)
        return (end - startedAtMillis).coerceAtLeast(0)
    }

    /**
     * Переводит сессию в [SessionStatus.TIMED_OUT], если срок истёк.
     *
     * @return `true`, если сессия завершена по времени (сейчас или ранее).
     */
    @Synchronized
    fun checkTimeout(): Boolean {
        updateTimeout()
        return currentStatus == SessionStatus.TIMED_OUT
    }

    /**
     * Завершает тест по кнопке «Завершить». Если срок уже истёк, тест считается завершённым по времени.
     * Повторный вызов ничего не меняет.
     *
     * @return итоговый статус.
     */
    @Synchronized
    fun finish(): SessionStatus {
        updateTimeout()
        if (currentStatus == SessionStatus.IN_PROGRESS) {
            currentStatus = SessionStatus.FINISHED
            finishedAtMillis = clock.elapsedRealtimeMillis()
        }
        return currentStatus
    }

    /** Прерывает тест без результата. Не действует, если сессия уже завершена. */
    @Synchronized
    fun abort() {
        if (currentStatus == SessionStatus.IN_PROGRESS) {
            currentStatus = SessionStatus.ABORTED
            finishedAtMillis = clock.elapsedRealtimeMillis()
        }
    }

    private fun updateTimeout() {
        if (currentStatus == SessionStatus.IN_PROGRESS && clock.elapsedRealtimeMillis() >= deadlineMillis) {
            currentStatus = SessionStatus.TIMED_OUT
            finishedAtMillis = deadlineMillis
        }
    }

    private fun matches(question: Question, answer: Answer): Boolean = when (question) {
        is SingleChoice ->
            answer is Answer.Choice &&
                answer.optionNumbers.size <= 1 &&
                question.options.map { it.number }.containsAll(answer.optionNumbers)
        is MultipleChoice ->
            answer is Answer.Choice &&
                question.options.map { it.number }.containsAll(answer.optionNumbers)
        is TextAnswer -> answer is Answer.Text
    }

    private fun normalize(answer: Answer): Answer = when (answer) {
        is Answer.Text -> Answer.Text(answer.text.take(MAX_TEXT_LENGTH))
        is Answer.Choice -> answer
    }

    companion object {
        /** Максимальная длина ответа в textBox (FR-10). */
        const val MAX_TEXT_LENGTH = 500

        private const val MILLIS_IN_SECOND = 1000L

        private fun prepareQuestions(test: QuizTest, random: Random): List<Question> {
            val ordered = if (test.shuffleQuestions) test.questions.shuffled(random) else test.questions
            if (!test.shuffleOptions) return ordered
            return ordered.map { question ->
                when (question) {
                    is SingleChoice -> question.copy(options = question.options.shuffled(random))
                    is MultipleChoice -> question.copy(options = question.options.shuffled(random))
                    is TextAnswer -> question
                }
            }
        }
    }
}

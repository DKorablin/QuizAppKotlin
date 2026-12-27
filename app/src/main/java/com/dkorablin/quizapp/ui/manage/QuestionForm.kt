package com.dkorablin.quizapp.ui.manage

import androidx.annotation.StringRes
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.repository.typeCode

/** Название типа вопроса на экране. */
@get:StringRes
val QuestionTypeCode.title: Int
    get() = when (this) {
        QuestionTypeCode.RADIO_BOX -> R.string.question_type_radio
        QuestionTypeCode.CHECK_BOX -> R.string.question_type_check
        QuestionTypeCode.TEXT_BOX -> R.string.question_type_text
    }

/** Ошибка в форме вопроса. */
enum class QuestionFormError {
    /** Текст вопроса не заполнен. */
    TEXT,

    /** Вариантов ответа меньше двух. */
    TOO_FEW_OPTIONS,

    /** В вопросе с одним ответом правильный вариант не один. */
    NOT_ONE_CORRECT,

    /** В вопросе с несколькими ответами меньше двух правильных вариантов. */
    TOO_FEW_CORRECT,

    /** Нет ни одного допустимого ответа. */
    NO_ACCEPTED_ANSWERS
}

/** Вариант ответа в форме. Допустимый ответ на вопрос со свободным вводом всегда правильный. */
data class AnswerItem(val text: String, val isCorrect: Boolean)

/**
 * Введённые в форму вопроса значения.
 *
 * Варианты и допустимые ответы хранятся раздельно: если переключить тип и вернуться, введённое не теряется.
 *
 * @property options варианты ответа на вопрос с выбором.
 * @property accepted допустимые ответы на вопрос со свободным вводом.
 */
data class QuestionForm(
    val type: QuestionTypeCode = QuestionTypeCode.RADIO_BOX,
    val text: String = "",
    val explanation: String = "",
    val options: List<AnswerItem> = emptyList(),
    val accepted: List<AnswerItem> = emptyList(),
    val caseSensitive: Boolean = false,
    val placeholder: String = ""
) {
    /** Вопрос со свободным вводом: вместо вариантов у него допустимые ответы. */
    val isTextBox: Boolean get() = type == QuestionTypeCode.TEXT_BOX

    /** Ответы выбранного типа вопроса. */
    val answers: List<AnswerItem> get() = if (isTextBox) accepted else options

    /**
     * Добавляет ответ (если [index] равен `null`) или заменяет ответ с этим индексом.
     *
     * В вопросе с одним ответом новый правильный вариант снимает отметку с прежнего.
     */
    fun withAnswer(index: Int?, answer: AnswerItem): QuestionForm {
        val isOnlyCorrect = type == QuestionTypeCode.RADIO_BOX && answer.isCorrect
        val others = if (isOnlyCorrect) answers.map { it.copy(isCorrect = false) } else answers
        return withAnswers(if (index == null) others + answer else others.mapIndexed { i, old -> if (i == index) answer else old })
    }

    /** Убирает ответ с индексом [index]. */
    fun withoutAnswer(index: Int): QuestionForm = withAnswers(answers.filterIndexed { i, _ -> i != index })

    private fun withAnswers(items: List<AnswerItem>) = if (isTextBox) copy(accepted = items) else copy(options = items)

    /**
     * Все ошибки формы.
     *
     * В файле JSON тип вопроса определяется по числу правильных вариантов, поэтому оно должно соответствовать выбранному типу.
     */
    fun findErrors(): Set<QuestionFormError> = buildSet {
        if (text.isBlank()) add(QuestionFormError.TEXT)
        val correctCount = options.count { it.isCorrect }
        when {
            isTextBox -> if (accepted.isEmpty()) add(QuestionFormError.NO_ACCEPTED_ANSWERS)
            options.size < MIN_OPTIONS -> add(QuestionFormError.TOO_FEW_OPTIONS)
            type == QuestionTypeCode.RADIO_BOX -> if (correctCount != 1) add(QuestionFormError.NOT_ONE_CORRECT)
            correctCount < MIN_CORRECT -> add(QuestionFormError.TOO_FEW_CORRECT)
        }
    }

    /** Вопрос для сохранения. Номер назначает репозиторий. */
    fun toQuestion(): Question {
        val text = text.trim()
        val explanation = explanation.trim().ifEmpty { null }
        val options = options.mapIndexed { index, item -> QuizOption(index + 1, item.text, item.isCorrect) }
        return when (type) {
            QuestionTypeCode.RADIO_BOX -> SingleChoice(0, text, explanation, options)
            QuestionTypeCode.CHECK_BOX -> MultipleChoice(0, text, explanation, options)
            QuestionTypeCode.TEXT_BOX -> TextAnswer(
                number = 0,
                text = text,
                explanation = explanation,
                acceptedAnswers = accepted.map { it.text },
                caseSensitive = caseSensitive,
                placeholder = placeholder.trim().ifEmpty { null }
            )
        }
    }

    private companion object {
        const val MIN_OPTIONS = 2
        const val MIN_CORRECT = 2
    }
}

/** Значения формы для существующего вопроса. */
fun Question.toForm(): QuestionForm {
    val form = QuestionForm(type = typeCode, text = text, explanation = explanation.orEmpty())
    return when (this) {
        is SingleChoice -> form.copy(options = options.toItems())
        is MultipleChoice -> form.copy(options = options.toItems())
        is TextAnswer -> form.copy(
            accepted = acceptedAnswers.map { AnswerItem(it, isCorrect = true) },
            caseSensitive = caseSensitive,
            placeholder = placeholder.orEmpty()
        )
    }
}

private fun List<QuizOption>.toItems() = map { AnswerItem(it.text, it.isCorrect) }

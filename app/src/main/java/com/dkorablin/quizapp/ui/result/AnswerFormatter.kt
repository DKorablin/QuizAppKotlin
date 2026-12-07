package com.dkorablin.quizapp.ui.result

import com.dkorablin.quizapp.core.model.Answer
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer

private const val SEPARATOR = "; "

/** Текст ответа пользователя для разбора на экране результата. Если ответа нет, возвращается [emptyText]. */
fun formatUserAnswer(question: Question, answer: Answer?, emptyText: String): String = when {
    answer == null -> emptyText
    answer is Answer.Choice -> optionsOf(question)
        .filter { it.number in answer.optionNumbers }
        .joinToString(SEPARATOR) { it.text }
        .ifEmpty { emptyText }
    answer is Answer.Text -> answer.text.ifBlank { emptyText }
    else -> emptyText
}

/** Текст правильного ответа для разбора на экране результата. */
fun formatCorrectAnswer(question: Question): String = when (question) {
    is SingleChoice -> question.correctOption.text
    is MultipleChoice -> question.options.filter { it.isCorrect }.joinToString(SEPARATOR) { it.text }
    is TextAnswer -> question.acceptedAnswers.joinToString(SEPARATOR)
}

private fun optionsOf(question: Question): List<QuizOption> = when (question) {
    is SingleChoice -> question.options
    is MultipleChoice -> question.options
    is TextAnswer -> emptyList()
}

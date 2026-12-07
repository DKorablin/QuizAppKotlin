package com.dkorablin.quizapp.ui.result

import android.content.Context
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.core.scoring.QuestionStatus
import com.dkorablin.quizapp.core.scoring.TestResult
import com.dkorablin.quizapp.ui.common.formatElapsed

/** Тема сообщения */
fun TestResult.shareSubject(context: Context): String = context.getString(R.string.result_share_subject, testTitle)

/**
 * Текст результата для отправки в другое приложение: сводка и статус каждого вопроса.
 * Правильные ответы и пояснения не включаются, чтобы не раскрывать содержимое теста.
 */
fun TestResult.shareText(context: Context): String = buildString {
    appendLine(context.getString(R.string.result_share_title, testTitle))
    appendLine(context.getString(if (passed) R.string.result_passed else R.string.result_failed))
    appendLine(context.getString(R.string.result_score, percentRounded, passPercent))
    appendLine(context.getString(R.string.result_correct, correct))
    appendLine(context.getString(R.string.result_incorrect, incorrect))
    appendLine(context.getString(R.string.result_unanswered, unanswered))
    append(context.getString(R.string.result_elapsed, formatElapsed(elapsedMillis)))
    if (timedOut) append(" (").append(context.getString(R.string.result_timed_out)).append(')')
    appendLine()
    appendLine()
    appendLine(context.getString(R.string.result_share_questions_title))
    items.forEach { item ->
        val status = context.getString(
            when (item.status) {
                QuestionStatus.CORRECT -> R.string.status_correct
                QuestionStatus.INCORRECT -> R.string.status_incorrect
                QuestionStatus.UNANSWERED -> R.string.status_unanswered
            }
        )
        appendLine(context.getString(R.string.result_share_question_line, item.question.number, status))
    }
}.trimEnd()

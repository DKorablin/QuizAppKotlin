package com.dkorablin.quizapp.data.repository

import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.core.parsing.TestExporter
import com.dkorablin.quizapp.core.parsing.TestFormatError
import com.dkorablin.quizapp.core.parsing.TestFormatException
import com.dkorablin.quizapp.core.parsing.TestValidator

/**
 * Проверяет тест перед публикацией теми же правилами, что и файл JSON.
 *
 * [TestValidator] останавливается на первой ошибке, поэтому настройки теста и каждый вопрос проверяются отдельно:
 * так преподаватель сразу видит все вопросы, которые нужно исправить.
 */
class PublicationValidator {
    private val exporter = TestExporter()
    private val validator = TestValidator()

    /** Ошибки теста [test]: сначала настройки и число вопросов, затем не более одной на вопрос. Пустой список, если тест верен. */
    fun findErrors(test: QuizTest): List<TestFormatError> {
        val settingsError = check(test.copy(questions = test.questions.map { VALID_QUESTION }))
        val questionErrors = test.questions.mapIndexedNotNull { index, question ->
            check(VALID_TEST.copy(questions = listOf(question)))?.copy(question = index + 1)
        }
        return listOfNotNull(settingsError) + questionErrors
    }

    private fun check(test: QuizTest): TestFormatError? = try {
        validator.validate(exporter.toJson(test))
        null
    } catch (e: TestFormatException) {
        e.error
    }

    private companion object {
        /** Подставляется вместо вопросов, когда проверяются настройки теста. */
        val VALID_QUESTION: Question = TextAnswer(1, "?", null, listOf("!"), caseSensitive = false, placeholder = null)

        /** Подставляется вместо настроек, когда проверяется вопрос. */
        val VALID_TEST = QuizTest(
            id = "id",
            title = "title",
            description = null,
            timeLimitSeconds = 60,
            passPercent = 1,
            order = null,
            shuffleQuestions = false,
            shuffleOptions = false,
            showCorrectAnswers = false,
            questions = listOf(VALID_QUESTION)
        )
    }
}

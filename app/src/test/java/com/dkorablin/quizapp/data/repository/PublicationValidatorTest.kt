package com.dkorablin.quizapp.data.repository

import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.core.parsing.ErrorKind
import com.dkorablin.quizapp.core.parsing.TestFormatError
import org.junit.Assert.assertEquals
import org.junit.Test

/** Проверяет, что перед публикацией находятся ошибки всех вопросов сразу. */
class PublicationValidatorTest {
    private val validator = PublicationValidator()

    @Test
    fun `в верном тесте с тремя типами вопросов ошибок нет`() {
        assertEquals(emptyList<TestFormatError>(), validator.findErrors(TEST))
    }

    @Test
    fun `ошибки настроек и всех вопросов собираются вместе`() {
        val broken = TEST.copy(
            title = " ",
            questions = listOf(
                SINGLE.copy(options = listOf(QuizOption(1, "Да", false), QuizOption(2, "Нет", false))),
                MULTIPLE,
                TEXT.copy(acceptedAnswers = listOf(" ")),
                SINGLE.copy(options = listOf(QuizOption(1, "Да", true), QuizOption(2, "", false)))
            )
        )
        assertEquals(
            listOf(
                TestFormatError(ErrorKind.EMPTY_VALUE, "title"),
                TestFormatError(ErrorKind.NO_CORRECT_OPTION, "options", question = 1),
                TestFormatError(ErrorKind.ACCEPTED_ANSWERS_EMPTY, "acceptedAnswers", question = 3),
                TestFormatError(ErrorKind.EMPTY_VALUE, "text", question = 4, option = 2)
            ),
            validator.findErrors(broken)
        )
    }

    @Test
    fun `число вопросов ограничено так же, как в файле`() {
        listOf(0, 1001).forEach { count ->
            val errors = validator.findErrors(TEST.copy(questions = List(count) { TEXT }))
            assertEquals(listOf(TestFormatError(ErrorKind.OUT_OF_RANGE, "questions", detail = "1..1000")), errors)
        }
        assertEquals(0, validator.findErrors(TEST.copy(questions = List(1000) { TEXT })).size)
    }

    private companion object {
        val SINGLE = SingleChoice(1, "Первый", null, listOf(QuizOption(1, "Да", true), QuizOption(2, "Нет", false)))
        val MULTIPLE = MultipleChoice(2, "Второй", null, listOf(QuizOption(1, "А", true), QuizOption(2, "Б", true)))
        val TEXT = TextAnswer(3, "Третий", null, listOf("val"), caseSensitive = false, placeholder = null)
        val TEST = QuizTest("id", "Тест", null, 600, 60, null, false, false, true, listOf(SINGLE, MULTIPLE, TEXT))
    }
}

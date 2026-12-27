package com.dkorablin.quizapp.core.parsing

import com.dkorablin.quizapp.core.SAMPLE_JSON
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.core.testJson
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class TestExporterTest {
    private val exporter = TestExporter()
    private val parser = TestParser()

    /** Тест, в котором заполнены все поля формата, а в текстах есть символы, требующие экранирования. */
    private val fullTest = QuizTest(
        id = "full",
        title = "Кавычки \" и \\ слэш",
        description = "Первая строка\nВторая\tс табуляцией",
        timeLimitSeconds = 600,
        passPercent = 75,
        order = -3,
        shuffleQuestions = true,
        shuffleOptions = false,
        showCorrectAnswers = true,
        questions = listOf(
            SingleChoice(1, "Что выведет <b>?</b>", "Пояснение 😀", listOf(QuizOption(1, "A", false), QuizOption(2, "Б", true))),
            MultipleChoice(
                2,
                "Выберите два",
                null,
                listOf(QuizOption(1, "1", true), QuizOption(2, "2", false), QuizOption(3, "3", true))
            ),
            TextAnswer(3, "Введите", "Почему", listOf("Kotlin", " котлин "), caseSensitive = true, placeholder = "Язык"),
            TextAnswer(4, "Ещё", null, listOf("да"), caseSensitive = false, placeholder = null)
        )
    )

    @Test
    fun `экспорт и разбор дают тот же тест со всеми полями`() {
        assertEquals(fullTest, parser.parse(exporter.toBytes(fullTest)))
    }

    @Test
    fun `экспорт и разбор дают тот же тест без необязательных полей`() {
        val minimal = parser.parse(testJson().toByteArray())
        assertEquals(minimal, parser.parse(exporter.toBytes(minimal)))
    }

    @Test
    fun `пример из ТЗ после экспорта не меняется`() {
        val sample = parser.parse(SAMPLE_JSON.toByteArray())
        assertEquals(sample, parser.parse(exporter.toBytes(sample)))
    }

    @Test
    fun `отсутствующие значения и ложные признаки не пишутся`() {
        val root = exporter.toJson(fullTest.copy(description = null, order = null))
        assertFalse("description" in root)
        assertFalse("order" in root)

        val questions = root.getValue("questions").jsonArray.map { it.jsonObject }
        assertFalse("explanation" in questions[1])
        assertFalse("isCorrect" in questions[0].getValue("options").jsonArray[0].jsonObject)
        assertFalse("caseSensitive" in questions[3])
        assertFalse("placeholder" in questions[3])
    }

    @Test
    fun `файл пишется с отступами, кириллица не экранируется`() {
        val text = exporter.toBytes(fullTest).toString(Charsets.UTF_8)
        assertTrue(text.startsWith("{\n"))
        assertTrue("Выберите два" in text)
    }

    @Test
    fun `черновик с ошибкой экспортируется, а валидатор её находит`() {
        val draft = fullTest.copy(questions = emptyList())
        val error = assertThrows<TestFormatException> { TestValidator().validate(exporter.toJson(draft)) }.error
        assertEquals(ErrorKind.OUT_OF_RANGE, error.kind)
        assertEquals("questions", error.field)
    }
}

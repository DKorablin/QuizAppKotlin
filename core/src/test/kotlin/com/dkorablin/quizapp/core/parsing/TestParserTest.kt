package com.dkorablin.quizapp.core.parsing

import com.dkorablin.quizapp.core.SAMPLE_JSON
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.core.testJson
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class TestParserTest {
    private val parser = TestParser()

    private fun parse(json: String) = parser.parse(json.toByteArray())

    private fun errorOf(json: String): TestFormatError = assertThrows<TestFormatException> { parse(json) }.error

    @Test
    fun `пример из ТЗ разбирается, тип вопроса определяется по содержимому`() {
        val test = parse(SAMPLE_JSON)

        assertEquals("safety-basics", test.id)
        assertEquals(900, test.timeLimitSeconds)
        assertEquals(10, test.order)
        assertTrue(test.showCorrectAnswers)
        assertEquals(3, test.questionCount)
        assertInstanceOf(SingleChoice::class.java, test.questions[0])
        assertInstanceOf(MultipleChoice::class.java, test.questions[1])
        val text = assertInstanceOf(TextAnswer::class.java, test.questions[2])
        assertEquals("Введите номер", text.placeholder)
        assertEquals(listOf("112"), text.acceptedAnswers)
    }

    @Test
    fun `исходные номера вопросов и вариантов считаются с единицы`() {
        val test = parse(SAMPLE_JSON)
        assertEquals(listOf(1, 2, 3), test.questions.map { it.number })
        assertEquals(listOf(1, 2, 3), (test.questions[1] as MultipleChoice).options.map { it.number })
    }

    @Test
    fun `необязательные поля получают значения по умолчанию`() {
        val test = parse(testJson())
        assertNull(test.description)
        assertNull(test.order)
        assertFalse(test.shuffleQuestions)
        assertFalse(test.shuffleOptions)
        assertFalse(test.showCorrectAnswers)
    }

    @Test
    fun `неизвестные поля и type с id игнорируются`() {
        val questions = """[{"id":"q1","type":"radio","weight":2,"image":"a.png","text":"Q","options":[
            {"id":"o1","text":"A","isCorrect":true},{"text":"B"}]}]"""
        val test = parse(testJson(questions = questions, overrides = mapOf("futureField" to "{\"a\":1}")))
        assertInstanceOf(SingleChoice::class.java, test.questions.single())
    }

    @Test
    fun `BOM в начале файла допускается`() {
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + testJson().toByteArray()
        assertEquals("t1", parser.parse(bytes).id)
    }

    @Test
    fun `значения null считаются отсутствующими`() {
        val test = parse(testJson(overrides = mapOf("description" to "null", "order" to "null")))
        assertNull(test.description)
        assertNull(test.order)
    }

    @Test
    fun `пустые строки acceptedAnswers отбрасываются`() {
        val questions = """[{"text":"Q","acceptedAnswers":[" ","Москва"]}]"""
        val text = parse(testJson(questions = questions)).questions.single() as TextAnswer
        assertEquals(listOf("Москва"), text.acceptedAnswers)
        assertFalse(text.caseSensitive)
    }

    @Test
    fun `синтаксическая ошибка JSON`() {
        assertEquals(ErrorKind.INVALID_JSON, errorOf("{ \"schemaVersion\": ").kind)
    }

    @Test
    fun `корень не объект`() {
        assertEquals(ErrorKind.INVALID_JSON, errorOf("[1, 2]").kind)
    }

    @Test
    fun `неверная кодировка`() {
        val error = assertThrows<TestFormatException> { parser.parse(byteArrayOf(0x7B, 0xC3.toByte(), 0x28, 0x7D)) }.error
        assertEquals(ErrorKind.INVALID_ENCODING, error.kind)
    }

    @Test
    fun `файл больше 5 МБ`() {
        val error = assertThrows<TestFormatException> { parser.parse(ByteArray(TestParser.MAX_FILE_BYTES + 1)) }.error
        assertEquals(ErrorKind.FILE_TOO_LARGE, error.kind)
    }

    @Test
    fun `нет обязательного поля`() {
        val json = testJson().replace("\"title\":\"Тест\",", "")
        val error = errorOf(json)
        assertEquals(ErrorKind.MISSING_FIELD, error.kind)
        assertEquals("title", error.field)
    }

    @Test
    fun `неверные типы полей`() {
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(overrides = mapOf("timeLimitSeconds" to "\"600\""))).kind)
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(overrides = mapOf("passPercent" to "70.5"))).kind)
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(overrides = mapOf("title" to "5"))).kind)
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(overrides = mapOf("shuffleOptions" to "\"yes\""))).kind)
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(overrides = mapOf("shuffleOptions" to "1"))).kind)
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(overrides = mapOf("questions" to "{}"))).kind)
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(overrides = mapOf("order" to "\"a\""))).kind)
    }

    @Test
    fun `пустое значение`() {
        assertEquals(ErrorKind.EMPTY_VALUE, errorOf(testJson(id = " ")).kind)
    }

    @Test
    fun `значения вне диапазона`() {
        assertEquals(ErrorKind.OUT_OF_RANGE, errorOf(testJson(overrides = mapOf("timeLimitSeconds" to "59"))).kind)
        assertEquals(ErrorKind.OUT_OF_RANGE, errorOf(testJson(overrides = mapOf("timeLimitSeconds" to "86401"))).kind)
        assertEquals(ErrorKind.OUT_OF_RANGE, errorOf(testJson(overrides = mapOf("passPercent" to "0"))).kind)
        assertEquals(ErrorKind.OUT_OF_RANGE, errorOf(testJson(overrides = mapOf("passPercent" to "101"))).kind)
        assertEquals(ErrorKind.OUT_OF_RANGE, errorOf(testJson(overrides = mapOf("passPercent" to "99999999999"))).kind)
        assertEquals(ErrorKind.OUT_OF_RANGE, errorOf(testJson(title = "я".repeat(121))).kind)
        assertEquals(ErrorKind.OUT_OF_RANGE, errorOf(testJson(overrides = mapOf("description" to "\"${"я".repeat(1001)}\""))).kind)
        assertEquals(ErrorKind.OUT_OF_RANGE, errorOf(testJson(overrides = mapOf("questions" to "[]"))).kind)
    }

    @Test
    fun `граничные значения допустимы`() {
        val test = parse(testJson(title = "я".repeat(120), overrides = mapOf("timeLimitSeconds" to "60", "passPercent" to "100")))
        assertEquals(60, test.timeLimitSeconds)
        assertEquals(100, test.passPercent)
        val max = (1..1000).joinToString(prefix = "[", postfix = "]") { """{"text":"Q$it","acceptedAnswers":["a"]}""" }
        assertEquals(1000, parse(testJson(questions = max)).questionCount)
        val tooMany = (1..1001).joinToString(prefix = "[", postfix = "]") { """{"text":"Q$it","acceptedAnswers":["a"]}""" }
        assertEquals(ErrorKind.OUT_OF_RANGE, errorOf(testJson(questions = tooMany)).kind)
    }

    @Test
    fun `версия формата новее поддерживаемой`() {
        val error = errorOf(testJson(overrides = mapOf("schemaVersion" to "2")))
        assertEquals(ErrorKind.UNSUPPORTED_VERSION, error.kind)
        assertEquals(ErrorKind.OUT_OF_RANGE, errorOf(testJson(overrides = mapOf("schemaVersion" to "0"))).kind)
    }

    @Test
    fun `вопрос без options и acceptedAnswers`() {
        val error = errorOf(testJson(questions = """[{"text":"Q"}]"""))
        assertEquals(ErrorKind.QUESTION_HAS_NO_TYPE, error.kind)
        assertEquals(1, error.question)
    }

    @Test
    fun `вопрос с options и acceptedAnswers одновременно`() {
        val questions = """[{"text":"Q","options":[{"text":"A","isCorrect":true},{"text":"B"}],"acceptedAnswers":["a"]}]"""
        assertEquals(ErrorKind.QUESTION_HAS_BOTH_TYPES, errorOf(testJson(questions = questions)).kind)
    }

    @Test
    fun `варианты без единого правильного`() {
        val questions = """[{"text":"Q","options":[{"text":"A"},{"text":"B"}]}]"""
        assertEquals(ErrorKind.NO_CORRECT_OPTION, errorOf(testJson(questions = questions)).kind)
    }

    @Test
    fun `слишком глубокая вложенность считается ошибкой JSON`() {
        listOf("[", "{\"a\":").forEach { assertEquals(ErrorKind.INVALID_JSON, errorOf(it.repeat(500_000)).kind) }
    }

    @Test
    fun `меньше двух вариантов`() {
        val questions = """[{"text":"Q","options":[{"text":"A","isCorrect":true}]}]"""
        assertEquals(ErrorKind.TOO_FEW_OPTIONS, errorOf(testJson(questions = questions)).kind)
    }

    @Test
    fun `acceptedAnswers без непустых строк`() {
        val questions = """[{"text":"Q","acceptedAnswers":[""," "]}]"""
        assertEquals(ErrorKind.ACCEPTED_ANSWERS_EMPTY, errorOf(testJson(questions = questions)).kind)
        assertEquals(ErrorKind.ACCEPTED_ANSWERS_EMPTY, errorOf(testJson(questions = """[{"text":"Q","acceptedAnswers":[]}]""")).kind)
    }

    @Test
    fun `ошибка в варианте указывает номер вопроса и варианта`() {
        val questions = """[
            {"text":"Q1","acceptedAnswers":["a"]},
            {"text":"Q2","options":[{"text":"A","isCorrect":true},{"text":"B"},{"text":" "}]}]"""
        val error = errorOf(testJson(questions = questions))
        assertEquals(ErrorKind.EMPTY_VALUE, error.kind)
        assertEquals(2, error.question)
        assertEquals(3, error.option)
    }

    @Test
    fun `неверные типы внутри вопросов`() {
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(questions = "[1]")).kind)
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(questions = """[{"text":"Q","options":{}}]""")).kind)
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(questions = """[{"text":"Q","options":[1,2]}]""")).kind)
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(questions = """[{"text":"Q","acceptedAnswers":"a"}]""")).kind)
        assertEquals(ErrorKind.WRONG_TYPE, errorOf(testJson(questions = """[{"text":"Q","acceptedAnswers":[1]}]""")).kind)
        assertEquals(
            ErrorKind.WRONG_TYPE,
            errorOf(testJson(questions = """[{"text":"Q","acceptedAnswers":["a"],"caseSensitive":"no"}]""")).kind
        )
        assertEquals(ErrorKind.MISSING_FIELD, errorOf(testJson(questions = """[{"options":[]}]""")).kind)
    }
}

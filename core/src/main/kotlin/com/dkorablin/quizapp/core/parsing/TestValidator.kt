package com.dkorablin.quizapp.core.parsing

import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Проверяет JSON-дерево теста по правилам раздела 4 ТЗ и собирает из него [QuizTest].
 *
 * Тип каждого вопроса определяется по содержимому: один правильный вариант — [SingleChoice],
 * два и более — [MultipleChoice], `acceptedAnswers` — [TextAnswer]. Неизвестные поля игнорируются
 * (в том числе `type` и `id` у вопросов и вариантов).
 *
 * При первой найденной ошибке выбрасывается [TestFormatException].
 */
class TestValidator {
    /**
     * @param root корень JSON-документа.
     * @return валидный тест.
     * @throws TestFormatException если файл нарушает правила формата.
     */
    fun validate(root: JsonElement): QuizTest {
        val obj = root as? JsonObject ?: fail(ErrorKind.INVALID_JSON, detail = "root")

        val version = obj.requireInt(F_SCHEMA_VERSION, MIN_SCHEMA_VERSION..Int.MAX_VALUE)
        if (version > SUPPORTED_SCHEMA_VERSION) {
            fail(ErrorKind.UNSUPPORTED_VERSION, F_SCHEMA_VERSION, detail = version.toString())
        }

        val id = obj.requireString(F_ID)
        val title = obj.requireString(F_TITLE, maxLength = MAX_TITLE_LENGTH)
        val description = obj.optionalString(F_DESCRIPTION, maxLength = MAX_DESCRIPTION_LENGTH)
        val timeLimit = obj.requireInt(F_TIME_LIMIT, MIN_TIME_LIMIT_SECONDS..MAX_TIME_LIMIT_SECONDS)
        val passPercent = obj.requireInt(F_PASS_PERCENT, MIN_PASS_PERCENT..MAX_PASS_PERCENT)
        val order = obj.optionalInt(F_ORDER)
        val shuffleQuestions = obj.optionalBoolean(F_SHUFFLE_QUESTIONS) ?: false
        val shuffleOptions = obj.optionalBoolean(F_SHUFFLE_OPTIONS) ?: false
        val showCorrect = obj.optionalBoolean(F_SHOW_CORRECT) ?: false

        val questionsJson = obj.present(F_QUESTIONS) ?: fail(ErrorKind.MISSING_FIELD, F_QUESTIONS)
        val array = questionsJson as? JsonArray ?: fail(ErrorKind.WRONG_TYPE, F_QUESTIONS)
        if (array.size !in MIN_QUESTIONS..MAX_QUESTIONS) {
            fail(ErrorKind.OUT_OF_RANGE, F_QUESTIONS, detail = "$MIN_QUESTIONS..$MAX_QUESTIONS")
        }
        val questions = array.mapIndexed { index, element -> parseQuestion(index + 1, element) }

        return QuizTest(
            id = id,
            title = title,
            description = description,
            timeLimitSeconds = timeLimit,
            passPercent = passPercent,
            order = order,
            shuffleQuestions = shuffleQuestions,
            shuffleOptions = shuffleOptions,
            showCorrectAnswers = showCorrect,
            questions = questions
        )
    }

    private fun parseQuestion(number: Int, element: JsonElement): Question {
        val obj = element as? JsonObject ?: fail(ErrorKind.WRONG_TYPE, F_QUESTIONS, question = number)
        val text = obj.requireString(F_TEXT, question = number)
        val explanation = obj.optionalString(F_EXPLANATION, question = number)

        val options = obj.present(F_OPTIONS)
        val accepted = obj.present(F_ACCEPTED_ANSWERS)
        return when {
            options != null && accepted != null -> fail(ErrorKind.QUESTION_HAS_BOTH_TYPES, question = number)
            options != null -> parseChoice(number, text, explanation, options)
            accepted != null -> parseText(number, text, explanation, obj, accepted)
            else -> fail(ErrorKind.QUESTION_HAS_NO_TYPE, question = number)
        }
    }

    private fun parseChoice(number: Int, text: String, explanation: String?, element: JsonElement): Question {
        val array = element as? JsonArray ?: fail(ErrorKind.WRONG_TYPE, F_OPTIONS, question = number)
        if (array.size < MIN_OPTIONS) fail(ErrorKind.TOO_FEW_OPTIONS, F_OPTIONS, question = number)

        val options = array.mapIndexed { index, item ->
            val optionNumber = index + 1
            val obj = item as? JsonObject ?: fail(ErrorKind.WRONG_TYPE, F_OPTIONS, number, optionNumber)
            QuizOption(
                number = optionNumber,
                text = obj.requireString(F_TEXT, question = number, option = optionNumber),
                isCorrect = obj.optionalBoolean(F_IS_CORRECT, number, optionNumber) ?: false
            )
        }
        return when (options.count { it.isCorrect }) {
            0 -> fail(ErrorKind.NO_CORRECT_OPTION, F_OPTIONS, question = number)
            1 -> SingleChoice(number, text, explanation, options)
            else -> MultipleChoice(number, text, explanation, options)
        }
    }

    private fun parseText(number: Int, text: String, explanation: String?, obj: JsonObject, element: JsonElement): Question {
        val array = element as? JsonArray ?: fail(ErrorKind.WRONG_TYPE, F_ACCEPTED_ANSWERS, question = number)
        val answers = array.map { item ->
            val primitive = item as? JsonPrimitive
            if (primitive == null || !primitive.isString) fail(ErrorKind.WRONG_TYPE, F_ACCEPTED_ANSWERS, question = number)
            primitive.content
        }.filter { it.isNotBlank() }
        if (answers.isEmpty()) fail(ErrorKind.ACCEPTED_ANSWERS_EMPTY, F_ACCEPTED_ANSWERS, question = number)

        return TextAnswer(
            number = number,
            text = text,
            explanation = explanation,
            acceptedAnswers = answers,
            caseSensitive = obj.optionalBoolean(F_CASE_SENSITIVE, number) ?: false,
            placeholder = obj.optionalString(F_PLACEHOLDER, question = number)
        )
    }

    // region Чтение полей

    /** Значение поля или `null`, если поле отсутствует либо равно `null`. */
    private fun JsonObject.present(key: String): JsonElement? = this[key]?.takeUnless { it is JsonNull }

    private fun JsonObject.requireString(key: String, question: Int? = null, option: Int? = null, maxLength: Int? = null): String {
        val element = present(key) ?: fail(ErrorKind.MISSING_FIELD, key, question, option)
        return readString(element, key, question, option, maxLength, allowBlank = false)
    }

    private fun JsonObject.optionalString(key: String, question: Int? = null, maxLength: Int? = null): String? {
        val element = present(key) ?: return null
        return readString(element, key, question, null, maxLength, allowBlank = true)
    }

    private fun readString(element: JsonElement, key: String, question: Int?, option: Int?, maxLength: Int?, allowBlank: Boolean): String {
        val primitive = element as? JsonPrimitive
        if (primitive == null || !primitive.isString) fail(ErrorKind.WRONG_TYPE, key, question, option)
        val value = primitive.content
        if (!allowBlank && value.isBlank()) fail(ErrorKind.EMPTY_VALUE, key, question, option)
        if (maxLength != null && value.length > maxLength) fail(ErrorKind.OUT_OF_RANGE, key, question, option, "1..$maxLength")
        return value
    }

    private fun JsonObject.requireInt(key: String, range: IntRange): Int {
        val element = present(key) ?: fail(ErrorKind.MISSING_FIELD, key)
        return readInt(element, key, range)
    }

    private fun JsonObject.optionalInt(key: String): Int? {
        val element = present(key) ?: return null
        return readInt(element, key, Int.MIN_VALUE..Int.MAX_VALUE)
    }

    private fun readInt(element: JsonElement, key: String, range: IntRange): Int {
        val primitive = element as? JsonPrimitive
        if (primitive == null || primitive.isString) fail(ErrorKind.WRONG_TYPE, key)
        val value = primitive.content.toLongOrNull() ?: fail(ErrorKind.WRONG_TYPE, key)
        if (value !in range.first.toLong()..range.last.toLong()) {
            fail(ErrorKind.OUT_OF_RANGE, key, detail = "${range.first}..${range.last}")
        }
        return value.toInt()
    }

    private fun JsonObject.optionalBoolean(key: String, question: Int? = null, option: Int? = null): Boolean? {
        val element = present(key) ?: return null
        val primitive = element as? JsonPrimitive
        if (primitive == null || primitive.isString) fail(ErrorKind.WRONG_TYPE, key, question, option)
        return when (primitive.content) {
            "true" -> true
            "false" -> false
            else -> fail(ErrorKind.WRONG_TYPE, key, question, option)
        }
    }

    // endregion

    private fun fail(kind: ErrorKind, field: String? = null, question: Int? = null, option: Int? = null, detail: String? = null): Nothing =
        throw TestFormatException(TestFormatError(kind, field, question, option, detail))

    companion object {
        /** Максимальная поддерживаемая версия формата. */
        const val SUPPORTED_SCHEMA_VERSION = 1

        private const val MIN_SCHEMA_VERSION = 1
        private const val MAX_TITLE_LENGTH = 120
        private const val MAX_DESCRIPTION_LENGTH = 1000
        private const val MIN_TIME_LIMIT_SECONDS = 60
        private const val MAX_TIME_LIMIT_SECONDS = 86_400
        private const val MIN_PASS_PERCENT = 1
        private const val MAX_PASS_PERCENT = 100
        private const val MIN_QUESTIONS = 1
        private const val MAX_QUESTIONS = 1000
        private const val MIN_OPTIONS = 2

        // Имена полей общие с TestExporter: разбор и экспорт не должны разойтись.
        internal const val F_SCHEMA_VERSION = "schemaVersion"
        internal const val F_ID = "id"
        internal const val F_TITLE = "title"
        internal const val F_DESCRIPTION = "description"
        internal const val F_TIME_LIMIT = "timeLimitSeconds"
        internal const val F_PASS_PERCENT = "passPercent"
        internal const val F_ORDER = "order"
        internal const val F_SHUFFLE_QUESTIONS = "shuffleQuestions"
        internal const val F_SHUFFLE_OPTIONS = "shuffleOptions"
        internal const val F_SHOW_CORRECT = "showCorrectAnswers"
        internal const val F_QUESTIONS = "questions"
        internal const val F_TEXT = "text"
        internal const val F_OPTIONS = "options"
        internal const val F_IS_CORRECT = "isCorrect"
        internal const val F_ACCEPTED_ANSWERS = "acceptedAnswers"
        internal const val F_CASE_SENSITIVE = "caseSensitive"
        internal const val F_PLACEHOLDER = "placeholder"
        internal const val F_EXPLANATION = "explanation"
    }
}

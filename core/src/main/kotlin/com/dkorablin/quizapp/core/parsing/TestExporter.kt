package com.dkorablin.quizapp.core.parsing

import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Записывает [QuizTest] в формат файла теста. Действие обратно [TestParser]: разбор результата
 * даёт такой же тест.
 *
 * Правила формата здесь не проверяются, этим занимается [TestValidator]. Поэтому черновик с ошибками
 * тоже можно превратить в дерево и передать на проверку.
 */
class TestExporter {
    private val json = Json { prettyPrint = true }

    /**
     * Пустые необязательные поля пропускаются, `isCorrect` и `caseSensitive` пишутся, только если равны `true`.
     *
     * @param test тест для экспорта.
     * @return корень JSON-документа.
     */
    fun toJson(test: QuizTest): JsonObject = buildJsonObject {
        put(TestValidator.F_SCHEMA_VERSION, TestValidator.SUPPORTED_SCHEMA_VERSION)
        put(TestValidator.F_ID, test.id)
        put(TestValidator.F_TITLE, test.title)
        putIfPresent(TestValidator.F_DESCRIPTION, test.description)
        put(TestValidator.F_TIME_LIMIT, test.timeLimitSeconds)
        put(TestValidator.F_PASS_PERCENT, test.passPercent)
        test.order?.let { put(TestValidator.F_ORDER, it) }
        put(TestValidator.F_SHUFFLE_QUESTIONS, test.shuffleQuestions)
        put(TestValidator.F_SHUFFLE_OPTIONS, test.shuffleOptions)
        put(TestValidator.F_SHOW_CORRECT, test.showCorrectAnswers)
        put(TestValidator.F_QUESTIONS, JsonArray(test.questions.map(::questionToJson)))
    }

    /**
     * @param test тест для экспорта.
     * @return содержимое файла: JSON с отступами в UTF-8 без BOM.
     */
    fun toBytes(test: QuizTest): ByteArray = json.encodeToString(JsonElement.serializer(), toJson(test)).toByteArray(Charsets.UTF_8)

    private fun questionToJson(question: Question): JsonObject = buildJsonObject {
        put(TestValidator.F_TEXT, question.text)
        when (question) {
            is SingleChoice -> put(TestValidator.F_OPTIONS, optionsToJson(question.options))
            is MultipleChoice -> put(TestValidator.F_OPTIONS, optionsToJson(question.options))
            is TextAnswer -> {
                putIfPresent(TestValidator.F_PLACEHOLDER, question.placeholder)
                put(TestValidator.F_ACCEPTED_ANSWERS, JsonArray(question.acceptedAnswers.map(::JsonPrimitive)))
                if (question.caseSensitive) put(TestValidator.F_CASE_SENSITIVE, true)
            }
        }
        putIfPresent(TestValidator.F_EXPLANATION, question.explanation)
    }

    private fun optionsToJson(options: List<QuizOption>): JsonArray = JsonArray(
        options.map { option ->
            buildJsonObject {
                put(TestValidator.F_TEXT, option.text)
                if (option.isCorrect) put(TestValidator.F_IS_CORRECT, true)
            }
        }
    )

    private fun JsonObjectBuilder.putIfPresent(key: String, value: String?) {
        if (value != null) put(key, value)
    }
}

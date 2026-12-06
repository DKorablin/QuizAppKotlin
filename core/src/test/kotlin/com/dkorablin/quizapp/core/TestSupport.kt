package com.dkorablin.quizapp.core

import com.dkorablin.quizapp.core.catalog.TestSource
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.core.time.Clock
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/** Управляемые часы для тестов. */
class FakeClock(var nowMillis: Long = 1_000_000L) : Clock {
    override fun elapsedRealtimeMillis(): Long = nowMillis

    fun advanceSeconds(seconds: Long) {
        nowMillis += seconds * 1000
    }
}

/** Источник тестов в памяти. Имя файла, начинающееся с `!`, при открытии даёт [IOException]. */
class InMemoryTestSource(private val files: Map<String, ByteArray>) : TestSource {
    constructor(vararg files: Pair<String, String>) : this(files.associate { it.first to it.second.toByteArray() })

    override fun listFiles(): List<String> = files.keys.toList()

    override fun open(fileName: String): InputStream {
        if (fileName.startsWith("!")) throw IOException("нет доступа")
        return ByteArrayInputStream(files.getValue(fileName))
    }
}

/** Пример теста из ТЗ (раздел 4) с тремя типами вопросов. */
val SAMPLE_JSON = """
{
  "schemaVersion": 1,
  "id": "safety-basics",
  "title": "Основы охраны труда",
  "description": "Вводный тест для новых сотрудников",
  "timeLimitSeconds": 900,
  "passPercent": 70,
  "order": 10,
  "shuffleQuestions": false,
  "shuffleOptions": false,
  "showCorrectAnswers": true,
  "questions": [
    {
      "text": "Какого цвета огнетушитель?",
      "options": [
        { "text": "Красный", "isCorrect": true },
        { "text": "Синий" }
      ],
      "explanation": "По ГОСТ корпус огнетушителя красный."
    },
    {
      "text": "Выберите средства индивидуальной защиты",
      "options": [
        { "text": "Каска", "isCorrect": true },
        { "text": "Перчатки", "isCorrect": true },
        { "text": "Галстук" }
      ]
    },
    {
      "text": "Номер единой службы спасения",
      "placeholder": "Введите номер",
      "acceptedAnswers": ["112"],
      "caseSensitive": false
    }
  ]
}
""".trimIndent()

/** Собирает JSON теста с заданными вопросами и необязательной подменой полей верхнего уровня. */
fun testJson(
    id: String = "t1",
    title: String = "Тест",
    questions: String = """[{"text":"Q","options":[{"text":"A","isCorrect":true},{"text":"B"}]}]""",
    overrides: Map<String, String> = emptyMap()
): String {
    val fields = linkedMapOf(
        "schemaVersion" to "1",
        "id" to "\"$id\"",
        "title" to "\"$title\"",
        "timeLimitSeconds" to "600",
        "passPercent" to "70",
        "questions" to questions
    )
    fields.putAll(overrides)
    return fields.entries.joinToString(prefix = "{", postfix = "}") { "\"${it.key}\":${it.value}" }
}

fun single(number: Int, correct: Int, count: Int = 3) = SingleChoice(
    number,
    "Вопрос $number",
    null,
    (1..count).map { QuizOption(it, "Вариант $it", it == correct) }
)

fun multiple(number: Int, correct: Set<Int>, count: Int = 4) = MultipleChoice(
    number,
    "Вопрос $number",
    null,
    (1..count).map { QuizOption(it, "Вариант $it", it in correct) }
)

fun text(number: Int, vararg accepted: String, caseSensitive: Boolean = false) =
    TextAnswer(number, "Вопрос $number", null, accepted.toList(), caseSensitive, null)

fun quiz(
    vararg questions: com.dkorablin.quizapp.core.model.Question,
    timeLimitSeconds: Int = 600,
    passPercent: Int = 70,
    shuffleQuestions: Boolean = false,
    shuffleOptions: Boolean = false
) = QuizTest(
    id = "id",
    title = "Название",
    description = null,
    timeLimitSeconds = timeLimitSeconds,
    passPercent = passPercent,
    order = null,
    shuffleQuestions = shuffleQuestions,
    shuffleOptions = shuffleOptions,
    showCorrectAnswers = true,
    questions = questions.toList()
)

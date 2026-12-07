package com.dkorablin.quizapp.core.parsing

import com.dkorablin.quizapp.core.FakeClock
import com.dkorablin.quizapp.core.session.TestSession
import com.dkorablin.quizapp.core.testJson
import java.time.Duration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTimeoutPreemptively
import org.junit.jupiter.api.Test

/** Проверка требования производительности: тест на 1000 вопросов открывается меньше чем за секунду. */
class LargeTestParsingTest {
    @Test
    fun `тест на 1000 вопросов разбирается и запускается быстрее секунды`() {
        val question = """{"text":"Вопрос","options":[{"text":"А","isCorrect":true},{"text":"Б"},{"text":"В"},{"text":"Г"}]}"""
        val json = testJson(questions = List(QUESTION_COUNT) { question }.joinToString(prefix = "[", postfix = "]"))

        assertTimeoutPreemptively(Duration.ofSeconds(1)) {
            val test = TestParser().parse(json.toByteArray())
            val session = TestSession(test, FakeClock())
            assertEquals(QUESTION_COUNT, session.size)
        }
    }

    private companion object {
        const val QUESTION_COUNT = 1000
    }
}

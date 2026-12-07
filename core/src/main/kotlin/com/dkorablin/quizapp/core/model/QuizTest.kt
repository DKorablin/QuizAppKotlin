package com.dkorablin.quizapp.core.model

/**
 * Тест, загруженный из JSON-файла и прошедший валидацию.
 *
 * Количество вопросов не хранится отдельным полем, а считается по списку [questions] (FR-3).
 */
data class QuizTest(
    val id: String,
    val title: String,
    val description: String?,
    val timeLimitSeconds: Int,
    val passPercent: Int,
    val order: Int?,
    val shuffleQuestions: Boolean,
    val shuffleOptions: Boolean,
    val showCorrectAnswers: Boolean,
    val questions: List<Question>
) {
    /** Количество вопросов в тесте. */
    val questionCount: Int get() = questions.size
}

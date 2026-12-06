package com.dkorablin.quizapp.core.model

/**
 * Вариант ответа.
 *
 * @property number исходный номер варианта в файле теста (нумерация с 1). По нему ответы связываются
 * с вариантами при перемешивании и на него ссылаются сообщения об ошибках.
 */
data class QuizOption(val number: Int, val text: String, val isCorrect: Boolean)

/**
 * Вопрос теста. Тип определяется один раз при разборе JSON, поэтому компилятор требует
 * обработать все три варианта в каждом `when`.
 */
sealed interface Question {
    /** Исходный номер вопроса в файле теста (нумерация с 1). */
    val number: Int

    /** Текст вопроса, переносы строк сохраняются. */
    val text: String

    /** Пояснение, которое показывается на экране результата. */
    val explanation: String?
}

/** Вопрос с выбором одного варианта (radioBox): ровно один правильный вариант. */
data class SingleChoice(
    override val number: Int,
    override val text: String,
    override val explanation: String?,
    val options: List<QuizOption>
) : Question {
    /** Единственный правильный вариант. */
    val correctOption: QuizOption get() = options.first { it.isCorrect }
}

/** Вопрос с выбором нескольких вариантов (checkBox): два и более правильных варианта. */
data class MultipleChoice(
    override val number: Int,
    override val text: String,
    override val explanation: String?,
    val options: List<QuizOption>
) : Question {
    /** Номера правильных вариантов. */
    val correctNumbers: Set<Int> get() = options.filter { it.isCorrect }.map { it.number }.toSet()
}

/** Вопрос со свободным вводом текста (textBox). */
data class TextAnswer(
    override val number: Int,
    override val text: String,
    override val explanation: String?,
    val acceptedAnswers: List<String>,
    val caseSensitive: Boolean,
    val placeholder: String?
) : Question

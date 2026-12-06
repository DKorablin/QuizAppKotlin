package com.dkorablin.quizapp.core.model

/** Ответ пользователя на вопрос. */
sealed interface Answer {
    /**
     * Выбранные варианты для radioBox и checkBox.
     *
     * @property optionNumbers исходные номера выбранных вариантов (см. [QuizOption.number]).
     */
    data class Choice(val optionNumbers: Set<Int>) : Answer

    /** Введённый текст для textBox. */
    data class Text(val text: String) : Answer
}

/** Ответ считается данным, если выбран хотя бы один вариант или текст не пуст после удаления пробелов. */
val Answer.isGiven: Boolean
    get() = when (this) {
        is Answer.Choice -> optionNumbers.isNotEmpty()
        is Answer.Text -> text.isNotBlank()
    }

package com.dkorablin.quizapp.data.repository

import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.data.db.dao.QuestionWithAnswers
import com.dkorablin.quizapp.data.db.entity.AcceptedAnswerEntity
import com.dkorablin.quizapp.data.db.entity.OptionEntity
import com.dkorablin.quizapp.data.db.entity.QuestionEntity
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.TestEntity

/** Собирает из записей базы модель теста, с которой работают `TestSession` и `ScoringService`. */
fun TestEntity.toQuizTest(questions: List<QuestionWithAnswers>): QuizTest = QuizTest(
    id = externalId,
    title = title,
    description = description,
    timeLimitSeconds = timeLimitSeconds,
    passPercent = passPercent,
    order = sortOrder,
    shuffleQuestions = shuffleQuestions,
    shuffleOptions = shuffleOptions,
    showCorrectAnswers = showCorrectAnswers,
    questions = questions.sortedBy { it.question.position }.map { it.toQuestion() }
)

/** Преобразует вопрос из базы в модель. Номером вопроса и варианта служит `position`. */
fun QuestionWithAnswers.toQuestion(): Question = when (type.code) {
    QuestionTypeCode.RADIO_BOX -> SingleChoice(question.position, question.text, question.explanation, sortedOptions())
    QuestionTypeCode.CHECK_BOX -> MultipleChoice(question.position, question.text, question.explanation, sortedOptions())
    QuestionTypeCode.TEXT_BOX -> TextAnswer(
        number = question.position,
        text = question.text,
        explanation = question.explanation,
        acceptedAnswers = acceptedAnswers.sortedBy { it.position }.map { it.text },
        caseSensitive = question.caseSensitive,
        placeholder = question.placeholder
    )
}

/** Тип вопроса для столбца `Questions.TypeId`. */
val Question.typeCode: QuestionTypeCode
    get() = when (this) {
        is SingleChoice -> QuestionTypeCode.RADIO_BOX
        is MultipleChoice -> QuestionTypeCode.CHECK_BOX
        is TextAnswer -> QuestionTypeCode.TEXT_BOX
    }

/** Запись вопроса для теста [testId] с типом [typeId]. */
fun Question.toEntity(testId: Long, typeId: Long): QuestionEntity {
    val textAnswer = this as? TextAnswer
    return QuestionEntity(
        testId = testId,
        typeId = typeId,
        position = number,
        text = text,
        explanation = explanation,
        caseSensitive = textAnswer?.caseSensitive ?: false,
        placeholder = textAnswer?.placeholder
    )
}

/** Записи вариантов вопроса [questionId]; у textBox список пуст. */
fun Question.toOptionEntities(questionId: Long): List<OptionEntity> {
    val options = when (this) {
        is SingleChoice -> options
        is MultipleChoice -> options
        is TextAnswer -> emptyList()
    }
    return options.map { OptionEntity(questionId = questionId, position = it.number, text = it.text, isCorrect = it.isCorrect) }
}

/** Записи допустимых ответов вопроса [questionId]; заполнены только у textBox. */
fun Question.toAcceptedAnswerEntities(questionId: Long): List<AcceptedAnswerEntity> =
    (this as? TextAnswer)?.acceptedAnswers.orEmpty().mapIndexed { index, answer ->
        AcceptedAnswerEntity(questionId = questionId, position = index + 1, text = answer)
    }

private fun QuestionWithAnswers.sortedOptions(): List<QuizOption> =
    options.sortedBy { it.position }.map { QuizOption(it.position, it.text, it.isCorrect) }

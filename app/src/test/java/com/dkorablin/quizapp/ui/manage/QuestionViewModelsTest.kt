package com.dkorablin.quizapp.ui.manage

import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.data.db.dao.QuestionWithAnswers
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.QuestionTypeEntity
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.QuestionRepository
import com.dkorablin.quizapp.data.repository.toAcceptedAnswerEntities
import com.dkorablin.quizapp.data.repository.toEntity
import com.dkorablin.quizapp.data.repository.toOptionEntities
import com.dkorablin.quizapp.data.repository.typeCode
import com.dkorablin.quizapp.ui.references.QuestionInfo
import com.dkorablin.quizapp.ui.references.ReferenceItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Проверяет список вопросов и форму вопроса. */
@OptIn(ExperimentalCoroutinesApi::class)
class QuestionViewModelsTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeQuestions()

    private class FakeQuestions : QuestionRepository {
        val saved = mutableListOf<Triple<Long, Long, Question>>()
        var answer: suspend () -> ChangeResult = { ChangeResult.DONE }
        var findFails = false

        override fun observeByTest(testId: Long): Flow<List<QuestionWithAnswers>> = flowOf(
            if (testId != TEST_ID) {
                emptyList()
            } else {
                QUESTIONS.map {
                    val entity = it.toEntity(testId, typeId = 1).copy(id = it.number * 10L)
                    val type = QuestionTypeEntity(1, it.typeCode, "")
                    QuestionWithAnswers(entity, type, it.toOptionEntities(entity.id), it.toAcceptedAnswerEntities(entity.id))
                }
            }
        )

        override suspend fun find(id: Long): Question? {
            check(!findFails) { "база недоступна" }
            return QUESTIONS.find { it.number * 10L == id }
        }

        override suspend fun save(testId: Long, id: Long, question: Question): ChangeResult {
            saved += Triple(testId, id, question)
            return answer()
        }

        override suspend fun delete(id: Long): ChangeResult = ChangeResult.IN_USE
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `в списке видны номер, тип и количество ответов`() = runTest(dispatcher) {
        val viewModel = QuestionsViewModel(repository, TEST_ID)
        assertEquals(
            listOf(
                ReferenceItem(10, "1. Один", question = QuestionInfo(QuestionTypeCode.RADIO_BOX, 2)),
                ReferenceItem(20, "2. Несколько", question = QuestionInfo(QuestionTypeCode.CHECK_BOX, 3)),
                ReferenceItem(30, "3. Ввод", question = QuestionInfo(QuestionTypeCode.TEXT_BOX, 1))
            ),
            viewModel.state.value.items
        )
        viewModel.delete(10)
        assertEquals(ChangeResult.IN_USE, viewModel.deleteResults.first())
    }

    @Test
    fun `вопрос каждого типа открывается и сохраняется без потерь`() {
        QUESTIONS.forEach { question ->
            val id = question.number * 10L
            val viewModel = open(id)
            viewModel.save()
            val (testId, savedId, saved) = repository.saved.last()
            assertEquals(TEST_ID to id, testId to savedId)
            assertEquals(question.toForm(), saved.toForm())
        }
    }

    @Test
    fun `новый вопрос сохраняется с очищенными полями`() = runTest(dispatcher) {
        val viewModel = open(0)
        assertFalse(viewModel.state.value.isBusy)
        viewModel.edit { copy(text = " Вопрос ", explanation = " \n ") }
        viewModel.edit { withAnswer(null, YES).withAnswer(null, NO) }
        viewModel.save()
        assertEquals(ChangeResult.DONE, viewModel.results.first())
        val expected = SingleChoice(0, "Вопрос", null, listOf(QuizOption(1, "Да", true), QuizOption(2, "Нет", false)))
        assertEquals(Triple(TEST_ID, 0L, expected as Question), repository.saved.single())
    }

    @Test
    fun `ошибки видны после попытки сохранить и исчезают по мере исправления`() {
        val viewModel = open(0)
        assertTrue(viewModel.state.value.errors.isEmpty())
        viewModel.save()
        assertEquals(setOf(QuestionFormError.TEXT, QuestionFormError.TOO_FEW_OPTIONS), viewModel.state.value.errors)
        viewModel.edit { copy(text = "Вопрос", options = listOf(YES, NO)) }
        assertTrue(viewModel.state.value.errors.isEmpty())
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun `число правильных вариантов соответствует типу`() {
        val radio = QuestionForm(text = "Вопрос", options = listOf(YES, NO))
        assertEquals(emptySet<QuestionFormError>(), radio.findErrors())
        listOf(listOf(NO, NO), listOf(YES, YES)).forEach {
            assertEquals(setOf(QuestionFormError.NOT_ONE_CORRECT), radio.copy(options = it).findErrors())
        }
        val check = radio.copy(type = QuestionTypeCode.CHECK_BOX)
        assertEquals(setOf(QuestionFormError.TOO_FEW_CORRECT), check.findErrors())
        assertEquals(emptySet<QuestionFormError>(), check.copy(options = listOf(YES, YES)).findErrors())
        val text = radio.copy(type = QuestionTypeCode.TEXT_BOX)
        assertEquals(setOf(QuestionFormError.NO_ACCEPTED_ANSWERS), text.findErrors())
        assertEquals(emptySet<QuestionFormError>(), text.withAnswer(null, YES).findErrors())
    }

    @Test
    fun `варианты добавляются, изменяются и удаляются`() {
        val radio = QuestionForm().withAnswer(null, YES).withAnswer(null, NO.copy(isCorrect = true))
        // В вопросе с одним ответом правильным остаётся последний отмеченный вариант.
        assertEquals(listOf(false, true), radio.options.map { it.isCorrect })
        assertEquals(listOf(YES, NO), radio.withAnswer(0, YES).options)
        assertEquals(listOf("Да"), radio.withoutAnswer(1).options.map { it.text })

        val check = QuestionForm(type = QuestionTypeCode.CHECK_BOX).withAnswer(null, YES).withAnswer(null, YES)
        assertEquals(listOf(YES, YES), check.options)
    }

    @Test
    fun `смена типа не теряет введённые ответы`() {
        val form = QuestionForm(options = listOf(YES, NO)).copy(type = QuestionTypeCode.TEXT_BOX).withAnswer(null, YES)
        assertEquals(listOf(YES), form.answers)
        assertEquals(listOf(YES, NO), form.copy(type = QuestionTypeCode.RADIO_BOX).answers)
    }

    @Test
    fun `если вопрос не прочитан, сохранить форму нельзя`() = runTest(dispatcher) {
        val missing = open(99)
        assertEquals(ChangeResult.NOT_FOUND, missing.results.first())
        repository.findFails = true
        val failed = open(10)
        assertEquals(ChangeResult.FAILED, failed.results.first())
        listOf(missing, failed).forEach {
            it.edit { copy(text = "Вопрос", options = listOf(YES, NO)) }
            it.save()
        }
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun `повторное нажатие игнорируется, после отказа форма доступна`() = runTest(dispatcher) {
        val answer = CompletableDeferred<ChangeResult>()
        repository.answer = { answer.await() }
        val viewModel = open(10)
        repeat(2) { viewModel.save() }
        assertEquals(1, repository.saved.size)
        answer.complete(ChangeResult.DENIED)
        assertEquals(ChangeResult.DENIED, viewModel.results.first())
        assertFalse(viewModel.state.value.isBusy)
    }

    private fun open(id: Long) = QuestionEditViewModel(repository, TEST_ID, id)

    private companion object {
        const val TEST_ID = 5L
        val YES = AnswerItem("Да", isCorrect = true)
        val NO = AnswerItem("Нет", isCorrect = false)
        val QUESTIONS = listOf(
            SingleChoice(1, "Один", "Пояснение", listOf(QuizOption(1, "Да", true), QuizOption(2, "Нет", false))),
            MultipleChoice(2, "Несколько", null, listOf(QuizOption(1, "А", true), QuizOption(2, "Б", true), QuizOption(3, "В", false))),
            TextAnswer(3, "Ввод", null, listOf("val"), caseSensitive = true, placeholder = "Слово")
        )
    }
}

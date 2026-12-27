package com.dkorablin.quizapp.ui.list

import com.dkorablin.quizapp.SessionHolder
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.time.Clock
import com.dkorablin.quizapp.data.db.dao.TestSummary
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.db.entity.UserRole
import com.dkorablin.quizapp.data.repository.TestRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Проверяет загрузку списка, раскрытие описания и запуск сессии. */
@OptIn(ExperimentalCoroutinesApi::class)
class TestListViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val holder = SessionHolder(Clock { 0L })
    private val repository = FakeRepository()

    private class FakeRepository : TestRepository {
        val tests = MutableStateFlow(emptyList<TestSummary>())
        var listFails = false
        var load: suspend (Long) -> QuizTest? = { null }

        override fun observePublished(): Flow<List<TestSummary>> = if (listFails) flow { error("база недоступна") } else tests

        override suspend fun loadForRun(testId: Long): QuizTest? = load(testId)
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `список показывает тесты и обновляется вместе с базой`() {
        repository.tests.value = listOf(summary(1))
        val viewModel = createViewModel()
        assertFalse(viewModel.state.value.isLoading)
        assertEquals(listOf(1L), viewModel.state.value.items.map { it.id })

        repository.tests.value = listOf(summary(1), summary(2))
        assertEquals(listOf(1L, 2L), viewModel.state.value.items.map { it.id })
    }

    @Test
    fun `пустая база даёт пустое состояние`() {
        assertTrue(createViewModel().state.value.isEmpty)
    }

    @Test
    fun `сбой базы не роняет приложение, повтор загружает список`() {
        repository.listFails = true
        val viewModel = createViewModel()
        assertTrue(viewModel.state.value.loadFailed)
        assertFalse(viewModel.state.value.isLoading)

        repository.listFails = false
        repository.tests.value = listOf(summary(1))
        viewModel.load()
        assertFalse(viewModel.state.value.loadFailed)
        assertEquals(1, viewModel.state.value.items.size)
    }

    @Test
    fun `описание раскрывается и сворачивается`() {
        repository.tests.value = listOf(summary(1))
        val viewModel = createViewModel()
        viewModel.toggleDescription(1)
        assertTrue(viewModel.state.value.items.single().expanded)
        viewModel.toggleDescription(1)
        assertFalse(viewModel.state.value.items.single().expanded)
    }

    @Test
    fun `старт создаёт сессию и открывает экран теста`() = runTest(dispatcher) {
        repository.load = { id -> quiz.takeIf { id == 1L } }
        val viewModel = createViewModel()
        viewModel.startTest(1)
        assertEquals(TestListEvent.OpenRun, viewModel.events.first())
        assertEquals(quiz, holder.current?.test)
    }

    @Test
    fun `недоступный тест и сбой чтения дают сообщение без сессии`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        viewModel.startTest(1)
        assertEquals(TestListEvent.StartFailed, viewModel.events.first())

        repository.load = { error("база недоступна") }
        viewModel.startTest(1)
        assertEquals(TestListEvent.StartFailed, viewModel.events.first())
        assertNull(holder.current)
    }

    @Test
    fun `повторное нажатие во время загрузки игнорируется`() {
        val loaded = CompletableDeferred<QuizTest?>()
        var calls = 0
        repository.load = {
            calls++
            loaded.await()
        }
        val viewModel = createViewModel()
        viewModel.startTest(1)
        viewModel.startTest(1)
        loaded.complete(quiz)
        assertEquals(1, calls)
    }

    @Test
    fun `ведение тестов доступно преподавателю и администратору`() {
        val viewModel = createViewModel()
        assertFalse(viewModel.canManageTests)
        val allowed = UserRole.entries.filter {
            holder.login(CurrentUser(1, "user", "Пользователь", it))
            viewModel.canManageTests
        }
        assertEquals(setOf(UserRole.TEACHER, UserRole.ADMIN), allowed.toSet())
    }

    private fun createViewModel() = TestListViewModel(repository, holder)

    private fun summary(id: Long) = TestSummary(
        test = TestEntity(
            id = id,
            externalId = "test-$id",
            topicId = 1,
            authorId = 1,
            title = "Тест $id",
            description = "Описание",
            timeLimitSeconds = 600,
            passPercent = 70,
            sortOrder = null,
            shuffleQuestions = false,
            shuffleOptions = false,
            showCorrectAnswers = true,
            status = TestStatus.PUBLISHED,
            createdAt = 0,
            updatedAt = 0
        ),
        topicName = "Тема",
        questionCount = 1
    )

    private val quiz = QuizTest(
        id = "test-1",
        title = "Тест 1",
        description = null,
        timeLimitSeconds = 600,
        passPercent = 70,
        order = null,
        shuffleQuestions = false,
        shuffleOptions = false,
        showCorrectAnswers = true,
        questions = listOf(SingleChoice(1, "Вопрос", null, listOf(QuizOption(1, "Да", true), QuizOption(2, "Нет", false))))
    )
}

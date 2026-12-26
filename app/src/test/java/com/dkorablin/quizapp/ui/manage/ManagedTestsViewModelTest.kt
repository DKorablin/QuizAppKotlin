package com.dkorablin.quizapp.ui.manage

import com.dkorablin.quizapp.data.db.dao.TestSummary
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.TestManagementRepository
import com.dkorablin.quizapp.data.repository.TestSaveResult
import com.dkorablin.quizapp.data.repository.TestSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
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

/** Проверяет фильтр по теме, удаление и обработку сбоев в списке тестов преподавателя. */
@OptIn(ExperimentalCoroutinesApi::class)
class ManagedTestsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeRepository()

    private class FakeRepository : TestManagementRepository {
        val tests = MutableStateFlow(listOf(summary(1, KOTLIN), summary(2, HTML), summary(3, KOTLIN)))
        var listFails = false
        var deleteFails = false

        override fun observeEditable(): Flow<List<TestSummary>> = if (listFails) flow { error("база недоступна") } else tests

        override suspend fun find(id: Long): TestEntity? = null

        override suspend fun save(id: Long, settings: TestSettings): TestSaveResult = TestSaveResult(ChangeResult.DONE)

        override suspend fun delete(id: Long): ChangeResult {
            check(!deleteFails) { "база недоступна" }
            tests.update { list -> list.filter { it.test.id != id } }
            return ChangeResult.DONE
        }
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `фильтр содержит только темы тестов и ограничивает список`() {
        val viewModel = ManagedTestsViewModel(repository)
        assertEquals(listOf(HTML, KOTLIN), viewModel.state.value.topics)
        assertEquals(listOf(1L, 2L, 3L), shownIds(viewModel))

        viewModel.setTopic(KOTLIN.id)
        assertEquals(listOf(1L, 3L), shownIds(viewModel))
        assertEquals(listOf(HTML, KOTLIN), viewModel.state.value.topics)

        viewModel.setTopic(null)
        assertEquals(listOf(1L, 2L, 3L), shownIds(viewModel))
    }

    @Test
    fun `фильтр сохраняется при удалении и сбрасывается, когда тема опустела`() = runTest(dispatcher) {
        val viewModel = ManagedTestsViewModel(repository)
        viewModel.setTopic(KOTLIN.id)
        viewModel.delete(1)
        assertEquals(ChangeResult.DONE, viewModel.deleteResults.first())
        assertEquals(listOf(3L), shownIds(viewModel))

        viewModel.delete(3)
        assertNull(viewModel.state.value.topicId)
        assertEquals(listOf(2L), shownIds(viewModel))
        viewModel.delete(2)
        assertTrue(viewModel.state.value.isEmpty)
    }

    @Test
    fun `сбои показываются сообщением, повтор загружает список с прежним фильтром`() = runTest(dispatcher) {
        val viewModel = ManagedTestsViewModel(repository)
        viewModel.setTopic(HTML.id)
        repository.deleteFails = true
        viewModel.delete(1)
        assertEquals(ChangeResult.FAILED, viewModel.deleteResults.first())

        repository.listFails = true
        viewModel.load()
        assertTrue(viewModel.state.value.loadFailed)
        assertFalse(viewModel.state.value.isEmpty)

        repository.listFails = false
        viewModel.load()
        assertFalse(viewModel.state.value.loadFailed)
        assertEquals(listOf(2L), shownIds(viewModel))
    }

    private fun shownIds(viewModel: ManagedTestsViewModel) = viewModel.state.value.tests.map { it.test.id }

    private companion object {
        val KOTLIN = TopicFilter(1, "Kotlin")
        val HTML = TopicFilter(2, "HTML")

        fun summary(id: Long, topic: TopicFilter) = TestSummary(
            test = TestEntity(
                id = id,
                externalId = "test-$id",
                topicId = topic.id,
                authorId = 1,
                title = "Тест $id",
                description = null,
                timeLimitSeconds = 600,
                passPercent = 70,
                sortOrder = null,
                shuffleQuestions = false,
                shuffleOptions = false,
                showCorrectAnswers = true,
                status = TestStatus.DRAFT,
                createdAt = 0,
                updatedAt = 0
            ),
            topicName = topic.name,
            questionCount = 0
        )
    }
}

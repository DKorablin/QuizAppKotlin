package com.dkorablin.quizapp.ui.references

import com.dkorablin.quizapp.data.db.dao.TopicDetails
import com.dkorablin.quizapp.data.db.entity.LanguageEntity
import com.dkorablin.quizapp.data.db.entity.TopicEntity
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.LanguageRepository
import com.dkorablin.quizapp.data.repository.TopicRepository
import com.dkorablin.quizapp.ui.common.NameError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Проверяет список и форму тем. */
@OptIn(ExperimentalCoroutinesApi::class)
class TopicViewModelsTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val topics = FakeTopics()
    private val languages = FakeLanguages()

    private class FakeTopics : TopicRepository {
        val list = MutableStateFlow(listOf(TopicDetails(TopicEntity(5, 1, "Основы"), "Kotlin", 2)))
        val saved = mutableListOf<TopicEntity>()
        var answer: suspend () -> ChangeResult = { ChangeResult.DONE }

        override fun observeAll(): Flow<List<TopicDetails>> = list

        override suspend fun find(id: Long): TopicEntity? = list.value.find { it.topic.id == id }?.topic

        override suspend fun save(topic: TopicEntity): ChangeResult {
            saved += topic
            return answer()
        }

        override suspend fun delete(id: Long): ChangeResult = answer()
    }

    private class FakeLanguages : LanguageRepository {
        val all = listOf(LanguageEntity(2, "HTML"), LanguageEntity(1, "Kotlin"))
        var fails = false

        override fun observeAll(): Flow<List<LanguageEntity>> = if (fails) flow { error("база недоступна") } else flowOf(all)

        override suspend fun find(id: Long): LanguageEntity? = null

        override suspend fun save(language: LanguageEntity): ChangeResult = ChangeResult.DONE

        override suspend fun delete(id: Long): ChangeResult = ChangeResult.DONE
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `в списке видны язык и количество тестов, итог удаления приходит событием`() = runTest(dispatcher) {
        val viewModel = TopicsViewModel(topics)
        assertEquals(listOf(ReferenceItem(5, "Основы", TopicInfo("Kotlin", 2))), viewModel.state.value.items)
        topics.answer = { ChangeResult.IN_USE }
        viewModel.delete(5)
        assertEquals(ChangeResult.IN_USE, viewModel.deleteResults.first())
    }

    @Test
    fun `новая тема по умолчанию без языка`() = runTest(dispatcher) {
        val viewModel = edit(0)
        assertEquals(TopicEditState(languages = languages.all, isBusy = false), viewModel.state.value)
        viewModel.setName(" Общие   вопросы ")
        viewModel.save()
        assertEquals(ChangeResult.DONE, viewModel.results.first())
        assertEquals(listOf(TopicEntity(0, null, "Общие вопросы")), topics.saved)
    }

    @Test
    fun `у существующей темы меняются название и язык`() {
        val viewModel = edit(5)
        assertEquals("Основы", viewModel.state.value.name)
        assertEquals(1L, viewModel.state.value.languageId)
        viewModel.setName("Разметка")
        viewModel.setLanguage(2)
        viewModel.save()
        assertEquals(listOf(TopicEntity(5, 2, "Разметка")), topics.saved)
    }

    @Test
    fun `пустое название не сохраняется, ошибка повтора исчезает при смене языка`() {
        val viewModel = edit(0)
        viewModel.save()
        assertEquals(NameError.EMPTY, viewModel.state.value.nameError)
        assertTrue(topics.saved.isEmpty())

        topics.answer = { ChangeResult.DUPLICATE }
        viewModel.setName("Основы")
        viewModel.save()
        assertEquals(NameError.DUPLICATE, viewModel.state.value.nameError)
        viewModel.setLanguage(2)
        assertEquals(null, viewModel.state.value.nameError)
    }

    @Test
    fun `если данные не прочитаны, сохранить форму нельзя`() = runTest(dispatcher) {
        val missing = edit(9)
        assertEquals(ChangeResult.NOT_FOUND, missing.results.first())
        languages.fails = true
        val failed = edit(5)
        assertEquals(ChangeResult.FAILED, failed.results.first())
        listOf(missing, failed).forEach {
            it.setName("Тема")
            it.save()
        }
        assertTrue(topics.saved.isEmpty())
    }

    @Test
    fun `повторное нажатие во время сохранения игнорируется`() {
        val answer = CompletableDeferred<ChangeResult>()
        topics.answer = { answer.await() }
        val viewModel = edit(5)
        repeat(2) { viewModel.save() }
        assertEquals(1, topics.saved.size)
        answer.complete(ChangeResult.DONE)
    }

    private fun edit(id: Long) = TopicEditViewModel(topics, languages, id)
}

package com.dkorablin.quizapp.ui.references

import com.dkorablin.quizapp.data.db.entity.LanguageEntity
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.LanguageRepository
import com.dkorablin.quizapp.ui.common.NameError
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Проверяет список и форму языков. */
@OptIn(ExperimentalCoroutinesApi::class)
class LanguageViewModelsTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeRepository()

    private class FakeRepository : LanguageRepository {
        val languages = MutableStateFlow(listOf(LanguageEntity(1, "Kotlin")))
        val saved = mutableListOf<LanguageEntity>()
        var listFails = false
        var answer: suspend () -> ChangeResult = { ChangeResult.DONE }

        override fun observeAll(): Flow<List<LanguageEntity>> = if (listFails) flow { error("база недоступна") } else languages

        override suspend fun find(id: Long): LanguageEntity? = languages.value.find { it.id == id }

        override suspend fun save(language: LanguageEntity): ChangeResult {
            saved += language
            return answer()
        }

        override suspend fun delete(id: Long): ChangeResult = answer()
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `список обновляется вместе с базой`() {
        val viewModel = LanguagesViewModel(repository)
        assertEquals(listOf(ReferenceItem(1, "Kotlin")), viewModel.state.value.items)
        repository.languages.value = emptyList()
        assertTrue(viewModel.state.value.isEmpty)
    }

    @Test
    fun `после сбоя список загружается повторно`() {
        repository.listFails = true
        val viewModel = LanguagesViewModel(repository)
        assertTrue(viewModel.state.value.loadFailed)
        repository.listFails = false
        viewModel.load()
        assertEquals(1, viewModel.state.value.items.size)
    }

    @Test
    fun `итог удаления и сбой приходят событием`() = runTest(dispatcher) {
        val viewModel = LanguagesViewModel(repository)
        repository.answer = { ChangeResult.IN_USE }
        viewModel.delete(1)
        assertEquals(ChangeResult.IN_USE, viewModel.deleteResults.first())
        repository.answer = { error("база недоступна") }
        viewModel.delete(1)
        assertEquals(ChangeResult.FAILED, viewModel.deleteResults.first())
    }

    @Test
    fun `новый язык сохраняется без лишних пробелов`() = runTest(dispatcher) {
        val viewModel = LanguageEditViewModel(repository, 0)
        viewModel.setName("  Visual   Basic ")
        viewModel.save()
        assertEquals(ChangeResult.DONE, viewModel.results.first())
        assertEquals(listOf(LanguageEntity(0, "Visual Basic")), repository.saved)
    }

    @Test
    fun `существующий язык загружается и сохраняется под своим номером`() {
        val viewModel = LanguageEditViewModel(repository, 1)
        assertEquals(LanguageEditState(name = "Kotlin"), viewModel.state.value)
        viewModel.setName("Kotlin 2")
        viewModel.save()
        assertEquals(listOf(LanguageEntity(1, "Kotlin 2")), repository.saved)
    }

    @Test
    fun `удалённый язык не открывается`() = runTest(dispatcher) {
        assertEquals(ChangeResult.NOT_FOUND, LanguageEditViewModel(repository, 9).results.first())
    }

    @Test
    fun `пустое название не сохраняется, повтор показан у поля до правки`() {
        val viewModel = LanguageEditViewModel(repository, 0)
        viewModel.setName("   ")
        viewModel.save()
        assertEquals(NameError.EMPTY, viewModel.state.value.nameError)
        assertTrue(repository.saved.isEmpty())

        repository.answer = { ChangeResult.DUPLICATE }
        viewModel.setName("Kotlin")
        viewModel.save()
        assertEquals(LanguageEditState("Kotlin", NameError.DUPLICATE), viewModel.state.value)
        viewModel.setName("Kotlin 2")
        assertEquals(LanguageEditState("Kotlin 2"), viewModel.state.value)
    }

    @Test
    fun `повторное нажатие во время сохранения игнорируется`() {
        val answer = CompletableDeferred<ChangeResult>()
        repository.answer = { answer.await() }
        val viewModel = LanguageEditViewModel(repository, 0)
        viewModel.setName("Rust")
        repeat(2) { viewModel.save() }
        assertTrue(viewModel.state.value.isBusy)
        assertEquals(1, repository.saved.size)
        answer.complete(ChangeResult.DONE)
        assertEquals(LanguageEditState("Rust"), viewModel.state.value)
    }
}

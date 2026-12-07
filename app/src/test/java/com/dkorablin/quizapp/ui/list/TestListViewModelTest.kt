package com.dkorablin.quizapp.ui.list

import com.dkorablin.quizapp.SessionHolder
import com.dkorablin.quizapp.core.catalog.TestCatalog
import com.dkorablin.quizapp.core.catalog.TestSource
import com.dkorablin.quizapp.core.time.Clock
import java.io.ByteArrayInputStream
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Проверяет загрузку списка, раскрытие описания и запуск сессии. */
@OptIn(ExperimentalCoroutinesApi::class)
class TestListViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val holder = SessionHolder(Clock { 0L })

    private class MapSource(private val files: Map<String, String>) : TestSource {
        override fun listFiles(): List<String> = files.keys.toList()

        override fun open(fileName: String): InputStream = ByteArrayInputStream(files.getValue(fileName).toByteArray())
    }

    private class FailingSource : TestSource {
        override fun listFiles(): List<String> = error("каталог недоступен")

        override fun open(fileName: String): InputStream = error("не должно вызываться")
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
    fun `корректные и повреждённые файлы попадают в список`() {
        val viewModel = createViewModel(mapOf("a.json" to validJson("a", "Первый"), "b.json" to "{ не json"))
        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertFalse(state.isEmpty)
        assertEquals(2, state.items.size)
        assertTrue(state.items[0] is TestListItem.Test)
        assertTrue(state.items[1] is TestListItem.Corrupted)
    }

    @Test
    fun `пустой каталог даёт пустое состояние`() {
        val viewModel = createViewModel(emptyMap())
        assertTrue(viewModel.state.value.isEmpty)
    }

    @Test
    fun `сбой источника не роняет приложение и показывает повтор`() {
        val viewModel = TestListViewModel(TestCatalog(FailingSource()), holder, dispatcher)
        val state = viewModel.state.value
        assertTrue(state.loadFailed)
        assertFalse(state.isLoading)
    }

    @Test
    fun `описание раскрывается и сворачивается`() {
        val viewModel = createViewModel(mapOf("a.json" to validJson("a", "Первый")))
        viewModel.toggleDescription("a.json")
        assertTrue((viewModel.state.value.items.single() as TestListItem.Test).expanded)
        viewModel.toggleDescription("a.json")
        assertFalse((viewModel.state.value.items.single() as TestListItem.Test).expanded)
    }

    @Test
    fun `старт создаёт сессию только для корректного теста`() {
        val viewModel = createViewModel(mapOf("a.json" to validJson("a", "Первый"), "b.json" to "{ не json"))
        assertFalse(viewModel.startTest("b.json"))
        assertNull(holder.current)
        assertFalse(viewModel.startTest("нет.json"))
        assertTrue(viewModel.startTest("a.json"))
        assertNotNull(holder.current)
    }

    private fun createViewModel(files: Map<String, String>) = TestListViewModel(TestCatalog(MapSource(files)), holder, dispatcher)

    private fun validJson(id: String, title: String) =
        """
        {"schemaVersion":1,"id":"$id","title":"$title","timeLimitSeconds":600,"passPercent":70,
         "questions":[{"text":"Q","options":[{"text":"A","isCorrect":true},{"text":"B"}]}]}
        """.trimIndent()
}

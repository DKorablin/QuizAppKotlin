package com.dkorablin.quizapp.ui.manage

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.parsing.ErrorKind
import com.dkorablin.quizapp.core.parsing.TestFormatError
import com.dkorablin.quizapp.data.db.dao.TopicDetails
import com.dkorablin.quizapp.data.db.entity.TopicEntity
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.ImportFile
import com.dkorablin.quizapp.data.repository.TestImportRepository
import com.dkorablin.quizapp.data.repository.TopicRepository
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет экран импорта: проверку файла, выбор темы и обработку отказов. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TestImportViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val tests = FakeImport()

    private class FakeImport : TestImportRepository {
        val imported = mutableListOf<Pair<QuizTest, Long?>>()
        var opened: suspend () -> ImportFile = { ImportFile.Ready(TEST, replacedTitle = null) }
        var result = ChangeResult.DONE

        override suspend fun open(uri: Uri): ImportFile = opened()

        override suspend fun import(test: QuizTest, topicId: Long?): ChangeResult {
            imported += test to topicId
            return result
        }
    }

    private object FakeTopics : TopicRepository {
        override fun observeAll(): Flow<List<TopicDetails>> = flowOf(TOPICS)

        override suspend fun find(id: Long): TopicEntity? = null

        override suspend fun save(topic: TopicEntity): ChangeResult = ChangeResult.DONE

        override suspend fun delete(id: Long): ChangeResult = ChangeResult.DONE
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `новый тест импортируется только после выбора темы`() = runTest(dispatcher) {
        val viewModel = newViewModel()
        viewModel.onFilePicked(Uri.EMPTY)
        assertEquals(TOPICS, viewModel.state.value.topics)
        assertTrue(viewModel.state.value.needsTopic)

        viewModel.import()
        assertTrue(viewModel.state.value.showTopicError)
        assertTrue(tests.imported.isEmpty())

        viewModel.setTopic(7)
        viewModel.import()
        assertEquals(ChangeResult.DONE, viewModel.results.first())
        assertEquals(listOf<Pair<QuizTest, Long?>>(TEST to 7L), tests.imported)
    }

    @Test
    fun `при замене теста тема не нужна`() = runTest(dispatcher) {
        tests.opened = { ImportFile.Ready(TEST, replacedTitle = "Прежний") }
        val viewModel = newViewModel()
        viewModel.onFilePicked(Uri.EMPTY)
        assertFalse(viewModel.state.value.needsTopic)
        viewModel.import()
        assertEquals(ChangeResult.DONE, viewModel.results.first())
    }

    @Test
    fun `отказ от выбора ничего не меняет, файл с ошибкой и чужой тест не импортируются`() {
        val viewModel = newViewModel()
        viewModel.onFilePicked(null)
        assertNull(viewModel.state.value.file)

        listOf(ImportFile.Invalid(TestFormatError(ErrorKind.INVALID_JSON)), ImportFile.Foreign).forEach { file ->
            tests.opened = { file }
            viewModel.onFilePicked(Uri.EMPTY)
            assertEquals(file, viewModel.state.value.file)
            viewModel.import()
        }
        assertTrue(tests.imported.isEmpty())
    }

    @Test
    fun `пока файл читается, прежний файл импортировать нельзя`() {
        val viewModel = newViewModel()
        viewModel.onFilePicked(Uri.EMPTY)
        viewModel.setTopic(7)
        val reading = CompletableDeferred<ImportFile>()
        tests.opened = { reading.await() }
        viewModel.onFilePicked(Uri.EMPTY)
        viewModel.import()
        assertTrue(tests.imported.isEmpty())

        reading.complete(ImportFile.Foreign)
        assertFalse(viewModel.state.value.isBusy)
        assertEquals(ImportFile.Foreign, viewModel.state.value.file)
    }

    @Test
    fun `об отказе и сбое базы сообщается один раз, экран остаётся доступным`() = runTest(dispatcher) {
        val viewModel = newViewModel()
        viewModel.onFilePicked(Uri.EMPTY)
        viewModel.setTopic(7)
        tests.result = ChangeResult.DENIED
        viewModel.import()
        assertEquals(ChangeResult.DENIED, viewModel.results.first())

        tests.opened = { error("база недоступна") }
        viewModel.onFilePicked(Uri.EMPTY)
        assertEquals(ChangeResult.FAILED, viewModel.results.first())
        assertFalse(viewModel.state.value.isBusy)
    }

    private fun newViewModel() = TestImportViewModel(tests, FakeTopics)

    private companion object {
        val TOPICS = listOf(TopicDetails(TopicEntity(id = 7, languageId = null, name = "Тема"), languageName = null, testCount = 0))
        val TEST = QuizTest("id", "Тест", null, 60, 50, null, false, false, false, emptyList())
    }
}

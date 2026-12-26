package com.dkorablin.quizapp.ui.manage

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.core.parsing.ErrorKind
import com.dkorablin.quizapp.core.parsing.TestFormatError
import com.dkorablin.quizapp.data.FakeCovers
import com.dkorablin.quizapp.data.db.dao.TestSummary
import com.dkorablin.quizapp.data.db.dao.TopicDetails
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.db.entity.TopicEntity
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.TestManagementRepository
import com.dkorablin.quizapp.data.repository.TestSaveResult
import com.dkorablin.quizapp.data.repository.TestSettings
import com.dkorablin.quizapp.data.repository.TopicRepository
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет форму теста: заполнение, проверку полей и сохранение. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TestEditViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val tests = FakeTests()
    private val topics = FakeTopics()
    private val covers = FakeCovers()
    private var saved = SavedStateHandle()

    private class FakeTests : TestManagementRepository {
        val saved = mutableListOf<Pair<Long, TestSettings>>()
        var test = TEST
        var errors = emptyList<TestFormatError>()
        var answer: suspend () -> ChangeResult = { ChangeResult.DONE }

        override fun observeEditable(): Flow<List<TestSummary>> = emptyFlow()

        override suspend fun find(id: Long): TestEntity? = test.takeIf { it.id == id }

        override suspend fun save(id: Long, settings: TestSettings): TestSaveResult {
            saved += id to settings
            return TestSaveResult(answer(), errors)
        }

        override suspend fun delete(id: Long): ChangeResult = ChangeResult.DONE
    }

    private class FakeTopics : TopicRepository {
        var fails = false

        override fun observeAll(): Flow<List<TopicDetails>> = if (fails) flow { error("база недоступна") } else flowOf(TOPICS)

        override suspend fun find(id: Long): TopicEntity? = null

        override suspend fun save(topic: TopicEntity): ChangeResult = ChangeResult.DONE

        override suspend fun delete(id: Long): ChangeResult = ChangeResult.DONE
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `новый тест сохраняется с очищенными полями`() = runTest(dispatcher) {
        val viewModel = open(0)
        assertEquals(TestEditState(topics = TOPICS, isBusy = false), viewModel.state.value)
        viewModel.edit { copy(topicId = 2, title = " Мой   тест ", description = " \n ", timeMinutes = "20", shuffleOptions = true) }
        viewModel.save()
        assertEquals(ChangeResult.DONE, viewModel.results.first())
        assertEquals(
            0L to TestSettings(
                topicId = 2,
                title = "Мой тест",
                description = null,
                timeLimitSeconds = 1200,
                passPercent = 60,
                shuffleQuestions = false,
                shuffleOptions = true,
                showCorrectAnswers = true,
                status = TestStatus.DRAFT
            ),
            tests.saved.single()
        )
    }

    @Test
    fun `время в секундах не теряется, пока его не изменили`() {
        val viewModel = open(TEST.id)
        assertEquals("1", viewModel.state.value.form.timeMinutes)
        viewModel.edit { copy(title = "Новое название") }
        viewModel.save()
        assertEquals(TEST.id to 90, tests.saved.last().let { it.first to it.second.timeLimitSeconds })

        viewModel.edit { copy(timeMinutes = "2") }
        viewModel.save()
        assertEquals(120, tests.saved.last().second.timeLimitSeconds)
    }

    @Test
    fun `ошибки видны после попытки сохранить и исчезают по мере исправления`() {
        val viewModel = open(0)
        viewModel.edit { copy(title = " ", timeMinutes = "", passPercent = "101") }
        assertTrue(viewModel.state.value.errors.isEmpty())
        viewModel.save()
        assertEquals(TestFormError.entries.toSet(), viewModel.state.value.errors)
        assertTrue(tests.saved.isEmpty())

        viewModel.edit { copy(topicId = 1, title = "Тест", timeMinutes = "1440") }
        assertEquals(setOf(TestFormError.PASS_PERCENT), viewModel.state.value.errors)
        viewModel.edit { copy(passPercent = "100") }
        viewModel.save()
        assertEquals(1, tests.saved.size)
    }

    @Test
    fun `границы времени и проходного балла совпадают с форматом JSON`() {
        val valid = TestForm(topicId = 1, title = "Тест")
        listOf("0", "1441", "-1", "99999999999").forEach {
            assertEquals(setOf(TestFormError.TIME), valid.copy(timeMinutes = it).findErrors())
        }
        listOf("0", "101").forEach { assertEquals(setOf(TestFormError.PASS_PERCENT), valid.copy(passPercent = it).findErrors()) }
        assertTrue(valid.copy(timeMinutes = "1", passPercent = "1").findErrors().isEmpty())
    }

    @Test
    fun `если данные не прочитаны, сохранить форму нельзя`() = runTest(dispatcher) {
        val missing = open(9)
        assertEquals(ChangeResult.NOT_FOUND, missing.results.first())
        topics.fails = true
        val failed = open(TEST.id)
        assertEquals(ChangeResult.FAILED, failed.results.first())
        listOf(missing, failed).forEach {
            it.edit { copy(topicId = 1, title = "Тест") }
            it.save()
        }
        assertTrue(tests.saved.isEmpty())
    }

    @Test
    fun `повторное нажатие игнорируется, после отказа форма доступна`() = runTest(dispatcher) {
        val answer = CompletableDeferred<ChangeResult>()
        tests.answer = { answer.await() }
        val viewModel = open(TEST.id)
        repeat(2) { viewModel.save() }
        assertEquals(1, tests.saved.size)
        answer.complete(ChangeResult.DENIED)
        assertEquals(ChangeResult.DENIED, viewModel.results.first())
        assertFalse(viewModel.state.value.isBusy)
    }

    @Test
    fun `статус читается из теста и сохраняется вместе с формой`() {
        val viewModel = open(TEST.id)
        assertTrue(viewModel.state.value.form.isPublished)
        viewModel.save()
        viewModel.setPublished(false)
        viewModel.save()
        assertEquals(listOf(TestStatus.PUBLISHED, TestStatus.DRAFT), tests.saved.map { it.second.status })
    }

    @Test
    fun `ошибки публикации остаются в форме до успешного сохранения или возврата в черновик`() = runTest(dispatcher) {
        val errors = listOf(TestFormatError(ErrorKind.NO_CORRECT_OPTION, question = 2))
        tests.errors = errors
        tests.answer = { ChangeResult.INVALID }
        val viewModel = open(TEST.id)
        viewModel.save()
        assertEquals(ChangeResult.INVALID, viewModel.results.first())
        viewModel.edit { copy(title = "Новое название") }
        assertEquals(errors, viewModel.state.value.publishErrors)
        assertFalse(viewModel.state.value.isBusy)

        viewModel.setPublished(false)
        assertTrue(viewModel.state.value.publishErrors.isEmpty())

        viewModel.setPublished(true)
        viewModel.save()
        assertEquals(errors, viewModel.state.value.publishErrors)
        tests.errors = emptyList()
        tests.answer = { ChangeResult.DONE }
        viewModel.save()
        assertTrue(viewModel.state.value.publishErrors.isEmpty())
    }

    @Test
    fun `снимок становится обложкой только при сохранении теста`() = runTest(dispatcher) {
        val viewModel = open(TEST.id)
        val photo = takePhoto(viewModel)
        assertEquals(photo, viewModel.state.value.form.photo)
        assertNotNull(viewModel.state.value.cover)
        assertTrue(covers.stored.isEmpty())

        viewModel.save()
        assertEquals(ChangeResult.DONE, viewModel.results.first())
        assertEquals("covers/photo-1", tests.saved.single().second.coverPath)
        assertEquals(listOf("covers/photo-1"), covers.stored)
    }

    @Test
    fun `отказ от съёмки оставляет прежний снимок и позволяет снять снова`() = runTest(dispatcher) {
        val viewModel = open(TEST.id)
        val photo = takePhoto(viewModel)
        viewModel.preparePhoto()
        // Повторное нажатие, пока открывается камера, не готовит второй файл.
        viewModel.preparePhoto()
        viewModel.photoEvents.first()
        viewModel.onPhotoResult(isTaken = false)
        assertEquals(photo, viewModel.state.value.form.photo)
        assertEquals(listOf(null, photo), covers.kept)
        viewModel.preparePhoto()
        assertEquals(PhotoEvent.Take(File("photo-3")), viewModel.photoEvents.first())
    }

    @Test
    fun `нечитаемый снимок и сбой диска показываются сообщением`() = runTest(dispatcher) {
        val viewModel = open(TEST.id)
        viewModel.preparePhoto()
        viewModel.photoEvents.first()
        viewModel.onPhotoResult(isTaken = true)
        assertEquals(PhotoEvent.Failed, viewModel.photoEvents.first())
        assertNull(viewModel.state.value.form.photo)

        takePhoto(viewModel)
        covers.fails = true
        viewModel.preparePhoto()
        assertEquals(PhotoEvent.Failed, viewModel.photoEvents.first())
        viewModel.save()
        assertEquals(ChangeResult.FAILED, viewModel.results.first())
        assertTrue(tests.saved.isEmpty())
    }

    @Test
    fun `если тест не сохранён, копия снимка удаляется`() = runTest(dispatcher) {
        val viewModel = open(TEST.id)
        takePhoto(viewModel)
        tests.answer = { ChangeResult.DENIED }
        viewModel.save()
        assertEquals(ChangeResult.DENIED, viewModel.results.first())
        tests.answer = { error("база недоступна") }
        viewModel.save()
        assertEquals(ChangeResult.FAILED, viewModel.results.first())
        assertTrue(covers.stored.isEmpty())
    }

    @Test
    fun `форма и снимок восстанавливаются, если экран уничтожен во время съёмки`() = runTest(dispatcher) {
        val before = open(TEST.id)
        before.edit { copy(title = "Введено до съёмки") }
        before.preparePhoto()
        val photo = (before.photoEvents.first() as PhotoEvent.Take).file
        covers.images += photo

        val after = TestEditViewModel(tests, topics, covers, saved)
        after.onPhotoResult(isTaken = true)
        assertEquals("Введено до съёмки" to photo, after.state.value.form.let { it.title to it.photo })
        assertNotNull(after.state.value.cover)
    }

    @Test
    fun `сохранённая обложка показывается и не теряется при правке`() {
        covers.images += File("covers/old.jpg")
        tests.test = TEST.copy(coverPath = "covers/old.jpg")
        val viewModel = open(TEST.id)
        assertNotNull(viewModel.state.value.cover)
        viewModel.save()
        assertEquals("covers/old.jpg", tests.saved.single().second.coverPath)
    }

    @Test
    fun `выбранное изображение заменяет снимок, отказ от выбора ничего не меняет`() = runTest(dispatcher) {
        val viewModel = open(TEST.id)
        val photo = takePhoto(viewModel)
        viewModel.onImagePicked(null)
        assertEquals(photo, viewModel.state.value.form.photo)

        covers.images += File("photo-2")
        viewModel.onImagePicked(Uri.EMPTY)
        assertEquals(File("photo-2"), viewModel.state.value.form.photo)
        assertEquals(photo, covers.kept.last())

        // Третий файл не изображение: остаётся прежняя обложка, форма доступна.
        viewModel.onImagePicked(Uri.EMPTY)
        assertEquals(PhotoEvent.Failed, viewModel.photoEvents.first())
        assertEquals(File("photo-2"), viewModel.state.value.form.photo)
        assertFalse(viewModel.state.value.isBusy)
    }

    @Test
    fun `убранная обложка не сохраняется`() = runTest(dispatcher) {
        covers.images += File("covers/old.jpg")
        tests.test = TEST.copy(coverPath = "covers/old.jpg")
        val viewModel = open(TEST.id)
        takePhoto(viewModel)
        viewModel.removeCover()
        assertNull(viewModel.state.value.cover)
        viewModel.save()
        assertNull(tests.saved.single().second.coverPath)
        assertTrue(covers.stored.isEmpty())
    }

    private suspend fun takePhoto(viewModel: TestEditViewModel): File {
        viewModel.preparePhoto()
        val photo = (viewModel.photoEvents.first() as PhotoEvent.Take).file
        covers.images += photo
        viewModel.onPhotoResult(isTaken = true)
        return photo
    }

    private fun open(id: Long): TestEditViewModel {
        saved = SavedStateHandle(mapOf(TestEditViewModel.KEY_ID to id))
        return TestEditViewModel(tests, topics, covers, saved)
    }

    private companion object {
        val TOPICS = listOf(TopicDetails(TopicEntity(1, null, "Общие"), null, 0), TopicDetails(TopicEntity(2, 1, "Основы"), "Kotlin", 1))
        val TEST = TestEntity(
            id = 5,
            externalId = "test-5",
            topicId = 2,
            authorId = 1,
            title = "Тест",
            description = "Описание",
            timeLimitSeconds = 90,
            passPercent = 70,
            sortOrder = null,
            shuffleQuestions = false,
            shuffleOptions = false,
            showCorrectAnswers = true,
            status = TestStatus.PUBLISHED,
            createdAt = 0,
            updatedAt = 0
        )
    }
}

package com.dkorablin.quizapp.ui.manage

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.core.parsing.TestFormatError
import com.dkorablin.quizapp.data.CoverStorage
import com.dkorablin.quizapp.data.db.dao.TopicDetails
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.TestManagementRepository
import com.dkorablin.quizapp.data.repository.TestSaveResult
import com.dkorablin.quizapp.data.repository.TestSettings
import com.dkorablin.quizapp.data.repository.TopicRepository
import com.dkorablin.quizapp.ui.common.normalizeName
import com.dkorablin.quizapp.ui.common.safeChange
import java.io.File
import java.io.Serializable
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Поле формы теста, заполненное неверно. */
enum class TestFormError {
    /** Тема не выбрана. */
    TOPIC,

    /** Название не заполнено. */
    TITLE,

    /** Время не число или вне диапазона. */
    TIME,

    /** Проходной балл не число или вне диапазона. */
    PASS_PERCENT
}

/**
 * Введённые в форму значения. Числа хранятся текстом, пока пользователь их набирает.
 *
 * Форма сериализуется, чтобы пережить уничтожение экрана, пока открыта камера.
 *
 * @property coverPath сохранённая обложка (`Tests.CoverPath`).
 * @property photo новый снимок, который станет обложкой при сохранении теста.
 */
data class TestForm(
    val topicId: Long? = null,
    val title: String = "",
    val description: String = "",
    val timeMinutes: String = "15",
    val passPercent: String = "60",
    val shuffleQuestions: Boolean = false,
    val shuffleOptions: Boolean = false,
    val showCorrectAnswers: Boolean = true,
    val isPublished: Boolean = false,
    val coverPath: String? = null,
    val photo: File? = null
) : Serializable {
    /** Все неверно заполненные поля. Границы те же, что у формата JSON. */
    fun findErrors(): Set<TestFormError> = buildSet {
        if (topicId == null) add(TestFormError.TOPIC)
        if (title.isBlank()) add(TestFormError.TITLE)
        if (timeMinutes.toIntOrNull() !in TIME_MINUTES) add(TestFormError.TIME)
        if (passPercent.toIntOrNull() !in PASS_PERCENT) add(TestFormError.PASS_PERCENT)
    }

    companion object {
        /** Допустимое время в минутах: от минуты до суток. */
        val TIME_MINUTES = 1..1440

        /** Допустимый проходной балл в процентах. */
        val PASS_PERCENT = 1..100

        private const val serialVersionUID = 1L
    }
}

/**
 * Состояние формы теста.
 *
 * @property topics темы для выбора.
 * @property showErrors была попытка сохранить форму с ошибками: с этого момента они видны и исчезают по мере исправления.
 * @property publishErrors причины, по которым тест не удалось опубликовать при последнем сохранении.
 * @property cover уменьшенное изображение обложки.
 * @property isBusy форма читается или сохраняется, кнопка недоступна.
 */
data class TestEditState(
    val form: TestForm = TestForm(),
    val topics: List<TopicDetails> = emptyList(),
    val showErrors: Boolean = false,
    val publishErrors: List<TestFormatError> = emptyList(),
    val cover: Bitmap? = null,
    val isBusy: Boolean = true
) {
    /** Ошибки, которые нужно показать. */
    val errors: Set<TestFormError> get() = if (showErrors) form.findErrors() else emptySet()
}

/** Событие съёмки или выбора обложки. */
sealed interface PhotoEvent {
    /** Файл готов, нужно открыть камеру. */
    data class Take(val file: File) : PhotoEvent

    /** Изображение получить не удалось, нужно показать сообщение. */
    data object Failed : PhotoEvent
}

/**
 * ViewModel формы теста. Введённые значения хранятся здесь, поэтому не теряются при повороте экрана.
 *
 * Пока открыта камера, система может уничтожить и экран, и ViewModel. Поэтому форма и файл снимка
 * дублируются в [saved].
 */
class TestEditViewModel(
    private val tests: TestManagementRepository,
    private val topics: TopicRepository,
    private val covers: CoverStorage,
    private val saved: SavedStateHandle
) : ViewModel() {
    /** Идентификатор теста или 0 для нового. */
    val testId: Long = saved[KEY_ID] ?: 0L

    private val _state = MutableStateFlow(TestEditState())
    private val _results = Channel<ChangeResult>(Channel.BUFFERED)
    private val _photoEvents = Channel<PhotoEvent>(Channel.BUFFERED)
    private var original: TestEntity? = null
    private var isLoaded = false

    /** Тест ещё не сохранён, поэтому добавить к нему вопросы нельзя. */
    val isNew: Boolean = testId == 0L

    /** Состояние формы. */
    val state: StateFlow<TestEditState> = _state.asStateFlow()

    /** Итоги: сохранено (форму нужно закрыть) или отказ с сообщением. */
    val results: Flow<ChangeResult> = _results.receiveAsFlow()

    /** События съёмки и выбора обложки. */
    val photoEvents: Flow<PhotoEvent> = _photoEvents.receiveAsFlow()

    private val loading: Job = load()

    /** Изменяет значения формы. */
    fun edit(change: TestForm.() -> TestForm) = change { it.copy(form = it.form.change()) }

    /** Меняет статус. У черновика ошибки публикации не показываются. */
    fun setPublished(isPublished: Boolean) = change {
        it.copy(form = it.form.copy(isPublished = isPublished), publishErrors = if (isPublished) it.publishErrors else emptyList())
    }

    /** До загрузки форма содержит значения по умолчанию, сохранять их нельзя. */
    private fun change(block: (TestEditState) -> TestEditState) {
        _state.update(block)
        if (isLoaded) saved[KEY_FORM] = _state.value.form
    }

    /** Готовит файл для снимка. Когда он готов, приходит [PhotoEvent.Take]. */
    fun preparePhoto() {
        if (_state.value.isBusy || saved.get<File>(KEY_PENDING_PHOTO) != null) return
        viewModelScope.launch {
            val file = covers.newPhoto(keep = _state.value.form.photo)
            saved[KEY_PENDING_PHOTO] = file
            _photoEvents.send(if (file == null) PhotoEvent.Failed else PhotoEvent.Take(file))
        }
    }

    /** Камера закрыта. При отказе от съёмки ([isTaken] равно `false`) остаётся прежняя обложка. */
    fun onPhotoResult(isTaken: Boolean) {
        val file = saved.remove<File>(KEY_PENDING_PHOTO)
        if (isTaken && file != null) usePhoto { file }
    }

    /** Преподаватель выбрал изображение [uri]; `null`, если отказался от выбора. */
    fun onImagePicked(uri: Uri?) {
        if (uri != null) usePhoto { covers.copy(uri, keep = _state.value.form.photo) }
    }

    /** Убирает обложку. Файл удаляется при сохранении теста. */
    fun removeCover() = change { it.copy(form = it.form.copy(photo = null, coverPath = null), cover = null) }

    /** Показывает в форме файл, который возвращает [source]. Сохранить форму в это время нельзя. */
    private fun usePhoto(source: suspend () -> File?) {
        viewModelScope.launch {
            // После пересоздания экрана результат приходит раньше, чем прочитан тест.
            loading.join()
            if (!isLoaded) return@launch
            _state.update { it.copy(isBusy = true) }
            val file = source()
            val cover = file?.let { covers.load(it, COVER_SIZE) }
            if (cover == null) {
                _state.update { it.copy(isBusy = false) }
                _photoEvents.send(PhotoEvent.Failed)
            } else {
                change { it.copy(form = it.form.copy(photo = file), cover = cover, isBusy = false) }
            }
        }
    }

    /** Проверяет и сохраняет тест. */
    fun save() {
        val state = _state.value
        if (state.isBusy) return
        val settings = if (state.form.findErrors().isEmpty()) state.form.toSettings() else null
        if (settings == null) {
            _state.update { it.copy(showErrors = true) }
            return
        }
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            var errors = emptyList<TestFormatError>()
            val result = safeChange { saveWithCover(settings, state.form.photo).also { errors = it.errors }.result }
            _state.update { it.copy(isBusy = false, publishErrors = errors) }
            _results.send(result)
        }
    }

    /** Копирует новый снимок и сохраняет тест. Если тест не сохранён, копия удаляется. */
    private suspend fun saveWithCover(settings: TestSettings, photo: File?): TestSaveResult {
        if (photo == null) return tests.save(testId, settings)
        val path = covers.store(photo) ?: return TestSaveResult(ChangeResult.FAILED)
        var isSaved = false
        try {
            return tests.save(testId, settings.copy(coverPath = path)).also { isSaved = it.result == ChangeResult.DONE }
        } finally {
            if (!isSaved) covers.delete(path)
        }
    }

    private fun TestForm.toSettings(): TestSettings? {
        val topic = topicId ?: return null
        return TestSettings(
            topicId = topic,
            title = title.normalizeName(),
            description = description.trim().ifEmpty { null },
            timeLimitSeconds = timeLimitSeconds(),
            passPercent = passPercent.toInt(),
            shuffleQuestions = shuffleQuestions,
            shuffleOptions = shuffleOptions,
            showCorrectAnswers = showCorrectAnswers,
            status = if (isPublished) TestStatus.PUBLISHED else TestStatus.DRAFT,
            coverPath = coverPath
        )
    }

    /** В импортированном тесте время бывает не кратно минуте. Если поле не меняли, секунды сохраняются. */
    private fun TestForm.timeLimitSeconds(): Int {
        val seconds = original?.timeLimitSeconds
        return if (seconds != null && timeMinutes == seconds.toMinutes()) seconds else timeMinutes.toInt() * SECONDS_IN_MINUTE
    }

    private fun Int.toMinutes(): String = (this / SECONDS_IN_MINUTE).toString()

    /** Если тест или темы прочитать не удалось, форма остаётся недоступной, чтобы не сохранить неполные данные. */
    private fun load(): Job = viewModelScope.launch {
        val result = safeChange {
            val test = if (isNew) null else tests.find(testId)
            if (test == null && !isNew) {
                ChangeResult.NOT_FOUND
            } else {
                val all = topics.observeAll().first()
                original = test
                val form = saved[KEY_FORM] ?: test?.toForm() ?: TestForm()
                _state.value = TestEditState(form = form, topics = all, isBusy = false)
                isLoaded = true
                ChangeResult.DONE
            }
        }
        if (result != ChangeResult.DONE) _results.send(result)
        loadCover()
    }

    private suspend fun loadCover() {
        val form = _state.value.form
        val file = form.photo ?: form.coverPath?.let(covers::find) ?: return
        val cover = covers.load(file, COVER_SIZE)
        _state.update { it.copy(cover = cover) }
    }

    private fun TestEntity.toForm() = TestForm(
        topicId = topicId,
        title = title,
        description = description.orEmpty(),
        timeMinutes = timeLimitSeconds.toMinutes(),
        passPercent = passPercent.toString(),
        shuffleQuestions = shuffleQuestions,
        shuffleOptions = shuffleOptions,
        showCorrectAnswers = showCorrectAnswers,
        isPublished = status == TestStatus.PUBLISHED,
        coverPath = coverPath
    )

    companion object {
        /** Аргумент экрана с идентификатором теста; совпадает с `argument` в `nav_graph.xml`. */
        const val KEY_ID = "testId"

        private const val KEY_FORM = "form"
        private const val KEY_PENDING_PHOTO = "pendingPhoto"
        private const val SECONDS_IN_MINUTE = 60

        /** Размер изображения на экране в пикселях. */
        private const val COVER_SIZE = 1024

        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TestEditViewModel(
                    appContainer.testManagementRepository,
                    appContainer.topicRepository,
                    appContainer.coverStorage,
                    createSavedStateHandle()
                )
            }
        }
    }
}

package com.dkorablin.quizapp.ui.manage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.core.parsing.TestFormatError
import com.dkorablin.quizapp.data.db.dao.TopicDetails
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.TestManagementRepository
import com.dkorablin.quizapp.data.repository.TestSettings
import com.dkorablin.quizapp.data.repository.TopicRepository
import com.dkorablin.quizapp.ui.common.normalizeName
import com.dkorablin.quizapp.ui.common.safeChange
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

/** Введённые в форму значения. Числа хранятся текстом, пока пользователь их набирает. */
data class TestForm(
    val topicId: Long? = null,
    val title: String = "",
    val description: String = "",
    val timeMinutes: String = "15",
    val passPercent: String = "60",
    val shuffleQuestions: Boolean = false,
    val shuffleOptions: Boolean = false,
    val showCorrectAnswers: Boolean = true,
    val isPublished: Boolean = false
) {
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
    }
}

/**
 * Состояние формы теста.
 *
 * @property topics темы для выбора.
 * @property showErrors была попытка сохранить форму с ошибками: с этого момента они видны и исчезают по мере исправления.
 * @property publishErrors причины, по которым тест не удалось опубликовать при последнем сохранении.
 * @property isBusy форма читается или сохраняется, кнопка недоступна.
 */
data class TestEditState(
    val form: TestForm = TestForm(),
    val topics: List<TopicDetails> = emptyList(),
    val showErrors: Boolean = false,
    val publishErrors: List<TestFormatError> = emptyList(),
    val isBusy: Boolean = true
) {
    /** Ошибки, которые нужно показать. */
    val errors: Set<TestFormError> get() = if (showErrors) form.findErrors() else emptySet()
}

/**
 * ViewModel формы теста. Введённые значения хранятся здесь, поэтому не теряются при повороте экрана.
 *
 * @property testId идентификатор теста или 0 для нового.
 */
class TestEditViewModel(private val tests: TestManagementRepository, private val topics: TopicRepository, val testId: Long) :
    ViewModel() {
    private val _state = MutableStateFlow(TestEditState())
    private val _results = Channel<ChangeResult>(Channel.BUFFERED)
    private var original: TestEntity? = null

    /** Тест ещё не сохранён, поэтому добавить к нему вопросы нельзя. */
    val isNew: Boolean = testId == 0L

    /** Состояние формы. */
    val state: StateFlow<TestEditState> = _state.asStateFlow()

    /** Итоги: сохранено (форму нужно закрыть) или отказ с сообщением. */
    val results: Flow<ChangeResult> = _results.receiveAsFlow()

    init {
        load()
    }

    /** Изменяет значения формы. */
    fun edit(change: TestForm.() -> TestForm) = _state.update { it.copy(form = it.form.change()) }

    /** Меняет статус. У черновика ошибки публикации не показываются. */
    fun setPublished(isPublished: Boolean) = _state.update {
        it.copy(form = it.form.copy(isPublished = isPublished), publishErrors = if (isPublished) it.publishErrors else emptyList())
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
            val result = safeChange { tests.save(testId, settings).also { errors = it.errors }.result }
            _state.update { it.copy(isBusy = false, publishErrors = errors) }
            _results.send(result)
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
            status = if (isPublished) TestStatus.PUBLISHED else TestStatus.DRAFT
        )
    }

    /** В импортированном тесте время бывает не кратно минуте. Если поле не меняли, секунды сохраняются. */
    private fun TestForm.timeLimitSeconds(): Int {
        val seconds = original?.timeLimitSeconds
        return if (seconds != null && timeMinutes == seconds.toMinutes()) seconds else timeMinutes.toInt() * SECONDS_IN_MINUTE
    }

    private fun Int.toMinutes(): String = (this / SECONDS_IN_MINUTE).toString()

    /** Если тест или темы прочитать не удалось, форма остаётся недоступной, чтобы не сохранить неполные данные. */
    private fun load() {
        viewModelScope.launch {
            val result = safeChange {
                val test = if (isNew) null else tests.find(testId)
                if (test == null && !isNew) {
                    ChangeResult.NOT_FOUND
                } else {
                    val all = topics.observeAll().first()
                    original = test
                    _state.value = TestEditState(form = test?.toForm() ?: TestForm(), topics = all, isBusy = false)
                    ChangeResult.DONE
                }
            }
            if (result != ChangeResult.DONE) _results.send(result)
        }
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
        isPublished = status == TestStatus.PUBLISHED
    )

    companion object {
        /** Аргумент экрана с идентификатором теста; совпадает с `argument` в `nav_graph.xml`. */
        const val KEY_ID = "testId"

        private const val SECONDS_IN_MINUTE = 60

        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TestEditViewModel(
                    appContainer.testManagementRepository,
                    appContainer.topicRepository,
                    createSavedStateHandle()[KEY_ID] ?: 0L
                )
            }
        }
    }
}

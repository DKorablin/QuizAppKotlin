package com.dkorablin.quizapp.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.SessionHolder
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.data.db.dao.TestSummary
import com.dkorablin.quizapp.data.repository.TestRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Карточка теста. [expanded] - развёрнуто ли описание. */
data class TestListItem(val summary: TestSummary, val expanded: Boolean) {
    /** Идентификатор теста в базе. */
    val id: Long get() = summary.test.id
}

/** Состояние экрана списка тестов. */
data class TestListUiState(val isLoading: Boolean = true, val loadFailed: Boolean = false, val items: List<TestListItem> = emptyList()) {
    /** Нужно ли показать пустое состояние "Нет доступных тестов". */
    val isEmpty: Boolean get() = !isLoading && !loadFailed && items.isEmpty()
}

/** События, которые экран выполняет один раз. */
sealed interface TestListEvent {
    /** Сессия создана: открыть экран прохождения. */
    data object OpenRun : TestListEvent

    /** Тест не удалось открыть: показать сообщение. */
    data object StartFailed : TestListEvent
}

/** ViewModel списка тестов: наблюдает за тестами в базе и запускает сессию. */
class TestListViewModel(private val repository: TestRepository, private val sessionHolder: SessionHolder) : ViewModel() {
    private var tests: List<TestSummary> = emptyList()
    private var expandedIds: Set<Long> = emptySet()
    private var loadJob: Job? = null
    private var startJob: Job? = null

    private val _state = MutableStateFlow(TestListUiState())
    private val _events = Channel<TestListEvent>(Channel.BUFFERED)

    /** Состояние экрана. */
    val state: StateFlow<TestListUiState> = _state.asStateFlow()

    /** Одноразовые события. */
    val events: Flow<TestListEvent> = _events.receiveAsFlow()

    /** Показать ли кнопку "Ведение тестов". */
    val canManageTests: Boolean get() = AccessPolicy.canCreateTests(sessionHolder.user.value)

    init {
        load()
    }

    /** Загружает список тестов. Ошибка чтения не роняет приложение, а показывает кнопку "Повторить". */
    fun load() {
        loadJob?.cancel()
        _state.update { it.copy(isLoading = true, loadFailed = false) }
        loadJob = viewModelScope.launch {
            repository.observePublished()
                .catch { _state.value = TestListUiState(isLoading = false, loadFailed = true) }
                .collect {
                    tests = it
                    publish()
                }
        }
    }

    /** Разворачивает или сворачивает описание карточки. */
    fun toggleDescription(testId: Long) {
        expandedIds = if (testId in expandedIds) expandedIds - testId else expandedIds + testId
        publish()
    }

    /**
     * Читает тест из базы и создаёт сессию. Таймер стартует после чтения, поэтому время загрузки не теряется.
     * Итог приходит событием; повторный вызов во время загрузки игнорируется.
     */
    @Suppress("TooGenericExceptionCaught")
    fun startTest(testId: Long) {
        if (startJob?.isActive == true) return
        startJob = viewModelScope.launch {
            val test = try {
                repository.loadForRun(testId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RuntimeException) {
                null
            }
            if (test != null) sessionHolder.start(test)
            _events.send(if (test != null) TestListEvent.OpenRun else TestListEvent.StartFailed)
        }
    }

    private fun publish() {
        val items = tests.map { TestListItem(it, it.test.id in expandedIds) }
        _state.value = TestListUiState(isLoading = false, loadFailed = false, items = items)
    }

    companion object {
        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { TestListViewModel(appContainer.testRepository, appContainer.sessionHolder) }
        }
    }
}

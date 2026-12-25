package com.dkorablin.quizapp.ui.manage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.data.db.dao.TestSummary
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.TestManagementRepository
import com.dkorablin.quizapp.ui.common.safeChange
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

/** Тема в фильтре списка. */
data class TopicFilter(val id: Long, val name: String)

/**
 * Состояние списка тестов преподавателя.
 *
 * @property allTests все тесты, доступные для изменения.
 * @property topicId выбранная в фильтре тема или `null`, если показаны все.
 */
data class ManagedTestsState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val allTests: List<TestSummary> = emptyList(),
    val topicId: Long? = null
) {
    /** Темы для фильтра: только те, в которых есть тесты. */
    val topics: List<TopicFilter> = allTests.map { TopicFilter(it.test.topicId, it.topicName) }.distinct().sortedBy { it.name }

    /** Тесты выбранной темы. */
    val tests: List<TestSummary> = allTests.filter { topicId == null || it.test.topicId == topicId }

    /** Нужно ли показать сообщение о пустом списке. */
    val isEmpty: Boolean get() = !isLoading && !loadFailed && allTests.isEmpty()
}

/** ViewModel списка тестов преподавателя: фильтр по теме и удаление. */
class ManagedTestsViewModel(private val repository: TestManagementRepository) : ViewModel() {
    private val _state = MutableStateFlow(ManagedTestsState())
    private val _deleteResults = Channel<ChangeResult>(Channel.BUFFERED)
    private var loadJob: Job? = null

    /** Состояние экрана. */
    val state: StateFlow<ManagedTestsState> = _state.asStateFlow()

    /** Итоги удаления: экран показывает каждый один раз. */
    val deleteResults: Flow<ChangeResult> = _deleteResults.receiveAsFlow()

    init {
        load()
    }

    /** Загружает список. Вызывается и кнопкой "Повторить" после ошибки. */
    fun load() {
        loadJob?.cancel()
        _state.update { ManagedTestsState(topicId = it.topicId) }
        loadJob = viewModelScope.launch {
            repository.observeEditable()
                .catch { _state.update { ManagedTestsState(isLoading = false, loadFailed = true, topicId = it.topicId) } }
                .collect(::show)
        }
    }

    /** Показывает только тесты темы [topicId]; `null` показывает все. */
    fun setTopic(topicId: Long?) = _state.update { it.copy(topicId = topicId) }

    /** Удаляет тест [id]. */
    fun delete(id: Long) {
        viewModelScope.launch { _deleteResults.send(safeChange { repository.delete(id) }) }
    }

    /** Если в выбранной теме не осталось тестов, фильтр сбрасывается: такой темы больше нет в списке. */
    private fun show(tests: List<TestSummary>) = _state.update { old ->
        val topicId = old.topicId.takeIf { selected -> tests.any { it.test.topicId == selected } }
        ManagedTestsState(isLoading = false, allTests = tests, topicId = topicId)
    }

    companion object {
        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { ManagedTestsViewModel(appContainer.testManagementRepository) }
        }
    }
}

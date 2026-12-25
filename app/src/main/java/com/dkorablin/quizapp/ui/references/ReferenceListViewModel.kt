package com.dkorablin.quizapp.ui.references

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.ui.common.safeChange
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** Состояние списка справочника. */
data class ReferenceListState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val items: List<ReferenceItem> = emptyList()
) {
    /** Нужно ли показать сообщение о пустом списке. */
    val isEmpty: Boolean get() = !isLoading && !loadFailed && items.isEmpty()
}

/**
 * Общая часть списков справочников и вопросов: наблюдает за записями и удаляет их.
 *
 * @param observeItems возвращает строки списка.
 * @param deleteItem удаляет запись по идентификатору.
 */
abstract class ReferenceListViewModel(
    private val observeItems: () -> Flow<List<ReferenceItem>>,
    private val deleteItem: suspend (Long) -> ChangeResult
) : ViewModel() {
    private val _state = MutableStateFlow(ReferenceListState())
    private val _deleteResults = Channel<ChangeResult>(Channel.BUFFERED)
    private var loadJob: Job? = null

    /** Состояние экрана. */
    val state: StateFlow<ReferenceListState> = _state.asStateFlow()

    /** Итоги удаления: экран показывает каждый один раз. */
    val deleteResults: Flow<ChangeResult> = _deleteResults.receiveAsFlow()

    init {
        load()
    }

    /** Загружает список. Вызывается и кнопкой "Повторить" после ошибки. */
    fun load() {
        loadJob?.cancel()
        _state.value = ReferenceListState()
        loadJob = viewModelScope.launch {
            observeItems()
                .catch { _state.value = ReferenceListState(isLoading = false, loadFailed = true) }
                .collect { _state.value = ReferenceListState(isLoading = false, items = it) }
        }
    }

    /** Удаляет запись [id]. */
    fun delete(id: Long) {
        viewModelScope.launch { _deleteResults.send(safeChange { deleteItem(id) }) }
    }
}

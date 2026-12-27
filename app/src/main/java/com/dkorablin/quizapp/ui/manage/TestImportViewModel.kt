package com.dkorablin.quizapp.ui.manage

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.data.db.dao.TopicDetails
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.ImportFile
import com.dkorablin.quizapp.data.repository.TestImportRepository
import com.dkorablin.quizapp.data.repository.TopicRepository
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

/**
 * Состояние экрана импорта.
 *
 * @property file проверенный файл или `null`, если он ещё не выбран.
 * @property topics темы для выбора.
 * @property topicId тема нового теста.
 * @property showTopicError была попытка импорта без темы.
 * @property isBusy файл читается или импортируется, кнопки недоступны.
 */
data class TestImportState(
    val file: ImportFile? = null,
    val topics: List<TopicDetails> = emptyList(),
    val topicId: Long? = null,
    val showTopicError: Boolean = false,
    val isBusy: Boolean = false
) {
    /** Тема нужна только новому тесту: при замене остаётся прежняя. */
    val needsTopic: Boolean get() = file is ImportFile.Ready && file.replacedTitle == null
}

/** ViewModel импорта теста из файла. Проверенный файл хранится здесь, поэтому поворот экрана его не сбрасывает. */
class TestImportViewModel(private val tests: TestImportRepository, private val topics: TopicRepository) : ViewModel() {
    private val _state = MutableStateFlow(TestImportState())
    private val _results = Channel<ChangeResult>(Channel.BUFFERED)

    /** Состояние экрана. */
    val state: StateFlow<TestImportState> = _state.asStateFlow()

    /** Итоги: импортировано (экран нужно закрыть) или отказ с сообщением. */
    val results: Flow<ChangeResult> = _results.receiveAsFlow()

    /** Проверяет выбранный файл [uri]; `null`, если пользователь отказался от выбора. */
    fun onFilePicked(uri: Uri?) {
        if (uri == null || _state.value.isBusy) return
        run {
            val file = tests.open(uri)
            val all = topics.observeAll().first()
            _state.update { it.copy(file = file, topics = all) }
            ChangeResult.DONE
        }
    }

    /** Выбирает тему нового теста. */
    fun setTopic(topicId: Long?) = _state.update { it.copy(topicId = topicId) }

    /** Импортирует проверенный файл. */
    fun import() {
        val state = _state.value
        val file = state.file as? ImportFile.Ready
        if (file == null || state.isBusy) return
        if (state.needsTopic && state.topicId == null) {
            _state.update { it.copy(showTopicError = true) }
            return
        }
        run { tests.import(file.test, state.topicId).also { _results.send(it) } }
    }

    /** Выполняет [block] с недоступными кнопками. О сбое сообщает экрану. */
    private fun run(block: suspend () -> ChangeResult) {
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val result = safeChange(block)
            _state.update { it.copy(isBusy = false) }
            if (result == ChangeResult.FAILED) _results.send(result)
        }
    }

    companion object {
        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { TestImportViewModel(appContainer.testImportRepository, appContainer.topicRepository) }
        }
    }
}

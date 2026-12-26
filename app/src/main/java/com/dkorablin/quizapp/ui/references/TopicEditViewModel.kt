package com.dkorablin.quizapp.ui.references

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.data.db.entity.LanguageEntity
import com.dkorablin.quizapp.data.db.entity.TopicEntity
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.LanguageRepository
import com.dkorablin.quizapp.data.repository.TopicRepository
import com.dkorablin.quizapp.ui.common.NameError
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

/**
 * Состояние формы темы.
 *
 * @property languages языки для выбора.
 * @property languageId выбранный язык или `null`, если тема не связана с языком.
 * @property isBusy форма читается или сохраняется, кнопка недоступна.
 */
data class TopicEditState(
    val name: String = "",
    val nameError: NameError? = null,
    val languages: List<LanguageEntity> = emptyList(),
    val languageId: Long? = null,
    val isBusy: Boolean = true
)

/**
 * ViewModel формы темы. Введённые значения хранятся здесь, поэтому не теряются при повороте экрана.
 *
 * @param topicId идентификатор темы или 0 для новой.
 */
class TopicEditViewModel(private val topics: TopicRepository, private val languages: LanguageRepository, private val topicId: Long) :
    ViewModel() {
    private val _state = MutableStateFlow(TopicEditState())
    private val _results = Channel<ChangeResult>(Channel.BUFFERED)

    /** Состояние формы. */
    val state: StateFlow<TopicEditState> = _state.asStateFlow()

    /** Итоги, которые не относятся к полю: сохранено (форму нужно закрыть) или отказ с сообщением. */
    val results: Flow<ChangeResult> = _results.receiveAsFlow()

    init {
        load()
    }

    /** Запоминает введённое название и убирает ошибку поля. */
    fun setName(name: String) {
        if (name != _state.value.name) _state.update { it.copy(name = name, nameError = null) }
    }

    /** Выбирает язык; `null` означает тему без языка. */
    fun setLanguage(languageId: Long?) = _state.update { it.copy(languageId = languageId, nameError = null) }

    /** Проверяет и сохраняет тему. */
    fun save() {
        val form = _state.value
        if (form.isBusy) return
        val name = form.name.normalizeName()
        if (name.isEmpty()) {
            _state.update { it.copy(nameError = NameError.EMPTY) }
            return
        }
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val result = safeChange { topics.save(TopicEntity(topicId, form.languageId, name)) }
            val isDuplicate = result == ChangeResult.DUPLICATE
            _state.update { it.copy(isBusy = false, nameError = if (isDuplicate) NameError.DUPLICATE else null) }
            if (!isDuplicate) _results.send(result)
        }
    }

    /** Если тему или языки прочитать не удалось, форма остаётся недоступной, чтобы не сохранить неполные данные. */
    private fun load() {
        viewModelScope.launch {
            val result = safeChange {
                val topic = if (topicId == 0L) TopicEntity(languageId = null, name = "") else topics.find(topicId)
                if (topic == null) {
                    ChangeResult.NOT_FOUND
                } else {
                    val all = languages.observeAll().first()
                    _state.value = TopicEditState(topic.name, languages = all, languageId = topic.languageId, isBusy = false)
                    ChangeResult.DONE
                }
            }
            if (result != ChangeResult.DONE) _results.send(result)
        }
    }

    companion object {
        /** Аргумент экрана с идентификатором темы; совпадает с `argument` в `nav_graph.xml`. */
        const val KEY_ID = "topicId"

        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TopicEditViewModel(appContainer.topicRepository, appContainer.languageRepository, createSavedStateHandle()[KEY_ID] ?: 0L)
            }
        }
    }
}

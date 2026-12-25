package com.dkorablin.quizapp.ui.references

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.data.db.entity.LanguageEntity
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.LanguageRepository
import com.dkorablin.quizapp.ui.common.safeChange
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Ошибка в поле "Название". */
enum class NameError {
    /** Название не заполнено. */
    EMPTY,

    /** Такое название уже есть. */
    DUPLICATE
}

/** Состояние формы языка. [isBusy] - идёт чтение или сохранение, кнопка недоступна. */
data class LanguageEditState(val name: String = "", val nameError: NameError? = null, val isBusy: Boolean = false)

/**
 * ViewModel формы языка. Введённый текст хранится здесь, поэтому не теряется при повороте экрана.
 *
 * @param languageId идентификатор языка или 0 для нового.
 */
class LanguageEditViewModel(private val repository: LanguageRepository, private val languageId: Long) : ViewModel() {
    private val _state = MutableStateFlow(LanguageEditState())
    private val _results = Channel<ChangeResult>(Channel.BUFFERED)

    /** Состояние формы. */
    val state: StateFlow<LanguageEditState> = _state.asStateFlow()

    /** Итоги, которые не относятся к полю: сохранено (форму нужно закрыть) или отказ с сообщением. */
    val results: Flow<ChangeResult> = _results.receiveAsFlow()

    init {
        if (languageId != 0L) load()
    }

    /** Запоминает введённое название и убирает ошибку поля. */
    fun setName(name: String) {
        if (name != _state.value.name) _state.update { it.copy(name = name, nameError = null) }
    }

    /** Проверяет и сохраняет язык. Лишние пробелы в названии убираются. */
    fun save() {
        if (_state.value.isBusy) return
        val name = _state.value.name.trim().replace(SPACES, " ")
        if (name.isEmpty()) {
            _state.update { it.copy(nameError = NameError.EMPTY) }
            return
        }
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val result = safeChange { repository.save(LanguageEntity(languageId, name)) }
            val isDuplicate = result == ChangeResult.DUPLICATE
            _state.update { it.copy(isBusy = false, nameError = if (isDuplicate) NameError.DUPLICATE else null) }
            if (!isDuplicate) _results.send(result)
        }
    }

    private fun load() {
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val result = safeChange {
                val language = repository.find(languageId)
                if (language != null) _state.update { it.copy(name = language.name) }
                if (language != null) ChangeResult.DONE else ChangeResult.NOT_FOUND
            }
            _state.update { it.copy(isBusy = false) }
            if (result != ChangeResult.DONE) _results.send(result)
        }
    }

    companion object {
        /** Аргумент экрана с идентификатором языка; совпадает с `argument` в `nav_graph.xml`. */
        const val KEY_ID = "languageId"

        private val SPACES = Regex("\\s+")

        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { LanguageEditViewModel(appContainer.languageRepository, createSavedStateHandle()[KEY_ID] ?: 0L) }
        }
    }
}

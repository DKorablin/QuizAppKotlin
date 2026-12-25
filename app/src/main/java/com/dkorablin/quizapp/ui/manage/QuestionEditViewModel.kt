package com.dkorablin.quizapp.ui.manage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.QuestionRepository
import com.dkorablin.quizapp.ui.common.safeChange
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Состояние формы вопроса.
 *
 * @property showErrors была попытка сохранить форму с ошибками: с этого момента они видны и исчезают по мере исправления.
 * @property isBusy форма читается или сохраняется, кнопка недоступна.
 */
data class QuestionEditState(val form: QuestionForm = QuestionForm(), val showErrors: Boolean = false, val isBusy: Boolean = false) {
    /** Ошибки, которые нужно показать. */
    val errors: Set<QuestionFormError> get() = if (showErrors) form.findErrors() else emptySet()
}

/**
 * ViewModel формы вопроса. Введённые значения и варианты хранятся здесь, поэтому не теряются при повороте экрана.
 *
 * @param testId тест, к которому относится вопрос.
 * @param questionId идентификатор вопроса или 0 для нового.
 */
class QuestionEditViewModel(private val questions: QuestionRepository, private val testId: Long, private val questionId: Long) :
    ViewModel() {
    private val _state = MutableStateFlow(QuestionEditState(isBusy = questionId != 0L))
    private val _results = Channel<ChangeResult>(Channel.BUFFERED)

    /** Состояние формы. */
    val state: StateFlow<QuestionEditState> = _state.asStateFlow()

    /** Итоги: сохранено (форму нужно закрыть) или отказ с сообщением. */
    val results: Flow<ChangeResult> = _results.receiveAsFlow()

    init {
        if (questionId != 0L) load()
    }

    /** Изменяет значения формы. */
    fun edit(change: QuestionForm.() -> QuestionForm) = _state.update { it.copy(form = it.form.change()) }

    /** Проверяет и сохраняет вопрос. */
    fun save() {
        val state = _state.value
        if (state.isBusy) return
        if (state.form.findErrors().isNotEmpty()) {
            _state.update { it.copy(showErrors = true) }
            return
        }
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val result = safeChange { questions.save(testId, questionId, state.form.toQuestion()) }
            _state.update { it.copy(isBusy = false) }
            _results.send(result)
        }
    }

    /** Если вопрос прочитать не удалось, форма остаётся недоступной, чтобы не сохранить неполные данные. */
    private fun load() {
        viewModelScope.launch {
            val result = safeChange {
                val question = questions.find(questionId)
                if (question == null) {
                    ChangeResult.NOT_FOUND
                } else {
                    _state.value = QuestionEditState(question.toForm())
                    ChangeResult.DONE
                }
            }
            if (result != ChangeResult.DONE) _results.send(result)
        }
    }

    companion object {
        /** Аргумент экрана с идентификатором вопроса; совпадает с `argument` в `nav_graph.xml`. */
        const val KEY_ID = "questionId"

        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val arguments = createSavedStateHandle()
                QuestionEditViewModel(
                    appContainer.questionRepository,
                    testId = checkNotNull(arguments[QuestionsViewModel.KEY_TEST_ID]),
                    questionId = arguments[KEY_ID] ?: 0L
                )
            }
        }
    }
}

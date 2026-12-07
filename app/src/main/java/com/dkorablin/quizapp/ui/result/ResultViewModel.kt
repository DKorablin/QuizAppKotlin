package com.dkorablin.quizapp.ui.result

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.SessionHolder
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.core.scoring.ScoringService
import com.dkorablin.quizapp.core.scoring.TestResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Что показывать на экране результата. */
sealed interface ResultOutcome {
    /** Результат подсчитан. */
    data class Ready(val result: TestResult) : ResultOutcome

    /** Сессии нет (например, процесс был выгружен): вернуться к списку. */
    data object NoSession : ResultOutcome

    /** Подсчёт завершился ошибкой (NFR-4): показать экран ошибки. */
    data object Failed : ResultOutcome
}

/**
 * ViewModel экрана результата. Результат считается один раз при открытии экрана и нигде не сохраняется (FR-26).
 * Выход с экрана уничтожает сессию (FR-25).
 */
class ResultViewModel(private val sessionHolder: SessionHolder, scoring: ScoringService) : ViewModel() {
    /** Итог подсчёта. */
    val outcome: ResultOutcome = computeOutcome(scoring)

    private val _expanded = MutableStateFlow<Set<Int>>(emptySet())

    /** Позиции вопросов с раскрытым разбором. */
    val expanded: StateFlow<Set<Int>> = _expanded.asStateFlow()

    /** Раскрывает или скрывает разбор вопроса в позиции [index]. */
    fun toggle(index: Int) {
        _expanded.value = _expanded.value.let { if (index in it) it - index else it + index }
    }

    /** «К списку тестов»: уничтожает сессию и результат. */
    fun leave() = sessionHolder.clear()

    /**
     * «Пройти ещё раз»: создаёт новую сессию того же теста; результат прежней прохождения уничтожается.
     *
     * @return `false`, если сессии уже нет.
     */
    fun restart(): Boolean {
        val test = sessionHolder.current?.test ?: return false
        sessionHolder.start(test)
        return true
    }

    @Suppress("TooGenericExceptionCaught")
    private fun computeOutcome(scoring: ScoringService): ResultOutcome {
        val session = sessionHolder.current ?: return ResultOutcome.NoSession
        return try {
            ResultOutcome.Ready(scoring.score(session))
        } catch (e: RuntimeException) {
            ResultOutcome.Failed
        }
    }

    companion object {
        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { ResultViewModel(appContainer.sessionHolder, appContainer.scoringService) }
        }
    }
}

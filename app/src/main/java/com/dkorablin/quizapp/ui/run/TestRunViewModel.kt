package com.dkorablin.quizapp.ui.run

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.SessionHolder
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.core.model.Answer
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.session.TestSession
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/** Прогресс по тесту: текущий вопрос и статус ответа у каждого номера (FR-9). */
data class RunProgress(val currentIndex: Int, val answered: List<Boolean>) {
    /** Последний ли вопрос текущий (на нём «Далее» заменяется на «Завершить», FR-12). */
    val isLast: Boolean get() = currentIndex == answered.lastIndex
}

/**
 * Состояние таймера.
 *
 * @property remainingSeconds оставшееся время, секунд (округление вверх).
 * @property isWarning осталось 60 секунд или меньше: таймер выделяется красным (FR-18).
 */
data class RunTimer(val remainingSeconds: Long, val isWarning: Boolean)

/** События, которые экран выполняет один раз. */
sealed interface RunEvent {
    /** Тест завершён (кнопкой или по времени): открыть экран результата. */
    data object OpenResult : RunEvent
}

/**
 * ViewModel экрана прохождения теста.
 *
 * Истина о времени и ответах хранится в [TestSession]; здесь только состояние для отрисовки
 * (текущий вопрос, таймер) и события. Тикер запускается экраном на время, пока он виден ([runTicker]),
 * а срок дополнительно проверяется при каждом возврате в приложение.
 */
class TestRunViewModel(private val session: TestSession, private val sessionHolder: SessionHolder) : ViewModel() {
    private val _progress = MutableStateFlow(RunProgress(0, List(session.size) { session.isAnswered(it) }))
    private val _timer = MutableStateFlow(currentTimer())
    private val _events = Channel<RunEvent>(Channel.BUFFERED)
    private var resultRequested = false

    /** Вопросы в порядке прохождения. */
    val questions: List<Question> get() = session.questions

    /** Название теста. */
    val testTitle: String get() = session.test.title

    /** Текущий вопрос и статусы ответов. */
    val progress: StateFlow<RunProgress> = _progress.asStateFlow()

    /** Оставшееся время. */
    val timer: StateFlow<RunTimer> = _timer.asStateFlow()

    /** Одноразовые события. */
    val events: Flow<RunEvent> = _events.receiveAsFlow()

    /** Ответ на вопрос в позиции [index] (для восстановления при возврате к вопросу, FR-11). */
    fun answerAt(index: Int): Answer? = session.answerAt(index)

    /** Переходит к вопросу [index]. */
    fun goTo(index: Int) {
        if (index in 0 until session.size) {
            _progress.update { it.copy(currentIndex = index) }
        }
    }

    /** Следующий вопрос. */
    fun next() = goTo(_progress.value.currentIndex + 1)

    /** Предыдущий вопрос. */
    fun previous() = goTo(_progress.value.currentIndex - 1)

    /** Выбран единственный вариант radioBox (FR-11: ответ сохраняется сразу). */
    fun selectSingle(index: Int, optionNumber: Int) = saveAnswer(index, Answer.Choice(setOf(optionNumber)))

    /** Флажок checkBox переключён. */
    fun toggleOption(index: Int, optionNumber: Int, checked: Boolean) {
        val current = (session.answerAt(index) as? Answer.Choice)?.optionNumbers.orEmpty()
        saveAnswer(index, Answer.Choice(if (checked) current + optionNumber else current - optionNumber))
    }

    /** Изменён текст textBox. */
    fun setText(index: Int, text: String) = saveAnswer(index, Answer.Text(text))

    /** Ответ очищен. */
    fun clearAnswer(index: Int) = saveAnswer(index, Answer.Choice(emptySet()))

    /** Количество вопросов без ответа (для диалога завершения, FR-13). */
    fun unansweredCount(): Int = session.unansweredCount()

    /** Завершает тест по кнопке и запрашивает показ результата. */
    fun finish() {
        session.finish()
        requestResult()
    }

    /** Прерывает тест без результата и уничтожает сессию (FR-14). */
    fun abort() {
        session.abort()
        sessionHolder.clear()
    }

    /** Обновляет таймер и проверяет срок. Вызывается тикером и при возврате в приложение. */
    fun tick() {
        if (session.checkTimeout()) requestResult()
        _timer.value = currentTimer()
    }

    /** Тикер раз в 250 мс: только для отрисовки, срок хранится в сессии. Запускается на время, пока экран виден. */
    suspend fun runTicker() {
        while (true) {
            tick()
            delay(TICK_MILLIS)
        }
    }

    private fun saveAnswer(index: Int, answer: Answer) {
        if (session.setAnswer(index, answer)) {
            val answered = session.isAnswered(index)
            _progress.update { state ->
                if (state.answered.getOrNull(index) == answered) {
                    state
                } else {
                    state.copy(answered = state.answered.toMutableList().also { it[index] = answered })
                }
            }
        } else {
            // Ответ отклонён: тест уже завершён по времени. Откроем результат, если ещё не открыт.
            tick()
        }
    }

    private fun requestResult() {
        if (!resultRequested) {
            resultRequested = true
            _events.trySend(RunEvent.OpenResult)
        }
    }

    private fun currentTimer(): RunTimer {
        val seconds = (session.remainingMillis() + MILLIS_IN_SECOND - 1) / MILLIS_IN_SECOND
        return RunTimer(seconds, seconds <= WARNING_SECONDS)
    }

    companion object {
        private const val TICK_MILLIS = 250L
        private const val MILLIS_IN_SECOND = 1000L
        private const val WARNING_SECONDS = 60L

        /**
         * Фабрика ViewModel. Вызывать только при наличии сессии: экран проверяет это заранее
         * и при отсутствии сессии возвращает пользователя к списку.
         */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val holder = appContainer.sessionHolder
                TestRunViewModel(checkNotNull(holder.current) { "Сессия теста не запущена" }, holder)
            }
        }
    }
}

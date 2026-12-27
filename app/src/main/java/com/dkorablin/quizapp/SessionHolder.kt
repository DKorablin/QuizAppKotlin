package com.dkorablin.quizapp

import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.session.TestSession
import com.dkorablin.quizapp.core.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Хранит текущего пользователя и сессию теста. Сессия создаётся при старте теста и обнуляется при выходе к списку.
 * Переживает поворот экрана, так как не привязана к Activity. `SavedStateHandle` сознательно не используется:
 * после выгрузки процесса сессия не восстанавливается, а пользователь входит заново.
 */
class SessionHolder(private val clock: Clock) {
    @Volatile
    private var session: TestSession? = null
    private val currentUser = MutableStateFlow<CurrentUser?>(null)

    /** Текущая сессия или `null`, если тест не идёт. */
    val current: TestSession? get() = session

    /** Вошедший пользователь или `null`, если вход не выполнен. */
    val user: StateFlow<CurrentUser?> = currentUser.asStateFlow()

    /** Запоминает вошедшего пользователя [user]; тест прежнего пользователя отбрасывается. */
    fun login(user: CurrentUser) {
        clear()
        currentUser.value = user
    }

    /** Завершает работу пользователя вместе с его тестом. */
    fun logout() {
        clear()
        currentUser.value = null
    }

    /** Начинает новое прохождение [test]; прежняя сессия отбрасывается. */
    fun start(test: QuizTest): TestSession = TestSession(test, clock).also { session = it }

    /** Уничтожает сессию и результат. Пользователь остаётся в приложении. */
    fun clear() {
        session = null
    }
}

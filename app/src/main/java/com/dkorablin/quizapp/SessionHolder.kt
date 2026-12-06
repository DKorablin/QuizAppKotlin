package com.dkorablin.quizapp

import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.session.TestSession
import com.dkorablin.quizapp.core.time.Clock

/**
 * Хранит текущую сессию теста. Сессия создаётся при старте теста и обнуляется при выходе к списку (FR-25).
 * Переживает поворот экрана, так как не привязана к Activity. `SavedStateHandle` сознательно не используется:
 * после выгрузки процесса сессия не восстанавливается (FR-26).
 */
class SessionHolder(private val clock: Clock) {
    @Volatile
    private var session: TestSession? = null

    /** Текущая сессия или `null`, если тест не идёт. */
    val current: TestSession? get() = session

    /** Начинает новое прохождение [test]; прежняя сессия отбрасывается. */
    fun start(test: QuizTest): TestSession = TestSession(test, clock).also { session = it }

    /** Уничтожает сессию и результат. */
    fun clear() {
        session = null
    }
}

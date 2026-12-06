package com.dkorablin.quizapp

import android.app.Application

/** Класс приложения. Хранит [AppContainer], который живёт дольше любой Activity. */
class QuizApplication : Application() {
    /** Ручной контейнер зависимостей (Hilt на три экрана не нужен). */
    val container: AppContainer by lazy { AppContainer(this) }
}

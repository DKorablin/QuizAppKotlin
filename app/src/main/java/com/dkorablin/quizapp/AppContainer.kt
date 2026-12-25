package com.dkorablin.quizapp

import android.app.Application
import android.os.SystemClock
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.dkorablin.quizapp.core.catalog.TestCatalog
import com.dkorablin.quizapp.core.scoring.ScoringService
import com.dkorablin.quizapp.core.time.Clock
import com.dkorablin.quizapp.data.AssetTestSource
import com.dkorablin.quizapp.data.db.AppDatabase

/**
 * Ручной контейнер зависимостей. Создаётся один раз в [QuizApplication].
 *
 * Содержит [SessionHolder] с текущей сессией теста: он живёт вне Activity, поэтому сессия
 * переживает поворот экрана, но не сохраняется на диск.
 */
class AppContainer(application: Application) {
    /** Монотонные часы: идут и в режиме сна, не зависят от смены системного времени. */
    val clock: Clock = Clock { SystemClock.elapsedRealtime() }

    /** База данных. Файл открывается при первом запросе, а не при создании контейнера. */
    val database: AppDatabase by lazy { AppDatabase.open(application) }

    /** Каталог тестов из `assets/tests`. */
    val testCatalog: TestCatalog = TestCatalog(AssetTestSource(application.assets))

    /** Единственное место, где хранится текущая сессия. */
    val sessionHolder: SessionHolder = SessionHolder(clock)

    /** Сервис подсчёта результата. */
    val scoringService: ScoringService = ScoringService()
}

/** Контейнер зависимостей из [Fragment]. */
val Fragment.appContainer: AppContainer
    get() = (requireActivity().application as QuizApplication).container

/** Контейнер зависимостей при создании ViewModel. */
val CreationExtras.appContainer: AppContainer
    get() = (checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as QuizApplication).container

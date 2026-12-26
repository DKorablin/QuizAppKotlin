package com.dkorablin.quizapp

import android.app.Application
import android.content.Context
import android.os.SystemClock
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.CreationExtras
import com.dkorablin.quizapp.auth.AuthRepository
import com.dkorablin.quizapp.auth.PasswordHasher
import com.dkorablin.quizapp.auth.RoomAuthRepository
import com.dkorablin.quizapp.core.catalog.TestCatalog
import com.dkorablin.quizapp.core.scoring.ScoringService
import com.dkorablin.quizapp.core.time.Clock
import com.dkorablin.quizapp.data.AssetTestSource
import com.dkorablin.quizapp.data.CoverStorage
import com.dkorablin.quizapp.data.FileCoverStorage
import com.dkorablin.quizapp.data.UriTestSource
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.repository.BundledTestsLoader
import com.dkorablin.quizapp.data.repository.LanguageRepository
import com.dkorablin.quizapp.data.repository.QuestionRepository
import com.dkorablin.quizapp.data.repository.RoomLanguageRepository
import com.dkorablin.quizapp.data.repository.RoomQuestionRepository
import com.dkorablin.quizapp.data.repository.RoomTestImportRepository
import com.dkorablin.quizapp.data.repository.RoomTestManagementRepository
import com.dkorablin.quizapp.data.repository.RoomTestRepository
import com.dkorablin.quizapp.data.repository.RoomTopicRepository
import com.dkorablin.quizapp.data.repository.RoomUserRepository
import com.dkorablin.quizapp.data.repository.TestImportRepository
import com.dkorablin.quizapp.data.repository.TestImporter
import com.dkorablin.quizapp.data.repository.TestManagementRepository
import com.dkorablin.quizapp.data.repository.TestRepository
import com.dkorablin.quizapp.data.repository.TopicRepository
import com.dkorablin.quizapp.data.repository.UserRepository

/**
 * Ручной контейнер зависимостей. Создаётся один раз в [QuizApplication].
 *
 * Содержит [SessionHolder] с пользователем и сессией теста: он живёт вне Activity, поэтому они
 * переживают поворот экрана, но не сохраняются на диск.
 */
class AppContainer(application: Application) {
    /** Монотонные часы: идут и в режиме сна, не зависят от смены системного времени. */
    val clock: Clock = Clock { SystemClock.elapsedRealtime() }

    /** База данных. Файл открывается при первом запросе, а не при создании контейнера. */
    val database: AppDatabase by lazy { AppDatabase.open(application) }

    /** Запись тестов в базу: общая для всех видов импорта. */
    val testImporter: TestImporter by lazy { TestImporter(database) }

    /** Тесты для экранов. При первом чтении в базу загружаются тесты из `assets/tests`. */
    val testRepository: TestRepository by lazy {
        val preferences = application.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        val catalog = TestCatalog(AssetTestSource(application.assets))
        RoomTestRepository(database, BundledTestsLoader(database, catalog, testImporter, preferences))
    }

    /** Ведение тестов преподавателем. */
    val testManagementRepository: TestManagementRepository by lazy {
        RoomTestManagementRepository(database, coverStorage) { sessionHolder.user.value }
    }

    /** Импорт теста из файла, выбранного пользователем. */
    val testImportRepository: TestImportRepository by lazy {
        RoomTestImportRepository(database, testImporter, { UriTestSource(application.contentResolver, it) }) { sessionHolder.user.value }
    }

    /** Файлы обложек. Папки приложения определяются при первом обращении. */
    val coverStorage: CoverStorage by lazy { FileCoverStorage(application.filesDir, application.cacheDir, application.contentResolver) }

    /** Вопросы тестов для преподавателя. */
    val questionRepository: QuestionRepository by lazy { RoomQuestionRepository(database) { sessionHolder.user.value } }

    private val passwordHasher = PasswordHasher()

    /** Проверка логина и пароля. */
    val authRepository: AuthRepository by lazy { RoomAuthRepository(database.userDao(), passwordHasher) }

    /** Единственное место, где хранятся текущий пользователь и сессия теста. */
    val sessionHolder: SessionHolder = SessionHolder(clock)

    /** Справочник языков. */
    val languageRepository: LanguageRepository by lazy { RoomLanguageRepository(database) { sessionHolder.user.value } }

    /** Справочник тем. */
    val topicRepository: TopicRepository by lazy { RoomTopicRepository(database) { sessionHolder.user.value } }

    /** Учётные записи. */
    val userRepository: UserRepository by lazy { RoomUserRepository(database, passwordHasher) { sessionHolder.user.value } }

    /** Сервис подсчёта результата. */
    val scoringService: ScoringService = ScoringService()

    private companion object {
        const val PREFERENCES_NAME = "quizapp"
    }
}

/** Контейнер зависимостей из [Fragment]. */
val Fragment.appContainer: AppContainer
    get() = (requireActivity().application as QuizApplication).container

/** Контейнер зависимостей при создании ViewModel. */
val CreationExtras.appContainer: AppContainer
    get() = (checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as QuizApplication).container

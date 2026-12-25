package com.dkorablin.quizapp.data.repository

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.room.withTransaction
import com.dkorablin.quizapp.core.catalog.CatalogEntry
import com.dkorablin.quizapp.core.catalog.TestCatalog
import com.dkorablin.quizapp.data.db.AppDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Загружает в базу тесты, встроенные в APK, при первом запуске приложения.
 *
 * После успешной загрузки ставится отметка в настройках, поэтому тест, который преподаватель удалил
 * или изменил, при следующем запуске не возвращается. Автором встроенных тестов становится [AUTHOR_LOGIN].
 */
class BundledTestsLoader(
    private val db: AppDatabase,
    private val catalog: TestCatalog,
    private val importer: TestImporter,
    private val preferences: SharedPreferences,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val mutex = Mutex()

    /** Загружает тесты, если это ещё не сделано. Одновременные вызовы ждут завершения первого. */
    suspend fun ensureLoaded() = mutex.withLock {
        withContext(ioDispatcher) {
            if (!preferences.getBoolean(KEY_LOADED, false)) {
                load()
                // Отметка раньше данных опасна: после сбоя питания список тестов остался бы пустым навсегда.
                if (flushToDisk()) preferences.edit { putBoolean(KEY_LOADED, true) }
            }
        }
    }

    private suspend fun load() {
        // Повреждённые файлы в APK не попадают: их отклоняет Gradle-задача validateTests.
        val tests = catalog.load().filterIsInstance<CatalogEntry.Valid>().map { it.test }
        db.withTransaction {
            val authorId = checkNotNull(db.userDao().findByLogin(AUTHOR_LOGIN)) { "В базе нет автора встроенных тестов" }.user.id
            tests.forEach { importer.import(it, TOPIC_IDS[it.id] ?: DEFAULT_TOPIC_ID, authorId) }
        }
    }

    /**
     * Переносит журнал WAL в файл базы: без этого последняя запись может пропасть при отключении питания.
     * Возвращает `false`, если база занята; тогда загрузка повторится при следующем запуске.
     */
    private fun flushToDisk(): Boolean =
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() && it.getInt(0) == 0 }

    private companion object {
        const val KEY_LOADED = "bundledTestsLoaded"
        const val AUTHOR_LOGIN = "teacher"

        /** Темы встроенных тестов: идентификаторы из `database/seed.sql`. */
        val TOPIC_IDS = mapOf(
            "kotlin-basics" to 1L,
            "csharp-basics" to 2L,
            "js-ts-basics" to 3L,
            "html-basics" to 4L,
            "cicd-actions" to 5L
        )

        /** Тема "Импортированные" для встроенных тестов, которых нет в [TOPIC_IDS]. */
        const val DEFAULT_TOPIC_ID = 6L
    }
}

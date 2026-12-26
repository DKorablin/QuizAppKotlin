package com.dkorablin.quizapp.data.repository

import android.net.Uri
import androidx.room.withTransaction
import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.core.catalog.CatalogEntry
import com.dkorablin.quizapp.core.catalog.TestCatalog
import com.dkorablin.quizapp.core.catalog.TestSource
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.parsing.TestFormatError
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.entity.TestStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Файл, выбранный для импорта. */
sealed interface ImportFile {
    /**
     * Файл верен, тест можно импортировать.
     *
     * @property replacedTitle название теста с тем же `id`, который будет заменён, или `null`, если тест новый.
     */
    data class Ready(val test: QuizTest, val replacedTitle: String?) : ImportFile

    /** Файл не прошёл проверку. */
    data class Invalid(val error: TestFormatError) : ImportFile

    /** Тест с таким же `id` принадлежит другому автору, заменить его нельзя. */
    data object Foreign : ImportFile
}

/** Импорт теста из файла JSON. */
interface TestImportRepository {
    /** Читает и проверяет файл [uri]. База не меняется. */
    suspend fun open(uri: Uri): ImportFile

    /**
     * Записывает тест в базу.
     *
     * Новый тест становится черновиком текущего пользователя в теме [topicId]. Если тест с таким `id` уже есть,
     * заменяются его настройки и вопросы, а тема, автор, статус и обложка остаются прежними.
     *
     * @param topicId тема нового теста; при замене не используется.
     */
    suspend fun import(test: QuizTest, topicId: Long?): ChangeResult
}

/**
 * Импорт в базу данных. Права проверяются до записи.
 *
 * @param openSource возвращает источник для чтения выбранного файла.
 * @param currentUser возвращает пользователя, который работает с приложением.
 */
class RoomTestImportRepository(
    private val db: AppDatabase,
    private val importer: TestImporter,
    private val openSource: (Uri) -> TestSource,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val currentUser: () -> CurrentUser?
) : TestImportRepository {
    override suspend fun open(uri: Uri): ImportFile =
        when (val entry = withContext(dispatcher) { TestCatalog(openSource(uri)).load().single() }) {
            is CatalogEntry.Corrupted -> ImportFile.Invalid(entry.error)
            is CatalogEntry.Valid -> {
                val existing = db.testDao().findByExternalId(entry.test.id)
                if (existing == null || AccessPolicy.canEditTest(currentUser(), existing.authorId)) {
                    ImportFile.Ready(entry.test, existing?.title)
                } else {
                    ImportFile.Foreign
                }
            }
        }

    override suspend fun import(test: QuizTest, topicId: Long?): ChangeResult {
        val user = currentUser()
        if (user == null || !AccessPolicy.canManageReferences(user)) return ChangeResult.DENIED
        return db.withTransaction {
            val existing = db.testDao().findByExternalId(test.id)
            val topic = existing?.topicId ?: topicId
            when {
                existing != null && !AccessPolicy.canEditTest(user, existing.authorId) -> ChangeResult.DENIED
                topic == null || db.topicDao().findById(topic) == null -> ChangeResult.NOT_FOUND
                else -> ChangeResult.DONE.also { importer.import(test, topic, user.id, newStatus = TestStatus.DRAFT) }
            }
        }
    }
}

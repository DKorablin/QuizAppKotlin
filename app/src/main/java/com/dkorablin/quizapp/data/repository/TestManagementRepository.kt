package com.dkorablin.quizapp.data.repository

import androidx.room.withTransaction
import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.core.parsing.TestFormatError
import com.dkorablin.quizapp.data.CoverStorage
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.dao.TestSummary
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Настройки теста, которые задаёт преподаватель.
 *
 * @property coverPath путь к файлу обложки (`Tests.CoverPath`) или `null`, если её нет.
 * @property status опубликованный тест виден студентам, поэтому перед сохранением он проверяется.
 */
data class TestSettings(
    val topicId: Long,
    val title: String,
    val description: String?,
    val timeLimitSeconds: Int,
    val passPercent: Int,
    val shuffleQuestions: Boolean,
    val shuffleOptions: Boolean,
    val showCorrectAnswers: Boolean,
    val status: TestStatus,
    val coverPath: String? = null
)

/**
 * Итог сохранения теста.
 *
 * @property errors что нужно исправить, чтобы опубликовать тест; заполнено только при [ChangeResult.INVALID].
 */
data class TestSaveResult(val result: ChangeResult, val errors: List<TestFormatError> = emptyList())

/** Ведение тестов: в отличие от [TestRepository] показывает и черновики. */
interface TestManagementRepository {
    /** Тесты, которые может изменять текущий пользователь; список обновляется при изменении данных. */
    fun observeEditable(): Flow<List<TestSummary>>

    /** Тест по идентификатору или `null`, если он удалён либо текущий пользователь не может его изменять. */
    suspend fun find(id: Long): TestEntity?

    /**
     * Создаёт тест (идентификатор 0) или меняет настройки существующего.
     *
     * Автором нового теста становится текущий пользователь. У существующего вопросы и автор не меняются.
     * Тест со статусом [TestStatus.PUBLISHED] сначала проверяется. Если он не прошёл проверку, в базе ничего не меняется.
     */
    suspend fun save(id: Long, settings: TestSettings): TestSaveResult

    /** Удаляет тест вместе с вопросами. Попытки остаются, но теряют ссылку на тест. */
    suspend fun delete(id: Long): ChangeResult
}

/**
 * Ведение тестов в базе данных. Права проверяются до изменения данных.
 *
 * @param covers файлы обложек: прежний файл удаляется, когда он больше не нужен.
 * @param currentUser возвращает пользователя, который работает с приложением.
 * @param now возвращает текущее время в миллисекундах.
 */
class RoomTestManagementRepository(
    private val db: AppDatabase,
    private val covers: CoverStorage,
    private val now: () -> Long = System::currentTimeMillis,
    private val currentUser: () -> CurrentUser?
) : TestManagementRepository {
    private val validator = PublicationValidator()

    override fun observeEditable(): Flow<List<TestSummary>> = db.testDao().observeList().map { tests ->
        val user = currentUser()
        tests.filter { AccessPolicy.canEditTest(user, it.test.authorId) }
    }

    override suspend fun find(id: Long): TestEntity? =
        db.testDao().findById(id)?.takeIf { AccessPolicy.canEditTest(currentUser(), it.authorId) }

    override suspend fun save(id: Long, settings: TestSettings): TestSaveResult {
        val user = currentUser()
        if (user == null || !AccessPolicy.canCreateTests(user)) return TestSaveResult(ChangeResult.DENIED)
        var oldCover: String? = null
        // Проверка и запись идут в одной транзакции, чтобы вопросы между ними не изменились.
        val saved = db.withTransaction {
            val old = if (id == 0L) null else db.testDao().findById(id)
            oldCover = old?.coverPath
            when {
                id == 0L -> write(newTest(user.id, settings))
                old == null -> TestSaveResult(ChangeResult.NOT_FOUND)
                !AccessPolicy.canEditTest(user, old.authorId) -> TestSaveResult(ChangeResult.DENIED)
                else -> write(old.with(settings))
            }
        }
        if (saved.result == ChangeResult.DONE && oldCover != settings.coverPath) deleteCover(oldCover)
        return saved
    }

    /** Файл удаляется только после завершения транзакции: если она отменится, тест останется с обложкой. */
    private suspend fun deleteCover(path: String?) {
        if (path != null) covers.delete(path)
    }

    private suspend fun write(test: TestEntity): TestSaveResult {
        val errors = if (test.status == TestStatus.PUBLISHED) {
            validator.findErrors(test.toQuizTest(db.questionDao().getByTest(test.id)))
        } else {
            emptyList()
        }
        if (errors.isNotEmpty()) return TestSaveResult(ChangeResult.INVALID, errors)
        if (test.id == 0L) db.testDao().insert(test) else db.testDao().update(test)
        return TestSaveResult(ChangeResult.DONE)
    }

    private fun newTest(authorId: Long, settings: TestSettings): TestEntity {
        val timestamp = now()
        return TestEntity(
            externalId = UUID.randomUUID().toString(),
            topicId = settings.topicId,
            authorId = authorId,
            title = settings.title,
            description = settings.description,
            timeLimitSeconds = settings.timeLimitSeconds,
            passPercent = settings.passPercent,
            sortOrder = null,
            shuffleQuestions = settings.shuffleQuestions,
            shuffleOptions = settings.shuffleOptions,
            showCorrectAnswers = settings.showCorrectAnswers,
            status = settings.status,
            coverPath = settings.coverPath,
            createdAt = timestamp,
            updatedAt = timestamp
        )
    }

    private fun TestEntity.with(settings: TestSettings) = copy(
        topicId = settings.topicId,
        title = settings.title,
        description = settings.description,
        timeLimitSeconds = settings.timeLimitSeconds,
        passPercent = settings.passPercent,
        shuffleQuestions = settings.shuffleQuestions,
        shuffleOptions = settings.shuffleOptions,
        showCorrectAnswers = settings.showCorrectAnswers,
        status = settings.status,
        coverPath = settings.coverPath,
        updatedAt = now()
    )

    override suspend fun delete(id: Long): ChangeResult {
        if (!AccessPolicy.canCreateTests(currentUser())) return ChangeResult.DENIED
        var cover: String? = null
        val result = db.withTransaction {
            val test = db.testDao().findById(id)
            cover = test?.coverPath
            when {
                test == null -> ChangeResult.NOT_FOUND
                !AccessPolicy.canEditTest(currentUser(), test.authorId) -> ChangeResult.DENIED
                else -> ChangeResult.DONE.also { db.testDao().deleteById(id) }
            }
        }
        if (result == ChangeResult.DONE) deleteCover(cover)
        return result
    }
}

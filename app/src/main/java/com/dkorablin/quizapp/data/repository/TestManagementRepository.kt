package com.dkorablin.quizapp.data.repository

import androidx.room.withTransaction
import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.dao.TestSummary
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Настройки теста, которые задаёт преподаватель. */
data class TestSettings(
    val topicId: Long,
    val title: String,
    val description: String?,
    val timeLimitSeconds: Int,
    val passPercent: Int,
    val shuffleQuestions: Boolean,
    val shuffleOptions: Boolean,
    val showCorrectAnswers: Boolean
)

/** Ведение тестов: в отличие от [TestRepository] показывает и черновики. */
interface TestManagementRepository {
    /** Тесты, которые может изменять текущий пользователь; список обновляется при изменении данных. */
    fun observeEditable(): Flow<List<TestSummary>>

    /** Тест по идентификатору или `null`, если он удалён либо текущий пользователь не может его изменять. */
    suspend fun find(id: Long): TestEntity?

    /**
     * Создаёт тест (идентификатор 0) или меняет настройки существующего.
     *
     * Новый тест становится черновиком текущего пользователя. У существующего вопросы, автор и статус не меняются.
     */
    suspend fun save(id: Long, settings: TestSettings): ChangeResult

    /** Удаляет тест вместе с вопросами. Попытки остаются, но теряют ссылку на тест. */
    suspend fun delete(id: Long): ChangeResult
}

/**
 * Ведение тестов в базе данных. Права проверяются до изменения данных.
 *
 * @param currentUser возвращает пользователя, который работает с приложением.
 * @param now возвращает текущее время в миллисекундах.
 */
class RoomTestManagementRepository(
    private val db: AppDatabase,
    private val now: () -> Long = System::currentTimeMillis,
    private val currentUser: () -> CurrentUser?
) : TestManagementRepository {
    override fun observeEditable(): Flow<List<TestSummary>> = db.testDao().observeList().map { tests ->
        val user = currentUser()
        tests.filter { AccessPolicy.canEditTest(user, it.test.authorId) }
    }

    override suspend fun find(id: Long): TestEntity? =
        db.testDao().findById(id)?.takeIf { AccessPolicy.canEditTest(currentUser(), it.authorId) }

    override suspend fun save(id: Long, settings: TestSettings): ChangeResult {
        val user = currentUser()
        if (user == null || !AccessPolicy.canCreateTests(user)) return ChangeResult.DENIED
        if (id == 0L) {
            db.testDao().insert(newTest(user.id, settings))
            return ChangeResult.DONE
        }
        return db.withTransaction {
            val test = db.testDao().findById(id)
            when {
                test == null -> ChangeResult.NOT_FOUND
                !AccessPolicy.canEditTest(user, test.authorId) -> ChangeResult.DENIED
                else -> ChangeResult.DONE.also { db.testDao().update(test.with(settings)) }
            }
        }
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
            status = TestStatus.DRAFT,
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
        updatedAt = now()
    )

    override suspend fun delete(id: Long): ChangeResult {
        if (!AccessPolicy.canCreateTests(currentUser())) return ChangeResult.DENIED
        return db.withTransaction {
            val test = db.testDao().findById(id)
            when {
                test == null -> ChangeResult.NOT_FOUND
                !AccessPolicy.canEditTest(currentUser(), test.authorId) -> ChangeResult.DENIED
                else -> ChangeResult.DONE.also { db.testDao().deleteById(id) }
            }
        }
    }
}

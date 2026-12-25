package com.dkorablin.quizapp.data.repository

import androidx.room.withTransaction
import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.dao.TestSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Ведение тестов: в отличие от [TestRepository] показывает и черновики. */
interface TestManagementRepository {
    /** Тесты, которые может изменять текущий пользователь; список обновляется при изменении данных. */
    fun observeEditable(): Flow<List<TestSummary>>

    /** Удаляет тест вместе с вопросами. Попытки остаются, но теряют ссылку на тест. */
    suspend fun delete(id: Long): ChangeResult
}

/**
 * Ведение тестов в базе данных. Права проверяются до изменения данных.
 *
 * @param currentUser возвращает пользователя, который работает с приложением.
 */
class RoomTestManagementRepository(private val db: AppDatabase, private val currentUser: () -> CurrentUser?) : TestManagementRepository {
    override fun observeEditable(): Flow<List<TestSummary>> = db.testDao().observeList().map { tests ->
        val user = currentUser()
        tests.filter { AccessPolicy.canEditTest(user, it.test.authorId) }
    }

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

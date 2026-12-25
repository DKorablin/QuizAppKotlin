package com.dkorablin.quizapp.data.repository

import androidx.room.withTransaction
import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.dao.TopicDetails
import com.dkorablin.quizapp.data.db.entity.TopicEntity
import kotlinx.coroutines.flow.Flow

/** Справочник тем. */
interface TopicRepository {
    /** Все темы с языком и количеством тестов; список обновляется при изменении данных. */
    fun observeAll(): Flow<List<TopicDetails>>

    /** Тема по идентификатору или `null`, если она удалена. */
    suspend fun find(id: Long): TopicEntity?

    /** Добавляет тему (идентификатор 0) или сохраняет изменения. Повтор ищется среди тем того же языка без учёта регистра. */
    suspend fun save(topic: TopicEntity): ChangeResult

    /** Удаляет тему, если в ней нет тестов. */
    suspend fun delete(id: Long): ChangeResult
}

/**
 * Справочник тем в базе данных. Права проверяются до обращения к базе.
 *
 * @param currentUser возвращает пользователя, который работает с приложением.
 */
class RoomTopicRepository(private val db: AppDatabase, private val currentUser: () -> CurrentUser?) : TopicRepository {
    private val topics = db.topicDao()

    override fun observeAll(): Flow<List<TopicDetails>> = topics.observeAll()

    override suspend fun find(id: Long): TopicEntity? = topics.findById(id)

    override suspend fun save(topic: TopicEntity): ChangeResult {
        if (!AccessPolicy.canManageReferences(currentUser())) return ChangeResult.DENIED
        return db.withTransaction {
            // Уникальный индекс не замечает повтор темы без языка и не сравнивает кириллицу без учёта регистра.
            val isDuplicate = topics.getAll().any {
                it.id != topic.id && it.languageId == topic.languageId && it.name.equals(topic.name, ignoreCase = true)
            }
            when {
                isDuplicate -> ChangeResult.DUPLICATE
                topic.id == 0L -> ChangeResult.DONE.also { topics.insert(topic) }
                topics.update(topic) == 0 -> ChangeResult.NOT_FOUND
                else -> ChangeResult.DONE
            }
        }
    }

    override suspend fun delete(id: Long): ChangeResult {
        if (!AccessPolicy.canManageReferences(currentUser())) return ChangeResult.DENIED
        return db.withTransaction {
            when {
                topics.countTests(id) > 0 -> ChangeResult.IN_USE
                topics.deleteById(id) == 0 -> ChangeResult.NOT_FOUND
                else -> ChangeResult.DONE
            }
        }
    }
}

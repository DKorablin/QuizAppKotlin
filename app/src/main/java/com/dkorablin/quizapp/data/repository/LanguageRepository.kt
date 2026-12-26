package com.dkorablin.quizapp.data.repository

import androidx.room.withTransaction
import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.data.db.AppDatabase
import com.dkorablin.quizapp.data.db.entity.LanguageEntity
import kotlinx.coroutines.flow.Flow

/** Справочник языков. */
interface LanguageRepository {
    /** Все языки по названию; список обновляется при изменении данных. */
    fun observeAll(): Flow<List<LanguageEntity>>

    /** Язык по идентификатору или `null`, если он удалён. */
    suspend fun find(id: Long): LanguageEntity?

    /** Добавляет язык (идентификатор 0) или сохраняет изменения. Повтор названия ищется без учёта регистра. */
    suspend fun save(language: LanguageEntity): ChangeResult

    /** Удаляет язык, если к нему не привязаны темы. */
    suspend fun delete(id: Long): ChangeResult
}

/**
 * Справочник языков в базе данных. Права проверяются до обращения к базе.
 *
 * @param currentUser возвращает пользователя, который работает с приложением.
 */
class RoomLanguageRepository(private val db: AppDatabase, private val currentUser: () -> CurrentUser?) : LanguageRepository {
    private val languages = db.languageDao()

    override fun observeAll(): Flow<List<LanguageEntity>> = languages.observeAll()

    override suspend fun find(id: Long): LanguageEntity? = languages.findById(id)

    override suspend fun save(language: LanguageEntity): ChangeResult {
        if (!AccessPolicy.canManageReferences(currentUser())) return ChangeResult.DENIED
        return db.withTransaction {
            // SQLite не умеет сравнивать кириллицу без учёта регистра, поэтому названия сравниваются здесь.
            val isDuplicate = languages.getAll().any { it.id != language.id && it.name.equals(language.name, ignoreCase = true) }
            when {
                isDuplicate -> ChangeResult.DUPLICATE
                language.id == 0L -> ChangeResult.DONE.also { languages.insert(language) }
                languages.update(language) == 0 -> ChangeResult.NOT_FOUND
                else -> ChangeResult.DONE
            }
        }
    }

    override suspend fun delete(id: Long): ChangeResult {
        if (!AccessPolicy.canManageReferences(currentUser())) return ChangeResult.DENIED
        return db.withTransaction {
            when {
                languages.countTopics(id) > 0 -> ChangeResult.IN_USE
                languages.deleteById(id) == 0 -> ChangeResult.NOT_FOUND
                else -> ChangeResult.DONE
            }
        }
    }
}

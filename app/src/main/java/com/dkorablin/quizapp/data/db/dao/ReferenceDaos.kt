package com.dkorablin.quizapp.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.dkorablin.quizapp.data.db.entity.LanguageEntity
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.QuestionTypeEntity
import com.dkorablin.quizapp.data.db.entity.SourceEntity
import com.dkorablin.quizapp.data.db.entity.TopicEntity
import kotlinx.coroutines.flow.Flow

/**
 * Тема для списка справочника.
 *
 * @property languageName название языка или `null`, если тема не связана с языком.
 * @property testCount количество тестов темы: тему с тестами удалить нельзя.
 */
data class TopicDetails(
    @Embedded val topic: TopicEntity,
    @ColumnInfo(name = "LanguageName") val languageName: String?,
    @ColumnInfo(name = "TestCount") val testCount: Int
)

/** Доступ к языкам. */
@Dao
interface LanguageDao {
    /** Все языки по названию; список обновляется при изменении данных. */
    @Query("SELECT * FROM Languages ORDER BY Name")
    fun observeAll(): Flow<List<LanguageEntity>>

    /** Все языки по названию на текущий момент. */
    @Query("SELECT * FROM Languages ORDER BY Name")
    suspend fun getAll(): List<LanguageEntity>

    /** Язык по идентификатору. */
    @Query("SELECT * FROM Languages WHERE Id = :id")
    suspend fun findById(id: Long): LanguageEntity?

    /** Количество тем языка: язык с темами удалить нельзя. */
    @Query("SELECT COUNT(*) FROM Topics WHERE LanguageId = :id")
    suspend fun countTopics(id: Long): Int

    /**
     * Добавляет язык и возвращает его идентификатор.
     *
     * @throws android.database.sqlite.SQLiteConstraintException если такое название уже есть.
     */
    @Insert
    suspend fun insert(language: LanguageEntity): Long

    /** Сохраняет изменения языка и возвращает количество изменённых записей. */
    @Update
    suspend fun update(language: LanguageEntity): Int

    /**
     * Удаляет язык и возвращает количество удалённых записей.
     *
     * @throws android.database.sqlite.SQLiteConstraintException если у языка есть темы.
     */
    @Query("DELETE FROM Languages WHERE Id = :id")
    suspend fun deleteById(id: Long): Int
}

/** Доступ к темам. */
@Dao
interface TopicDao {
    /** Все темы с языком и количеством тестов; список обновляется при изменении данных. */
    @Query(
        """
        SELECT Topics.*, Languages.Name AS LanguageName,
            (SELECT COUNT(*) FROM Tests WHERE Tests.TopicId = Topics.Id) AS TestCount
        FROM Topics LEFT JOIN Languages ON Languages.Id = Topics.LanguageId
        ORDER BY Languages.Name, Topics.Name
        """
    )
    fun observeAll(): Flow<List<TopicDetails>>

    /** Все темы на текущий момент. */
    @Query("SELECT * FROM Topics ORDER BY Id")
    suspend fun getAll(): List<TopicEntity>

    /** Тема по идентификатору. */
    @Query("SELECT * FROM Topics WHERE Id = :id")
    suspend fun findById(id: Long): TopicEntity?

    /** Тема по языку и названию. При [languageId], равном `null`, ищет среди тем без языка. */
    @Query("SELECT * FROM Topics WHERE LanguageId IS :languageId AND Name = :name LIMIT 1")
    suspend fun find(languageId: Long?, name: String): TopicEntity?

    /** Количество тестов темы. */
    @Query("SELECT COUNT(*) FROM Tests WHERE TopicId = :id")
    suspend fun countTests(id: Long): Int

    /**
     * Добавляет тему и возвращает её идентификатор. Повтор темы без языка база не отклоняет,
     * его нужно проверить заранее через [find].
     *
     * @throws android.database.sqlite.SQLiteConstraintException если у языка уже есть такая тема.
     */
    @Insert
    suspend fun insert(topic: TopicEntity): Long

    /** Сохраняет изменения темы и возвращает количество изменённых записей. */
    @Update
    suspend fun update(topic: TopicEntity): Int

    /**
     * Удаляет тему и возвращает количество удалённых записей.
     *
     * @throws android.database.sqlite.SQLiteConstraintException если у темы есть тесты.
     */
    @Query("DELETE FROM Topics WHERE Id = :id")
    suspend fun deleteById(id: Long): Int
}

/** Доступ к источникам тестов на GitHub. */
@Dao
interface SourceDao {
    /** Все источники по названию; список обновляется при изменении данных. */
    @Query("SELECT * FROM Sources ORDER BY Name")
    fun observeAll(): Flow<List<SourceEntity>>

    /** Источник по идентификатору. */
    @Query("SELECT * FROM Sources WHERE Id = :id")
    suspend fun findById(id: Long): SourceEntity?

    /**
     * Добавляет источник и возвращает его идентификатор.
     *
     * @throws android.database.sqlite.SQLiteConstraintException если такой каталог уже добавлен.
     */
    @Insert
    suspend fun insert(source: SourceEntity): Long

    /** Сохраняет изменения источника и возвращает количество изменённых записей. */
    @Update
    suspend fun update(source: SourceEntity): Int

    /** Записывает время последнего импорта. */
    @Query("UPDATE Sources SET LastSyncAt = :syncedAt WHERE Id = :id")
    suspend fun updateLastSync(id: Long, syncedAt: Long): Int

    /** Удаляет источник. Загруженные из него тесты остаются, журнал импорта удаляется. */
    @Query("DELETE FROM Sources WHERE Id = :id")
    suspend fun deleteById(id: Long): Int
}

/** Доступ к типам вопросов. Набор типов постоянный, приложение его не меняет. */
@Dao
interface QuestionTypeDao {
    /** Все типы вопросов в порядке добавления. */
    @Query("SELECT * FROM QuestionTypes ORDER BY Id")
    suspend fun getAll(): List<QuestionTypeEntity>

    /** Тип вопроса по коду или `null`, если его нет. */
    @Query("SELECT * FROM QuestionTypes WHERE Code = :code")
    suspend fun findByCode(code: QuestionTypeCode): QuestionTypeEntity?

    /** Добавляет тип вопроса и возвращает его идентификатор. */
    @Insert
    suspend fun insert(type: QuestionTypeEntity): Long
}

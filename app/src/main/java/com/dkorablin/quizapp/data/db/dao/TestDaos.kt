package com.dkorablin.quizapp.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.dkorablin.quizapp.data.db.entity.AcceptedAnswerEntity
import com.dkorablin.quizapp.data.db.entity.OptionEntity
import com.dkorablin.quizapp.data.db.entity.QuestionEntity
import com.dkorablin.quizapp.data.db.entity.QuestionTypeEntity
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import kotlinx.coroutines.flow.Flow

/** Тест для списка: без вопросов, но с их количеством и названием темы. */
data class TestSummary(
    @Embedded val test: TestEntity,
    @ColumnInfo(name = "TopicName") val topicName: String,
    @ColumnInfo(name = "QuestionCount") val questionCount: Int
)

/**
 * Вопрос с типом и вариантами. База не гарантирует порядок [options] и [acceptedAnswers],
 * поэтому перед использованием их нужно упорядочить по `position`.
 */
data class QuestionWithAnswers(
    @Embedded val question: QuestionEntity,
    @Relation(parentColumn = "TypeId", entityColumn = "Id") val type: QuestionTypeEntity,
    @Relation(parentColumn = "Id", entityColumn = "QuestionId") val options: List<OptionEntity>,
    @Relation(parentColumn = "Id", entityColumn = "QuestionId") val acceptedAnswers: List<AcceptedAnswerEntity>
)

/** Доступ к тестам. */
@Dao
interface TestDao {
    /**
     * Тесты для списка; список обновляется при изменении данных. Параметр, равный `null`, не ограничивает выборку.
     *
     * @param status только тесты с этим статусом.
     * @param authorId только тесты этого автора.
     * @param topicId только тесты этой темы.
     */
    @Query(
        """
        SELECT Tests.*, Topics.Name AS TopicName,
            (SELECT COUNT(*) FROM Questions WHERE Questions.TestId = Tests.Id) AS QuestionCount
        FROM Tests INNER JOIN Topics ON Topics.Id = Tests.TopicId
        WHERE (:status IS NULL OR Tests.Status = :status)
            AND (:authorId IS NULL OR Tests.AuthorId = :authorId)
            AND (:topicId IS NULL OR Tests.TopicId = :topicId)
        ORDER BY Tests.SortOrder IS NULL, Tests.SortOrder, Tests.Title
        """
    )
    fun observeList(status: TestStatus? = null, authorId: Long? = null, topicId: Long? = null): Flow<List<TestSummary>>

    /** Тест без вопросов по идентификатору. */
    @Query("SELECT * FROM Tests WHERE Id = :id")
    suspend fun findById(id: Long): TestEntity?

    /** Тест по полю `id` из JSON-файла. */
    @Query("SELECT * FROM Tests WHERE ExternalId = :externalId")
    suspend fun findByExternalId(externalId: String): TestEntity?

    /**
     * Добавляет тест и возвращает его идентификатор.
     *
     * @throws android.database.sqlite.SQLiteConstraintException если `ExternalId` уже занят.
     */
    @Insert
    suspend fun insert(test: TestEntity): Long

    /** Сохраняет изменения теста и возвращает количество изменённых записей. */
    @Update
    suspend fun update(test: TestEntity): Int

    /** Удаляет тест вместе с вопросами. Попытки остаются, но теряют ссылку на тест. */
    @Query("DELETE FROM Tests WHERE Id = :id")
    suspend fun deleteById(id: Long): Int
}

/** Доступ к вопросам. */
@Dao
interface QuestionDao {
    /** Вопросы теста с вариантами по порядку; список обновляется при изменении данных. */
    @Transaction
    @Query("SELECT * FROM Questions WHERE TestId = :testId ORDER BY Position")
    fun observeByTest(testId: Long): Flow<List<QuestionWithAnswers>>

    /** Вопросы теста с вариантами по порядку. */
    @Transaction
    @Query("SELECT * FROM Questions WHERE TestId = :testId ORDER BY Position")
    suspend fun getByTest(testId: Long): List<QuestionWithAnswers>

    /** Вопрос с вариантами по идентификатору. */
    @Transaction
    @Query("SELECT * FROM Questions WHERE Id = :id")
    suspend fun findById(id: Long): QuestionWithAnswers?

    /** Номер последнего вопроса теста или 0, если вопросов нет. */
    @Query("SELECT COALESCE(MAX(Position), 0) FROM Questions WHERE TestId = :testId")
    suspend fun lastPosition(testId: Long): Int

    /** Добавляет вопрос и возвращает его идентификатор. */
    @Insert
    suspend fun insert(question: QuestionEntity): Long

    /** Сохраняет изменения вопроса и возвращает количество изменённых записей. */
    @Update
    suspend fun update(question: QuestionEntity): Int

    /** Удаляет вопрос вместе с вариантами. Номера остальных вопросов исправляет [closeGap]. */
    @Query("DELETE FROM Questions WHERE Id = :id")
    suspend fun deleteById(id: Long): Int

    /** Удаляет все вопросы теста. */
    @Query("DELETE FROM Questions WHERE TestId = :testId")
    suspend fun deleteByTest(testId: Long): Int

    /** Сдвигает на один номер назад вопросы, стоящие после удалённого вопроса с номером [position]. */
    @Query("UPDATE Questions SET Position = Position - 1 WHERE TestId = :testId AND Position > :position")
    suspend fun closeGap(testId: Long, position: Int): Int
}

/** Доступ к вариантам ответа. Варианты читаются вместе с вопросом через [QuestionDao]. */
@Dao
interface OptionDao {
    /** Добавляет варианты и возвращает их идентификаторы в том же порядке. */
    @Insert
    suspend fun insertAll(options: List<OptionEntity>): List<Long>

    /** Удаляет все варианты вопроса. */
    @Query("DELETE FROM Options WHERE QuestionId = :questionId")
    suspend fun deleteByQuestion(questionId: Long): Int
}

/** Доступ к допустимым ответам textBox. Ответы читаются вместе с вопросом через [QuestionDao]. */
@Dao
interface AcceptedAnswerDao {
    /** Добавляет допустимые ответы и возвращает их идентификаторы в том же порядке. */
    @Insert
    suspend fun insertAll(answers: List<AcceptedAnswerEntity>): List<Long>

    /** Удаляет все допустимые ответы вопроса. */
    @Query("DELETE FROM AcceptedAnswers WHERE QuestionId = :questionId")
    suspend fun deleteByQuestion(questionId: Long): Int
}

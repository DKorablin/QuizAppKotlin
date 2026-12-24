package com.dkorablin.quizapp.data.db.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import com.dkorablin.quizapp.data.db.entity.AttemptAnswerEntity
import com.dkorablin.quizapp.data.db.entity.AttemptAnswerOptionEntity
import com.dkorablin.quizapp.data.db.entity.AttemptEntity
import com.dkorablin.quizapp.data.db.entity.QuestionTypeEntity
import kotlinx.coroutines.flow.Flow

/** Попытка вместе с логином и именем студента. */
data class AttemptWithUser(
    @Embedded val attempt: AttemptEntity,
    @ColumnInfo(name = "Login") val login: String,
    @ColumnInfo(name = "FullName") val fullName: String
)

/**
 * Ответ попытки с типом вопроса и снимком вариантов. База не гарантирует порядок [options],
 * поэтому перед использованием их нужно упорядочить по `position`.
 */
data class AttemptAnswerWithOptions(
    @Embedded val answer: AttemptAnswerEntity,
    @Relation(parentColumn = "TypeId", entityColumn = "Id") val type: QuestionTypeEntity,
    @Relation(parentColumn = "Id", entityColumn = "AttemptAnswerId") val options: List<AttemptAnswerOptionEntity>
)

/** Доступ к попыткам. */
@Dao
interface AttemptDao {
    /** Попытки пользователя, начиная с последней; список обновляется при изменении данных. */
    @Query("SELECT * FROM Attempts WHERE UserId = :userId ORDER BY StartedAt DESC, Id DESC")
    fun observeByUser(userId: Long): Flow<List<AttemptEntity>>

    /** Попытки по тесту с именами студентов, начиная с последней; список обновляется при изменении данных. */
    @Query(
        """
        SELECT Attempts.*, Users.Login AS Login, Users.FullName AS FullName
        FROM Attempts INNER JOIN Users ON Users.Id = Attempts.UserId
        WHERE Attempts.TestId = :testId
        ORDER BY Attempts.StartedAt DESC, Attempts.Id DESC
        """
    )
    fun observeByTest(testId: Long): Flow<List<AttemptWithUser>>

    /** Попытка по идентификатору. */
    @Query("SELECT * FROM Attempts WHERE Id = :id")
    suspend fun findById(id: Long): AttemptEntity?

    /** Средний процент по тесту или `null`, если попыток нет. */
    @Query("SELECT AVG(Percent) FROM Attempts WHERE TestId = :testId")
    fun observeAveragePercent(testId: Long): Flow<Double?>

    /** Добавляет попытку и возвращает её идентификатор. */
    @Insert
    suspend fun insert(attempt: AttemptEntity): Long

    /** Сохраняет комментарий преподавателя; `null` удаляет его. */
    @Query("UPDATE Attempts SET TeacherComment = :comment WHERE Id = :id")
    suspend fun updateComment(id: Long, comment: String?): Int
}

/** Доступ к ответам попыток. */
@Dao
interface AttemptAnswerDao {
    /** Ответы попытки с вариантами в порядке показа вопросов. */
    @Transaction
    @Query("SELECT * FROM AttemptAnswers WHERE AttemptId = :attemptId ORDER BY Position")
    suspend fun getByAttempt(attemptId: Long): List<AttemptAnswerWithOptions>

    /** Добавляет ответ и возвращает его идентификатор. */
    @Insert
    suspend fun insert(answer: AttemptAnswerEntity): Long
}

/** Доступ к снимкам вариантов. Варианты читаются вместе с ответом через [AttemptAnswerDao]. */
@Dao
interface AttemptAnswerOptionDao {
    /** Добавляет снимки вариантов. */
    @Insert
    suspend fun insertAll(options: List<AttemptAnswerOptionEntity>)
}

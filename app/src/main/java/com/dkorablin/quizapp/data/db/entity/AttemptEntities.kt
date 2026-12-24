package com.dkorablin.quizapp.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dkorablin.quizapp.core.scoring.QuestionStatus

/**
 * Попытка прохождения теста.
 *
 * Название, проходной балл и показ ответов скопированы из теста на момент прохождения, поэтому правка
 * или удаление теста не меняет историю: обнуляется только ссылка [testId].
 *
 * @property startedAt дата и время начала по системным часам.
 * @property elapsedMillis затраченное время по монотонным часам.
 */
@Entity(
    tableName = "Attempts",
    foreignKeys = [
        ForeignKey(entity = UserEntity::class, parentColumns = ["Id"], childColumns = ["UserId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = TestEntity::class, parentColumns = ["Id"], childColumns = ["TestId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("UserId"), Index("TestId")]
)
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "UserId") val userId: Long,
    @ColumnInfo(name = "TestId") val testId: Long?,
    @ColumnInfo(name = "TestTitle") val testTitle: String,
    @ColumnInfo(name = "PassPercent") val passPercent: Int,
    @ColumnInfo(name = "ShowCorrectAnswers") val showCorrectAnswers: Boolean,
    @ColumnInfo(name = "TotalCount") val totalCount: Int,
    @ColumnInfo(name = "CorrectCount") val correctCount: Int,
    @ColumnInfo(name = "IncorrectCount") val incorrectCount: Int,
    @ColumnInfo(name = "UnansweredCount") val unansweredCount: Int,
    @ColumnInfo(name = "Percent") val percent: Int,
    @ColumnInfo(name = "IsPassed") val isPassed: Boolean,
    @ColumnInfo(name = "IsTimedOut") val isTimedOut: Boolean,
    @ColumnInfo(name = "StartedAt") val startedAt: Long,
    @ColumnInfo(name = "ElapsedMillis") val elapsedMillis: Long,
    @ColumnInfo(name = "TeacherComment") val teacherComment: String? = null
)

/**
 * Ответ на вопрос в попытке вместе со снимком вопроса.
 *
 * @property position порядок показа в попытке, с 1.
 * @property questionNumber исходный номер вопроса в тесте.
 * @property answerText введённый текст (только textBox).
 * @property correctText допустимые ответы через перевод строки (только textBox).
 */
@Entity(
    tableName = "AttemptAnswers",
    foreignKeys = [
        ForeignKey(entity = AttemptEntity::class, parentColumns = ["Id"], childColumns = ["AttemptId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = QuestionEntity::class, parentColumns = ["Id"], childColumns = ["QuestionId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = QuestionTypeEntity::class, parentColumns = ["Id"], childColumns = ["TypeId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("AttemptId"), Index("QuestionId"), Index("TypeId")]
)
data class AttemptAnswerEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "AttemptId") val attemptId: Long,
    @ColumnInfo(name = "QuestionId") val questionId: Long?,
    @ColumnInfo(name = "TypeId") val typeId: Long,
    @ColumnInfo(name = "Position") val position: Int,
    @ColumnInfo(name = "QuestionNumber") val questionNumber: Int,
    @ColumnInfo(name = "QuestionText") val questionText: String,
    @ColumnInfo(name = "Explanation") val explanation: String?,
    @ColumnInfo(name = "AnswerText") val answerText: String?,
    @ColumnInfo(name = "CorrectText") val correctText: String?,
    @ColumnInfo(name = "Status") val status: QuestionStatus
)

/**
 * Снимок варианта ответа в попытке. Сохраняются все варианты вопроса, а не только выбранные.
 *
 * @property position исходный номер варианта в тесте.
 */
@Entity(
    tableName = "AttemptAnswerOptions",
    foreignKeys = [
        ForeignKey(
            entity = AttemptAnswerEntity::class,
            parentColumns = ["Id"],
            childColumns = ["AttemptAnswerId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(entity = OptionEntity::class, parentColumns = ["Id"], childColumns = ["OptionId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("AttemptAnswerId"), Index("OptionId")]
)
data class AttemptAnswerOptionEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "AttemptAnswerId") val attemptAnswerId: Long,
    @ColumnInfo(name = "OptionId") val optionId: Long?,
    @ColumnInfo(name = "Position") val position: Int,
    @ColumnInfo(name = "Text") val text: String,
    @ColumnInfo(name = "IsSelected") val isSelected: Boolean,
    @ColumnInfo(name = "IsCorrect") val isCorrect: Boolean
)

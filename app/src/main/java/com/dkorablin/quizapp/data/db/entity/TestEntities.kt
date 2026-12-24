package com.dkorablin.quizapp.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Тест без вопросов.
 *
 * @property externalId поле `id` из JSON-файла: по нему импорт находит уже загруженный тест.
 * @property sourceId источник GitHub или `null`, если тест создан в приложении либо встроен в APK.
 * @property remoteSha sha файла в источнике: по нему определяется, изменился ли тест.
 * @property coverPath путь к обложке во внутренней памяти приложения.
 */
@Entity(
    tableName = "Tests",
    foreignKeys = [
        ForeignKey(entity = TopicEntity::class, parentColumns = ["Id"], childColumns = ["TopicId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = UserEntity::class, parentColumns = ["Id"], childColumns = ["AuthorId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = SourceEntity::class, parentColumns = ["Id"], childColumns = ["SourceId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index(value = ["ExternalId"], unique = true), Index("TopicId"), Index("AuthorId"), Index("SourceId")]
)
data class TestEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "ExternalId") val externalId: String,
    @ColumnInfo(name = "TopicId") val topicId: Long,
    @ColumnInfo(name = "AuthorId") val authorId: Long,
    @ColumnInfo(name = "SourceId") val sourceId: Long? = null,
    @ColumnInfo(name = "RemoteSha") val remoteSha: String? = null,
    @ColumnInfo(name = "Title") val title: String,
    @ColumnInfo(name = "Description") val description: String?,
    @ColumnInfo(name = "TimeLimitSeconds") val timeLimitSeconds: Int,
    @ColumnInfo(name = "PassPercent") val passPercent: Int,
    @ColumnInfo(name = "SortOrder") val sortOrder: Int?,
    @ColumnInfo(name = "ShuffleQuestions") val shuffleQuestions: Boolean,
    @ColumnInfo(name = "ShuffleOptions") val shuffleOptions: Boolean,
    @ColumnInfo(name = "ShowCorrectAnswers") val showCorrectAnswers: Boolean,
    @ColumnInfo(name = "Status") val status: TestStatus,
    @ColumnInfo(name = "CoverPath") val coverPath: String? = null,
    @ColumnInfo(name = "CreatedAt") val createdAt: Long,
    @ColumnInfo(name = "UpdatedAt") val updatedAt: Long
)

/** Тип вопроса. */
@Entity(tableName = "QuestionTypes", indices = [Index(value = ["Code"], unique = true)])
data class QuestionTypeEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "Code") val code: QuestionTypeCode,
    @ColumnInfo(name = "Name") val name: String
)

/**
 * Вопрос теста. Удаляется вместе с тестом.
 *
 * @property position номер вопроса в тесте, с 1.
 * @property caseSensitive учитывать регистр ответа (только [QuestionTypeCode.TEXT_BOX]).
 * @property placeholder подсказка в пустом поле (только [QuestionTypeCode.TEXT_BOX]).
 */
@Entity(
    tableName = "Questions",
    foreignKeys = [
        ForeignKey(entity = TestEntity::class, parentColumns = ["Id"], childColumns = ["TestId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = QuestionTypeEntity::class, parentColumns = ["Id"], childColumns = ["TypeId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("TestId"), Index("TypeId")]
)
data class QuestionEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "TestId") val testId: Long,
    @ColumnInfo(name = "TypeId") val typeId: Long,
    @ColumnInfo(name = "Position") val position: Int,
    @ColumnInfo(name = "Text") val text: String,
    @ColumnInfo(name = "Explanation") val explanation: String? = null,
    @ColumnInfo(name = "CaseSensitive") val caseSensitive: Boolean = false,
    @ColumnInfo(name = "Placeholder") val placeholder: String? = null
)

/** Вариант ответа на вопрос radioBox или checkBox. Удаляется вместе с вопросом. */
@Entity(
    tableName = "Options",
    foreignKeys = [
        ForeignKey(entity = QuestionEntity::class, parentColumns = ["Id"], childColumns = ["QuestionId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("QuestionId")]
)
data class OptionEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "QuestionId") val questionId: Long,
    @ColumnInfo(name = "Position") val position: Int,
    @ColumnInfo(name = "Text") val text: String,
    @ColumnInfo(name = "IsCorrect") val isCorrect: Boolean
)

/** Допустимый ответ на вопрос textBox. Удаляется вместе с вопросом. */
@Entity(
    tableName = "AcceptedAnswers",
    foreignKeys = [
        ForeignKey(entity = QuestionEntity::class, parentColumns = ["Id"], childColumns = ["QuestionId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("QuestionId")]
)
data class AcceptedAnswerEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "QuestionId") val questionId: Long,
    @ColumnInfo(name = "Position") val position: Int,
    @ColumnInfo(name = "Text") val text: String
)

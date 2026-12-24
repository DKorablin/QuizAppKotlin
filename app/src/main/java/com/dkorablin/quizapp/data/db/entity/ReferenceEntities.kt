package com.dkorablin.quizapp.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Язык программирования или разметки. */
@Entity(tableName = "Languages", indices = [Index(value = ["Name"], unique = true)])
data class LanguageEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "Name") val name: String
)

/**
 * Тема тестов. Тему, к которой привязаны тесты, удалить нельзя.
 *
 * @property languageId язык темы или `null`, если тема не связана с языком.
 */
@Entity(
    tableName = "Topics",
    foreignKeys = [
        ForeignKey(entity = LanguageEntity::class, parentColumns = ["Id"], childColumns = ["LanguageId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index(value = ["LanguageId", "Name"], unique = true)]
)
data class TopicEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "LanguageId") val languageId: Long?,
    @ColumnInfo(name = "Name") val name: String
)

/**
 * Источник тестов: каталог [path] ветки [branch] в репозитории GitHub.
 *
 * @property lastSyncAt время последнего импорта или `null`, если импорта ещё не было.
 */
@Entity(tableName = "Sources", indices = [Index(value = ["Owner", "Repo", "Branch", "Path"], unique = true)])
data class SourceEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "Name") val name: String,
    @ColumnInfo(name = "Owner") val owner: String,
    @ColumnInfo(name = "Repo") val repo: String,
    @ColumnInfo(name = "Branch") val branch: String,
    @ColumnInfo(name = "Path") val path: String,
    @ColumnInfo(name = "LastSyncAt") val lastSyncAt: Long? = null
)

/** Запись журнала импорта: один запуск обмена с источником. */
@Entity(
    tableName = "SyncLog",
    foreignKeys = [
        ForeignKey(entity = SourceEntity::class, parentColumns = ["Id"], childColumns = ["SourceId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = UserEntity::class, parentColumns = ["Id"], childColumns = ["UserId"], onDelete = ForeignKey.RESTRICT)
    ],
    indices = [Index("SourceId"), Index("UserId")]
)
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "Id") val id: Long = 0,
    @ColumnInfo(name = "SourceId") val sourceId: Long,
    @ColumnInfo(name = "UserId") val userId: Long,
    @ColumnInfo(name = "StartedAt") val startedAt: Long,
    @ColumnInfo(name = "FinishedAt") val finishedAt: Long? = null,
    @ColumnInfo(name = "Added") val added: Int = 0,
    @ColumnInfo(name = "Updated") val updated: Int = 0,
    @ColumnInfo(name = "Skipped") val skipped: Int = 0,
    @ColumnInfo(name = "Failed") val failed: Int = 0,
    @ColumnInfo(name = "Message") val message: String? = null
)

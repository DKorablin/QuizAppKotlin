package com.dkorablin.quizapp.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.dkorablin.quizapp.data.db.dao.LanguageDao
import com.dkorablin.quizapp.data.db.dao.QuestionTypeDao
import com.dkorablin.quizapp.data.db.dao.RoleDao
import com.dkorablin.quizapp.data.db.dao.SourceDao
import com.dkorablin.quizapp.data.db.dao.TopicDao
import com.dkorablin.quizapp.data.db.dao.UserDao
import com.dkorablin.quizapp.data.db.entity.AcceptedAnswerEntity
import com.dkorablin.quizapp.data.db.entity.AttemptAnswerEntity
import com.dkorablin.quizapp.data.db.entity.AttemptAnswerOptionEntity
import com.dkorablin.quizapp.data.db.entity.AttemptEntity
import com.dkorablin.quizapp.data.db.entity.LanguageEntity
import com.dkorablin.quizapp.data.db.entity.OptionEntity
import com.dkorablin.quizapp.data.db.entity.QuestionEntity
import com.dkorablin.quizapp.data.db.entity.QuestionTypeEntity
import com.dkorablin.quizapp.data.db.entity.RoleEntity
import com.dkorablin.quizapp.data.db.entity.SourceEntity
import com.dkorablin.quizapp.data.db.entity.SyncLogEntity
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TopicEntity
import com.dkorablin.quizapp.data.db.entity.UserEntity

/**
 * База данных приложения: 14 таблиц, описанных в `database/schema.sql`.
 *
 * Любое изменение сущностей требует новой версии и миграции. Схема каждой версии сохраняется в `app/schemas`.
 */
@Database(
    entities = [
        RoleEntity::class,
        UserEntity::class,
        LanguageEntity::class,
        TopicEntity::class,
        SourceEntity::class,
        TestEntity::class,
        QuestionTypeEntity::class,
        QuestionEntity::class,
        OptionEntity::class,
        AcceptedAnswerEntity::class,
        AttemptEntity::class,
        AttemptAnswerEntity::class,
        AttemptAnswerOptionEntity::class,
        SyncLogEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    /** Роли. */
    abstract fun roleDao(): RoleDao

    /** Учётные записи. */
    abstract fun userDao(): UserDao

    /** Языки. */
    abstract fun languageDao(): LanguageDao

    /** Темы. */
    abstract fun topicDao(): TopicDao

    /** Источники тестов. */
    abstract fun sourceDao(): SourceDao

    /** Типы вопросов. */
    abstract fun questionTypeDao(): QuestionTypeDao
}

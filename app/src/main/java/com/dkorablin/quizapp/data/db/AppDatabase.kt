package com.dkorablin.quizapp.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.dkorablin.quizapp.data.db.dao.AcceptedAnswerDao
import com.dkorablin.quizapp.data.db.dao.AttemptAnswerDao
import com.dkorablin.quizapp.data.db.dao.AttemptAnswerOptionDao
import com.dkorablin.quizapp.data.db.dao.AttemptDao
import com.dkorablin.quizapp.data.db.dao.LanguageDao
import com.dkorablin.quizapp.data.db.dao.OptionDao
import com.dkorablin.quizapp.data.db.dao.QuestionDao
import com.dkorablin.quizapp.data.db.dao.QuestionTypeDao
import com.dkorablin.quizapp.data.db.dao.RoleDao
import com.dkorablin.quizapp.data.db.dao.SourceDao
import com.dkorablin.quizapp.data.db.dao.SyncLogDao
import com.dkorablin.quizapp.data.db.dao.TestDao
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

    /** Тесты. */
    abstract fun testDao(): TestDao

    /** Вопросы. */
    abstract fun questionDao(): QuestionDao

    /** Варианты ответа. */
    abstract fun optionDao(): OptionDao

    /** Допустимые ответы textBox. */
    abstract fun acceptedAnswerDao(): AcceptedAnswerDao

    /** Попытки. */
    abstract fun attemptDao(): AttemptDao

    /** Ответы попыток. */
    abstract fun attemptAnswerDao(): AttemptAnswerDao

    /** Снимки вариантов в попытках. */
    abstract fun attemptAnswerOptionDao(): AttemptAnswerOptionDao

    /** Журнал импорта. */
    abstract fun syncLogDao(): SyncLogDao

    companion object {
        /** Имя файла базы на устройстве. */
        const val FILE_NAME = "quiz.db"

        private const val ASSET_PATH = "database/quiz.db"

        /**
         * Открывает базу приложения. При первом обращении она копируется из assets вместе с ролями,
         * начальными пользователями и справочниками.
         */
        fun open(context: Context): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, FILE_NAME)
            .createFromAsset(ASSET_PATH)
            .build()
    }
}

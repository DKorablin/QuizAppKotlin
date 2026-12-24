package com.dkorablin.quizapp.data.db

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dkorablin.quizapp.data.db.entity.RoleEntity
import com.dkorablin.quizapp.data.db.entity.UserEntity
import com.dkorablin.quizapp.data.db.entity.UserRole
import org.junit.rules.ExternalResource

/** Создаёт перед каждым тестом пустую базу в памяти и закрывает её после теста. */
class DatabaseRule : ExternalResource() {
    /** База текущего теста. */
    lateinit var db: AppDatabase
        private set

    override fun before() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    }

    override fun after() = db.close()

    /** Добавляет роль, если её ещё нет, и пользователя с этой ролью. Возвращает идентификатор пользователя. */
    suspend fun addUser(login: String, role: UserRole = UserRole.TEACHER, isBlocked: Boolean = false): Long {
        val roleId = db.roleDao().findByCode(role)?.id ?: db.roleDao().insert(RoleEntity(code = role, name = role.code))
        return db.userDao().insert(
            UserEntity(
                roleId = roleId,
                login = login,
                fullName = login,
                passwordHash = "hash",
                passwordSalt = "salt",
                mustChangePassword = false,
                isBlocked = isBlocked,
                createdAt = 0
            )
        )
    }

    /** Добавляет тест с заполненными обязательными полями. */
    fun addTest(externalId: String, topicId: Long, authorId: Long, sourceId: Long? = null) {
        db.openHelper.writableDatabase.execSQL(
            """
            INSERT INTO Tests (ExternalId, TopicId, AuthorId, SourceId, Title, TimeLimitSeconds, PassPercent,
                ShuffleQuestions, ShuffleOptions, ShowCorrectAnswers, Status, CreatedAt, UpdatedAt)
            VALUES (?, ?, ?, ?, 'Тест', 600, 70, 0, 0, 1, 'draft', 0, 0)
            """,
            arrayOf<Any?>(externalId, topicId, authorId, sourceId)
        )
    }
}

/** Выполняет [block] и возвращает `true`, если база отклонила изменение из-за ограничения целостности. */
suspend fun isRejected(block: suspend () -> Unit): Boolean = try {
    block()
    false
} catch (expected: SQLiteConstraintException) {
    true
}

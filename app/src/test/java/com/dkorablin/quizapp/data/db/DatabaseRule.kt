package com.dkorablin.quizapp.data.db

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.dkorablin.quizapp.data.db.entity.OptionEntity
import com.dkorablin.quizapp.data.db.entity.QuestionEntity
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.QuestionTypeEntity
import com.dkorablin.quizapp.data.db.entity.RoleEntity
import com.dkorablin.quizapp.data.db.entity.TestEntity
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.db.entity.TopicEntity
import com.dkorablin.quizapp.data.db.entity.UserEntity
import com.dkorablin.quizapp.data.db.entity.UserRole
import java.io.File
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

    /** Добавляет тест с заполненными обязательными полями и возвращает его идентификатор. */
    suspend fun addTest(
        externalId: String,
        topicId: Long,
        authorId: Long,
        sourceId: Long? = null,
        status: TestStatus = TestStatus.DRAFT,
        sortOrder: Int? = null
    ): Long = db.testDao().insert(
        TestEntity(
            externalId = externalId,
            topicId = topicId,
            authorId = authorId,
            sourceId = sourceId,
            title = externalId,
            description = null,
            timeLimitSeconds = 600,
            passPercent = 70,
            sortOrder = sortOrder,
            shuffleQuestions = false,
            shuffleOptions = false,
            showCorrectAnswers = true,
            status = status,
            createdAt = 0,
            updatedAt = 0
        )
    )

    /** Добавляет тему без языка и возвращает её идентификатор. */
    suspend fun addTopic(name: String = "Тема"): Long = db.topicDao().insert(TopicEntity(languageId = null, name = name))

    /** Добавляет вопрос с двумя вариантами (первый правильный) и возвращает его идентификатор. */
    suspend fun addQuestion(testId: Long, position: Int = 1): Long {
        val types = db.questionTypeDao()
        val typeId = types.findByCode(QuestionTypeCode.RADIO_BOX)?.id
            ?: types.insert(QuestionTypeEntity(code = QuestionTypeCode.RADIO_BOX, name = "Один ответ"))
        val id = db.questionDao().insert(
            QuestionEntity(testId = testId, typeId = typeId, position = position, text = "Вопрос $position")
        )
        db.optionDao().insertAll(
            listOf(
                OptionEntity(questionId = id, position = 1, text = "Да", isCorrect = true),
                OptionEntity(questionId = id, position = 2, text = "Нет", isCorrect = false)
            )
        )
        return id
    }
}

/** Выполняет [block] и возвращает `true`, если база отклонила изменение из-за ограничения целостности. */
suspend fun isRejected(block: suspend () -> Unit): Boolean = try {
    block()
    false
} catch (expected: SQLiteConstraintException) {
    true
}

/** Команды из файла каталога `database`. Комментарии убираются до разбиения: в них встречается точка с запятой. */
fun sqlStatements(fileName: String): List<String> = File("../database/$fileName").readLines()
    .joinToString("\n") { it.substringBefore("--") }
    .split(";")
    .filter { it.isNotBlank() }

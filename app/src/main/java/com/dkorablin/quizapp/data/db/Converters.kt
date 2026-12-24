package com.dkorablin.quizapp.data.db

import androidx.room.TypeConverter
import com.dkorablin.quizapp.core.scoring.QuestionStatus
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.data.db.entity.UserRole

/**
 * Преобразует перечисления в строковые коды базы и обратно. Коды заданы явно, поэтому переименование
 * константы в Kotlin не меняет сохранённые данные. Неизвестный код означает повреждённую базу
 * и приводит к исключению.
 */
class Converters {
    /** Роль в код. */
    @TypeConverter
    fun fromRole(value: UserRole): String = value.code

    /** Код в роль. */
    @TypeConverter
    fun toRole(code: String): UserRole = UserRole.entries.first { it.code == code }

    /** Статус теста в код. */
    @TypeConverter
    fun fromTestStatus(value: TestStatus): String = value.code

    /** Код в статус теста. */
    @TypeConverter
    fun toTestStatus(code: String): TestStatus = TestStatus.entries.first { it.code == code }

    /** Тип вопроса в код. */
    @TypeConverter
    fun fromQuestionType(value: QuestionTypeCode): String = value.code

    /** Код в тип вопроса. */
    @TypeConverter
    fun toQuestionType(code: String): QuestionTypeCode = QuestionTypeCode.entries.first { it.code == code }

    /** Итог проверки вопроса в код. */
    @TypeConverter
    fun fromQuestionStatus(value: QuestionStatus): String = when (value) {
        QuestionStatus.CORRECT -> STATUS_CORRECT
        QuestionStatus.INCORRECT -> STATUS_INCORRECT
        QuestionStatus.UNANSWERED -> STATUS_UNANSWERED
    }

    /** Код в итог проверки вопроса. */
    @TypeConverter
    fun toQuestionStatus(code: String): QuestionStatus = QuestionStatus.entries.first { fromQuestionStatus(it) == code }

    private companion object {
        const val STATUS_CORRECT = "correct"
        const val STATUS_INCORRECT = "incorrect"
        const val STATUS_UNANSWERED = "unanswered"
    }
}

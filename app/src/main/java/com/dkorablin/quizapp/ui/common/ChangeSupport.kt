package com.dkorablin.quizapp.ui.common

import androidx.annotation.StringRes
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.repository.ChangeResult
import kotlinx.coroutines.CancellationException

private val SPACES = Regex("\\s+")

/** Ошибка в поле "Название". */
enum class NameError {
    /** Название не заполнено. */
    EMPTY,

    /** Такое название уже есть. */
    DUPLICATE
}

/** Убирает пробелы по краям и повторные пробелы внутри названия. */
fun String.normalizeName(): String = trim().replace(SPACES, " ")

/** Выполняет изменение [block]. Сбой базы не роняет приложение, а возвращает [ChangeResult.FAILED]. */
@Suppress("TooGenericExceptionCaught")
suspend fun safeChange(block: suspend () -> ChangeResult): ChangeResult = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: RuntimeException) {
    ChangeResult.FAILED
}

/** Общий текст отказа. Свои тексты для [ChangeResult.DUPLICATE] и [ChangeResult.IN_USE] задаёт экран. */
@get:StringRes
val ChangeResult.failureMessage: Int
    get() = when (this) {
        ChangeResult.NOT_FOUND -> R.string.change_not_found
        ChangeResult.DENIED -> R.string.change_denied
        else -> R.string.change_failed
    }

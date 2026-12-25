package com.dkorablin.quizapp.ui.common

import com.dkorablin.quizapp.data.repository.ChangeResult
import kotlinx.coroutines.CancellationException

/** Выполняет изменение [block]. Сбой базы не роняет приложение, а возвращает [ChangeResult.FAILED]. */
@Suppress("TooGenericExceptionCaught")
suspend fun safeChange(block: suspend () -> ChangeResult): ChangeResult = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: RuntimeException) {
    ChangeResult.FAILED
}

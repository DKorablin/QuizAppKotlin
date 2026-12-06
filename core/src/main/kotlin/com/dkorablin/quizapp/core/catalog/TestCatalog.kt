package com.dkorablin.quizapp.core.catalog

import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.parsing.ErrorKind
import com.dkorablin.quizapp.core.parsing.TestFormatError
import com.dkorablin.quizapp.core.parsing.TestFormatException
import com.dkorablin.quizapp.core.parsing.TestParser
import java.io.IOException
import java.io.InputStream

/** Запись каталога: корректный тест либо файл, не прошедший валидацию. */
sealed interface CatalogEntry {
    /** Имя файла теста. */
    val fileName: String

    /** Корректный тест. */
    data class Valid(override val fileName: String, val test: QuizTest) : CatalogEntry

    /** Повреждённый файл. [error] — первая найденная ошибка (FR-5). */
    data class Corrupted(override val fileName: String, val error: TestFormatError) : CatalogEntry
}

/**
 * Читает файлы тестов из [TestSource], валидирует их и отдаёт список записей, включая повреждённые.
 *
 * Один плохой файл не ломает загрузку остальных. Если несколько файлов имеют одинаковый `id`,
 * корректным остаётся первый по имени файла, остальные помечаются повреждёнными.
 */
class TestCatalog(private val source: TestSource, private val parser: TestParser = TestParser()) {
    /**
     * Загружает все тесты. Порядок: корректные тесты по `order` (без `order` — в конце), затем по названию;
     * после них повреждённые файлы по имени.
     */
    fun load(): List<CatalogEntry> {
        val seenIds = HashMap<String, String>()
        val entries = source.listFiles()
            .sortedWith(String.CASE_INSENSITIVE_ORDER)
            .map { fileName -> loadFile(fileName, seenIds) }

        val valid = entries.filterIsInstance<CatalogEntry.Valid>()
            .sortedWith(
                compareBy<CatalogEntry.Valid> { it.test.order ?: Int.MAX_VALUE }
                    .thenComparator { a, b -> String.CASE_INSENSITIVE_ORDER.compare(a.test.title, b.test.title) }
            )
        val corrupted = entries.filterIsInstance<CatalogEntry.Corrupted>()
        return valid + corrupted
    }

    @Suppress("TooGenericExceptionCaught")
    private fun loadFile(fileName: String, seenIds: MutableMap<String, String>): CatalogEntry = try {
        val bytes = source.open(fileName).use { it.readUpTo(TestParser.MAX_FILE_BYTES + 1) }
        val test = parser.parse(bytes)
        val firstFile = seenIds.putIfAbsent(test.id, fileName)
        if (firstFile != null) {
            CatalogEntry.Corrupted(fileName, TestFormatError(ErrorKind.DUPLICATE_ID, "id", detail = firstFile))
        } else {
            CatalogEntry.Valid(fileName, test)
        }
    } catch (e: TestFormatException) {
        CatalogEntry.Corrupted(fileName, e.error)
    } catch (e: IOException) {
        CatalogEntry.Corrupted(fileName, TestFormatError(ErrorKind.READ_ERROR, detail = e.message))
    } catch (e: RuntimeException) {
        // Любая непредвиденная ошибка одного файла не должна ронять загрузку остальных (NFR-4).
        CatalogEntry.Corrupted(fileName, TestFormatError(ErrorKind.READ_ERROR, detail = e.message))
    }

    /** Читает не более [limit] байт, чтобы огромный файл не исчерпал память. */
    private fun InputStream.readUpTo(limit: Int): ByteArray {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(CHUNK_SIZE)
        var total = 0
        while (total < limit) {
            val read = read(chunk, 0, minOf(chunk.size, limit - total))
            if (read < 0) break
            buffer.write(chunk, 0, read)
            total += read
        }
        return buffer.toByteArray()
    }

    private companion object {
        const val CHUNK_SIZE = 8 * 1024
    }
}

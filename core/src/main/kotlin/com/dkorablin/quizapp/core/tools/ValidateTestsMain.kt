package com.dkorablin.quizapp.core.tools

import com.dkorablin.quizapp.core.catalog.CatalogEntry
import com.dkorablin.quizapp.core.catalog.DirectoryTestSource
import com.dkorablin.quizapp.core.catalog.TestCatalog
import java.io.File
import kotlin.system.exitProcess

/**
 * Консольная проверка файлов тестов по тем же правилам, что и в приложении.
 * Запускается Gradle-задачей `validateTests` до сборки, чтобы некорректный файл не попал в APK.
 *
 * Аргумент — каталог с `*.json`. Код возврата 1, если найден хотя бы один повреждённый файл.
 */
fun main(args: Array<String>) {
    val directory = File(args.firstOrNull() ?: error("Не указан каталог с тестами"))
    check(directory.isDirectory) { "Каталог не найден: ${directory.absolutePath}" }

    val entries = TestCatalog(DirectoryTestSource(directory)).load()
    var failed = false
    for (entry in entries) {
        when (entry) {
            is CatalogEntry.Valid -> println("OK    ${entry.fileName}: \"${entry.test.title}\", вопросов: ${entry.test.questionCount}")
            is CatalogEntry.Corrupted -> {
                failed = true
                System.err.println("ERROR ${entry.fileName}: ${entry.error}")
            }
        }
    }
    println("Проверено файлов: ${entries.size}")
    if (failed) exitProcess(1)
}

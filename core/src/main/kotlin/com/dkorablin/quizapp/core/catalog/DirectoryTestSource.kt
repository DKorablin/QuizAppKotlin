package com.dkorablin.quizapp.core.catalog

import java.io.File
import java.io.InputStream

/** Источник тестов, читающий `*.json` из каталога на диске. Используется Gradle-задачей `validateTests`. */
class DirectoryTestSource(private val directory: File) : TestSource {
    override fun listFiles(): List<String> = directory.listFiles { file -> file.isFile && file.extension.equals("json", ignoreCase = true) }
        ?.map { it.name }
        .orEmpty()

    override fun open(fileName: String): InputStream = File(directory, fileName).inputStream()
}

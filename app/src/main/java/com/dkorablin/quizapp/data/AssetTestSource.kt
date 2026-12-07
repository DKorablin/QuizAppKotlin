package com.dkorablin.quizapp.data

import android.content.res.AssetManager
import com.dkorablin.quizapp.core.catalog.TestSource
import java.io.InputStream

/**
 * Источник тестов, зашитых в APK: JSON-файлы из каталога `assets/tests`.
 * Отдельный индекс не нужен, список файлов приходит из [AssetManager.list].
 */
class AssetTestSource(private val assets: AssetManager, private val directory: String = DEFAULT_DIRECTORY) : TestSource {
    override fun listFiles(): List<String> = assets.list(directory)
        ?.filter { it.endsWith(JSON_EXTENSION, ignoreCase = true) }
        .orEmpty()

    override fun open(fileName: String): InputStream = assets.open("$directory/$fileName")

    private companion object {
        const val DEFAULT_DIRECTORY = "tests"
        const val JSON_EXTENSION = ".json"
    }
}

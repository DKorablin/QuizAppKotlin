package com.dkorablin.quizapp.core.catalog

import java.io.InputStream

/**
 * Источник файлов тестов. Скрывает, откуда берутся файлы: на устройстве это `assets/tests`
 * (`AssetTestSource` в модуле `:app`), при проверке сборки и в тестах — каталог на диске или память.
 * На втором этапе рядом добавится источник для импорта с устройства.
 */
interface TestSource {
    /** Имена файлов тестов (с расширением `.json`) в произвольном порядке. */
    fun listFiles(): List<String>

    /** Открывает файл для чтения. Вызывающий закрывает поток. */
    fun open(fileName: String): InputStream
}

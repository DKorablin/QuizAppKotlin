package com.dkorablin.quizapp.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Файлы обложек.
 *
 * Новый снимок лежит во временной папке, пока преподаватель не сохранит форму теста. После сохранения он
 * копируется во внутреннюю память приложения.
 */
interface CoverStorage {
    /**
     * Готовит файл для нового снимка и удаляет прежние временные снимки, кроме [keep].
     *
     * @return файл, в который пишет камера, или `null`, если папку создать не удалось.
     */
    suspend fun newPhoto(keep: File?): File?

    /** Копирует снимок [photo] во внутреннюю память. Возвращает путь для `Tests.CoverPath` или `null` при сбое. */
    suspend fun store(photo: File): String?

    /** Удаляет обложку по пути из `Tests.CoverPath`. */
    suspend fun delete(path: String)

    /** Файл обложки по пути из `Tests.CoverPath`. */
    fun find(path: String): File

    /** Читает изображение, уменьшая его примерно до [maxSize] пикселей. `null`, если файла нет или это не изображение. */
    suspend fun load(file: File, maxSize: Int): Bitmap?
}

/**
 * Обложки в папках приложения. Работа с диском идёт вне главного потока.
 *
 * @param filesDir внутренняя память. В базе хранится путь относительно неё: абсолютный меняется при переносе приложения.
 * @param cacheDir временная память; папка снимков в ней открыта камере через FileProvider (`res/xml/file_paths.xml`).
 */
class FileCoverStorage(
    private val filesDir: File,
    private val cacheDir: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : CoverStorage {
    override suspend fun newPhoto(keep: File?): File? = withContext(dispatcher) {
        val folder = File(cacheDir, PHOTOS)
        folder.listFiles()?.filter { it != keep }?.forEach { it.delete() }
        if (folder.isDirectory || folder.mkdirs()) File(folder, newName()) else null
    }

    override suspend fun store(photo: File): String? = withContext(dispatcher) {
        val path = "$COVERS/${newName()}"
        try {
            photo.copyTo(find(path))
            path
        } catch (e: IOException) {
            find(path).delete()
            null
        }
    }

    override suspend fun delete(path: String) {
        withContext(dispatcher) { find(path).delete() }
    }

    override fun find(path: String): File = File(filesDir, path)

    override suspend fun load(file: File, maxSize: Int): Bitmap? = withContext(dispatcher) {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        val size = maxOf(options.outWidth, options.outHeight)
        if (size <= 0) return@withContext null
        options.inJustDecodeBounds = false
        // Декодер уменьшает только в степень двойки раз.
        options.inSampleSize = generateSequence(1) { it * 2 }.first { size / (it * 2) < maxSize }
        BitmapFactory.decodeFile(file.path, options)
    }

    private fun newName() = "${UUID.randomUUID()}.jpg"

    private companion object {
        const val PHOTOS = "photos"
        const val COVERS = "covers"
    }
}

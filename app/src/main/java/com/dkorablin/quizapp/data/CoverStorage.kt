package com.dkorablin.quizapp.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Файлы обложек.
 *
 * Новый снимок или выбранное изображение лежит во временной папке, пока преподаватель не сохранит форму теста.
 * После сохранения его уменьшенная копия попадает во внутреннюю память приложения.
 */
interface CoverStorage {
    /**
     * Готовит файл для нового снимка и удаляет прежние временные снимки, кроме [keep].
     *
     * @return файл, в который пишет камера, или `null`, если папку создать не удалось.
     */
    suspend fun newPhoto(keep: File?): File?

    /**
     * Копирует выбранное изображение [uri] во временную папку и удаляет прежние временные снимки, кроме [keep].
     *
     * @return копия или `null`, если файл не читается либо слишком большой.
     */
    suspend fun copy(uri: Uri, keep: File?): File?

    /** Сохраняет уменьшенную копию снимка [photo] во внутренней памяти. Возвращает путь для `Tests.CoverPath` или `null` при сбое. */
    suspend fun store(photo: File): String?

    /** Удаляет обложку по пути из `Tests.CoverPath`. */
    suspend fun delete(path: String)

    /** Файл обложки по пути из `Tests.CoverPath`. */
    fun find(path: String): File

    /**
     * Читает изображение не больше [maxSize] пикселей по большей стороне и поворачивает его по метке камеры.
     *
     * @return `null`, если файла нет или это не изображение.
     */
    suspend fun load(file: File, maxSize: Int): Bitmap?
}

/**
 * Обложки в папках приложения. Работа с диском идёт вне главного потока.
 *
 * @param filesDir внутренняя память. В базе хранится путь относительно неё: абсолютный меняется при переносе приложения.
 * @param resolver открывает изображения, выбранные в других приложениях.
 * @param cacheDir временная память; папка снимков в ней открыта камере через FileProvider (`res/xml/file_paths.xml`).
 */
class FileCoverStorage(
    private val filesDir: File,
    private val cacheDir: File,
    private val resolver: ContentResolver,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) : CoverStorage {
    override suspend fun newPhoto(keep: File?): File? = withContext(dispatcher) {
        val folder = File(cacheDir, PHOTOS)
        folder.listFiles()?.filter { it != keep }?.forEach { it.delete() }
        if (folder.isDirectory || folder.mkdirs()) File(folder, newName()) else null
    }

    @Suppress("TooGenericExceptionCaught") // чужое приложение, которое отдаёт файл, может выбросить любое исключение
    override suspend fun copy(uri: Uri, keep: File?): File? {
        val file = newPhoto(keep) ?: return null
        return withContext(dispatcher) {
            val isCopied = try {
                resolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyLimited(it) } } ?: false
            } catch (e: IOException) {
                false
            } catch (e: RuntimeException) {
                false
            }
            if (!isCopied) file.delete()
            file.takeIf { isCopied }
        }
    }

    /** Копирует поток. Возвращает `false`, если в нём больше [MAX_FILE_BYTES]: размер заранее известен не всегда. */
    private fun InputStream.copyLimited(output: OutputStream): Boolean {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        var count = read(buffer)
        while (count >= 0 && total <= MAX_FILE_BYTES) {
            output.write(buffer, 0, count)
            total += count
            count = read(buffer)
        }
        return total <= MAX_FILE_BYTES
    }

    override suspend fun store(photo: File): String? {
        val bitmap = load(photo, STORED_SIZE) ?: return null
        return withContext(dispatcher) {
            val path = "$COVERS/${newName()}"
            val file = find(path)
            try {
                checkNotNull(file.parentFile).mkdirs()
                file.outputStream().use { bitmap.onWhite().compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
                path
            } catch (e: IOException) {
                file.delete()
                null
            }
        }
    }

    /** В JPEG нет прозрачности: без белого фона прозрачные места стали бы чёрными. */
    private fun Bitmap.onWhite(): Bitmap {
        if (!hasAlpha()) return this
        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(result).apply {
            drawColor(Color.WHITE)
            drawBitmap(this@onWhite, 0f, 0f, null)
        }
        return result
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
        // Декодер уменьшает только в степень двойки раз, точный размер задаёт fit.
        options.inSampleSize = generateSequence(1) { it * 2 }.first { size / (it * 2) < maxSize }
        BitmapFactory.decodeFile(file.path, options)?.fit(maxSize, readOrientation(file))
    }

    /** Уменьшает изображение до [maxSize] и поворачивает: камера часто хранит кадр боком и пишет поворот в EXIF. */
    private fun Bitmap.fit(maxSize: Int, orientation: ExifInterface?): Bitmap {
        val scale = minOf(1f, maxSize.toFloat() / maxOf(width, height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            if (orientation?.isFlipped == true) postScale(-1f, 1f)
            postRotate(orientation?.rotationDegrees?.toFloat() ?: 0f)
        }
        return if (matrix.isIdentity) this else Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
    }

    private fun readOrientation(file: File): ExifInterface? = try {
        ExifInterface(file)
    } catch (e: IOException) {
        null
    }

    private fun newName() = "${UUID.randomUUID()}.jpg"

    private companion object {
        const val PHOTOS = "photos"
        const val COVERS = "covers"
        const val STORED_SIZE = 1280
        const val JPEG_QUALITY = 85
        const val MAX_FILE_BYTES = 50L * 1024 * 1024
    }
}

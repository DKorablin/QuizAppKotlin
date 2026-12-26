package com.dkorablin.quizapp.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowBitmapFactory

/** Проверяет временные снимки, сохранение и чтение обложек на настоящих файлах. */
@RunWith(AndroidJUnit4::class)
class FileCoverStorageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
    private lateinit var storage: FileCoverStorage

    @Before
    fun setUp() {
        // Без настоящего декодера (Windows) Robolectric по умолчанию принимает за изображение любой файл.
        ShadowBitmapFactory.setAllowInvalidImageData(false)
        storage = FileCoverStorage(folder.newFolder("files"), folder.newFolder("cache"), resolver)
    }

    @Test
    fun `новый снимок удаляет прежние временные, кроме используемого`(): Unit = runBlocking {
        val used = newPhoto(null)
        val cancelled = newPhoto(used)
        val next = newPhoto(used)
        assertTrue(used.exists())
        assertFalse(cancelled.exists())
        assertNotEquals(used, next)
    }

    @Test
    fun `уменьшенная копия снимка хранится по относительному пути и удаляется`(): Unit = runBlocking {
        val path = checkNotNull(storage.store(newImage()))
        assertTrue(path.startsWith("covers/"))
        val stored = checkNotNull(storage.load(storage.find(path), 5000))
        assertEquals(1280 to 960, stored.width to stored.height)
        storage.delete(path)
        assertFalse(storage.find(path).exists())
    }

    @Test
    fun `если снимок пропал или папку не создать, возвращается отказ`(): Unit = runBlocking {
        assertNull(storage.store(File(folder.root, "нет.jpg")))
        val file = folder.newFile("не папка")
        assertNull(FileCoverStorage(file, file, resolver).newPhoto(null))
    }

    @Test
    fun `изображение читается уменьшенным, посторонний файл не читается`(): Unit = runBlocking {
        val loaded = checkNotNull(storage.load(newImage(), 1024))
        assertEquals(1024 to 768, loaded.width to loaded.height)
        assertNull(storage.load(folder.newFile("empty.jpg"), 1024))
        assertNull(storage.load(File(folder.root, "нет.jpg"), 1024))
    }

    @Test
    fun `выбранный файл копируется, прежние временные удаляются`(): Unit = runBlocking {
        val image = newImage()
        val used = newPhoto(null)
        val old = newPhoto(used)
        val copy = checkNotNull(storage.copy(Uri.fromFile(image), used))
        assertArrayEquals(image.readBytes(), copy.readBytes())
        assertEquals(listOf(true, false), listOf(used, old).map { it.exists() })
        assertNull(storage.copy(Uri.fromFile(File(folder.root, "нет.jpg")), copy))
        assertTrue(copy.exists())
    }

    @Test
    fun `слишком большой файл и сбой чужого приложения дают отказ без остатков`(): Unit = runBlocking {
        val large = Uri.parse("content://other/large")
        shadowOf(resolver).registerInputStream(large, EndlessStream())
        assertNull(storage.copy(large, null))
        val broken = Uri.parse("content://other/broken")
        shadowOf(resolver).registerInputStreamSupplier(broken) { error("сбой чужого приложения") }
        assertNull(storage.copy(broken, null))
        assertEquals(0, File(folder.root, "cache/photos").listFiles()?.size)
    }

    private class EndlessStream : InputStream() {
        override fun read(): Int = 0

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = length
    }

    private fun newImage(): File = folder.newFile().apply {
        outputStream().use { Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it) }
    }

    private suspend fun newPhoto(keep: File?): File {
        val file = storage.newPhoto(keep)
        assertNotNull(file)
        return checkNotNull(file).apply { writeText("снимок") }
    }
}

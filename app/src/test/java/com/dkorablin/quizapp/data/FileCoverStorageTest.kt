package com.dkorablin.quizapp.data

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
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
import org.robolectric.shadows.ShadowBitmapFactory

/** Проверяет временные снимки, сохранение и чтение обложек на настоящих файлах. */
@RunWith(AndroidJUnit4::class)
class FileCoverStorageTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var storage: FileCoverStorage

    @Before
    fun setUp() {
        // Без настоящего декодера (Windows) Robolectric по умолчанию принимает за изображение любой файл.
        ShadowBitmapFactory.setAllowInvalidImageData(false)
        storage = FileCoverStorage(folder.newFolder("files"), folder.newFolder("cache"))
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
    fun `снимок копируется во внутреннюю память и удаляется по относительному пути`(): Unit = runBlocking {
        val photo = newPhoto(null)
        val path = checkNotNull(storage.store(photo))
        assertTrue(path.startsWith("covers/"))
        assertArrayEquals(photo.readBytes(), storage.find(path).readBytes())
        storage.delete(path)
        assertFalse(storage.find(path).exists())
    }

    @Test
    fun `если снимок пропал или папку не создать, возвращается отказ`(): Unit = runBlocking {
        assertNull(storage.store(File(folder.root, "нет.jpg")))
        val file = folder.newFile("не папка")
        assertNull(FileCoverStorage(file, file).newPhoto(null))
    }

    @Test
    fun `изображение читается уменьшенным, посторонний файл не читается`(): Unit = runBlocking {
        val image = folder.newFile("image.jpg")
        image.outputStream().use {
            Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 80, it)
        }
        val loaded = checkNotNull(storage.load(image, 1024))
        assertEquals(2000 to 1500, loaded.width to loaded.height)
        assertNull(storage.load(folder.newFile("empty.jpg"), 1024))
        assertNull(storage.load(File(folder.root, "нет.jpg"), 1024))
    }

    private suspend fun newPhoto(keep: File?): File {
        val file = storage.newPhoto(keep)
        assertNotNull(file)
        return checkNotNull(file).apply { writeText("снимок") }
    }
}

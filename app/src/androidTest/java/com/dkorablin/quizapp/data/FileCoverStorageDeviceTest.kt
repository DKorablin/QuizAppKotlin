package com.dkorablin.quizapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет поворот и прозрачность настоящим декодером устройства: в Robolectric он работает не на всех системах. */
@RunWith(AndroidJUnit4::class)
class FileCoverStorageDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val folder = File(context.cacheDir, "cover-test")
    private val storage = FileCoverStorage(folder, folder, context.contentResolver)

    @Before
    fun setUp() {
        folder.mkdirs()
    }

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    @Test
    fun rotatedPhotoIsStoredUpright(): Unit = runBlocking {
        // Кадр лежит на боку: левая половина красная, правая синяя. После поворота на 90 градусов красная сверху.
        val photo = File(folder, "photo.jpg")
        val bitmap = Bitmap.createBitmap(2000, 1000, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
            setPixels(IntArray(1000 * 1000) { Color.RED }, 0, 1000, 0, 0, 1000, 1000)
        }
        photo.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(photo).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val stored = checkNotNull(storage.load(storage.find(checkNotNull(storage.store(photo))), 5000))
        assertEquals(640 to 1280, stored.width to stored.height)
        assertTrue(Color.red(stored.getPixel(320, 200)) > 200)
        assertTrue(Color.blue(stored.getPixel(320, 1080)) > 200)
    }

    @Test
    fun transparentImageGetsWhiteBackground(): Unit = runBlocking {
        val image = File(folder, "image.png")
        image.outputStream().use { Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val stored = checkNotNull(storage.load(storage.find(checkNotNull(storage.store(image))), 100))
        assertEquals(Color.WHITE, stored.getPixel(50, 50))
    }
}

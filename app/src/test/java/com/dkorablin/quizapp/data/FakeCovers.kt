package com.dkorablin.quizapp.data

import android.graphics.Bitmap
import android.net.Uri
import java.io.File

/** Обложки в памяти. */
class FakeCovers : CoverStorage {
    /** Файлы, которые читаются как изображение. */
    val images = mutableSetOf<File>()

    /** Пути сохранённых обложек. */
    val stored = mutableListOf<String>()

    /** Файлы, которые просили не удалять. */
    val kept = mutableListOf<File?>()

    /** Диск недоступен. */
    var fails = false

    override suspend fun newPhoto(keep: File?): File? {
        kept += keep
        return File("photo-${kept.size}").takeUnless { fails }
    }

    override suspend fun copy(uri: Uri, keep: File?): File? = newPhoto(keep)

    override suspend fun store(photo: File): String? = if (fails) null else "covers/${photo.name}".also { stored += it }

    override suspend fun delete(path: String) {
        stored -= path
    }

    override fun find(path: String): File = File(path)

    override suspend fun load(file: File, maxSize: Int): Bitmap? =
        if (file in images) Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888) else null
}

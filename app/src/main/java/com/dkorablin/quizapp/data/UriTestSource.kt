package com.dkorablin.quizapp.data

import android.content.ContentResolver
import android.net.Uri
import com.dkorablin.quizapp.core.catalog.TestSource
import java.io.IOException
import java.io.InputStream

/** Источник из одного файла [uri], который пользователь выбрал в другом приложении. */
class UriTestSource(private val resolver: ContentResolver, private val uri: Uri) : TestSource {
    override fun listFiles(): List<String> = listOf(uri.toString())

    override fun open(fileName: String): InputStream = resolver.openInputStream(uri) ?: throw IOException("Файл недоступен: $fileName")
}

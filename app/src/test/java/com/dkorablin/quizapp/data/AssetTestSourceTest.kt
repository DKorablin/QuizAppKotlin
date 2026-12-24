package com.dkorablin.quizapp.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.core.catalog.CatalogEntry
import com.dkorablin.quizapp.core.catalog.TestCatalog
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет чтение встроенных тестов из настоящих assets приложения (Robolectric). */
@RunWith(AndroidJUnit4::class)
class AssetTestSourceTest {
    @Test
    fun `все встроенные тесты читаются из assets без ошибок`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val entries = TestCatalog(AssetTestSource(context.assets)).load()

        val ids = entries.filterIsInstance<CatalogEntry.Valid>().map { it.test.id }
        assertEquals(listOf("kotlin-basics", "html-basics", "js-ts-basics", "csharp-basics", "cicd-actions"), ids)
        assertEquals(ids.size, entries.size)
    }
}

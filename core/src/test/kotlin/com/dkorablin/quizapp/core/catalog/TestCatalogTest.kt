package com.dkorablin.quizapp.core.catalog

import com.dkorablin.quizapp.core.InMemoryTestSource
import com.dkorablin.quizapp.core.SAMPLE_JSON
import com.dkorablin.quizapp.core.parsing.ErrorKind
import com.dkorablin.quizapp.core.parsing.TestParser
import com.dkorablin.quizapp.core.testJson
import java.io.File
import java.io.InputStream
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class TestCatalogTest {
    private fun load(vararg files: Pair<String, String>) = TestCatalog(InMemoryTestSource(*files)).load()

    @Test
    fun `пустой источник даёт пустой список`() {
        assertTrue(load().isEmpty())
    }

    @Test
    fun `сортировка по order, затем по названию, тесты без order в конце`() {
        val entries = load(
            "a.json" to testJson(id = "a", title = "Яблоко", overrides = mapOf("order" to "2")),
            "b.json" to testJson(id = "b", title = "Арбуз", overrides = mapOf("order" to "2")),
            "c.json" to testJson(id = "c", title = "Без порядка"),
            "d.json" to testJson(id = "d", title = "Первый", overrides = mapOf("order" to "1"))
        )
        val titles = entries.map { (it as CatalogEntry.Valid).test.title }
        assertEquals(listOf("Первый", "Арбуз", "Яблоко", "Без порядка"), titles)
    }

    @Test
    fun `повреждённый файл не ломает загрузку остальных и идёт после корректных`() {
        val entries = load(
            "a-broken.json" to "{ не json",
            "z-ok.json" to SAMPLE_JSON
        )
        assertEquals(2, entries.size)
        assertInstanceOf(CatalogEntry.Valid::class.java, entries[0])
        val corrupted = assertInstanceOf(CatalogEntry.Corrupted::class.java, entries[1])
        assertEquals("a-broken.json", corrupted.fileName)
        assertEquals(ErrorKind.INVALID_JSON, corrupted.error.kind)
    }

    @Test
    fun `одинаковый id помечает повреждённым только второй по имени файл`() {
        val entries = load(
            "b.json" to testJson(id = "same", title = "Второй"),
            "a.json" to testJson(id = "same", title = "Первый")
        )
        val valid = entries.filterIsInstance<CatalogEntry.Valid>().single()
        val corrupted = entries.filterIsInstance<CatalogEntry.Corrupted>().single()
        assertEquals("a.json", valid.fileName)
        assertEquals("b.json", corrupted.fileName)
        assertEquals(ErrorKind.DUPLICATE_ID, corrupted.error.kind)
        assertEquals("a.json", corrupted.error.detail)
    }

    @Test
    fun `файл больше 5 МБ помечается повреждённым`() {
        val big = testJson() + " ".repeat(TestParser.MAX_FILE_BYTES)
        val entry = load("big.json" to big).single()
        assertEquals(ErrorKind.FILE_TOO_LARGE, (entry as CatalogEntry.Corrupted).error.kind)
    }

    @Test
    fun `ошибка чтения файла не роняет загрузку`() {
        val entries = load("!locked.json" to "{}", "ok.json" to SAMPLE_JSON)
        assertEquals(1, entries.filterIsInstance<CatalogEntry.Valid>().size)
        val corrupted = entries.filterIsInstance<CatalogEntry.Corrupted>().single()
        assertEquals(ErrorKind.READ_ERROR, corrupted.error.kind)
    }

    @Test
    fun `непредвиденное исключение источника тоже не роняет загрузку`() {
        val source = object : TestSource {
            override fun listFiles() = listOf("x.json")

            override fun open(fileName: String): InputStream = error("сбой")
        }
        val entry = TestCatalog(source).load().single()
        assertEquals(ErrorKind.READ_ERROR, (entry as CatalogEntry.Corrupted).error.kind)
    }

    @Test
    fun `DirectoryTestSource читает только json-файлы каталога`(@TempDir dir: File) {
        File(dir, "one.json").writeText(SAMPLE_JSON)
        File(dir, "notes.txt").writeText("не тест")
        File(dir, "sub.json").mkdir()

        val entries = TestCatalog(DirectoryTestSource(dir)).load()

        assertEquals(listOf("one.json"), entries.map { it.fileName })
        assertInstanceOf(CatalogEntry.Valid::class.java, entries.single())
    }

    @Test
    fun `DirectoryTestSource для несуществующего каталога возвращает пустой список`(@TempDir dir: File) {
        assertTrue(DirectoryTestSource(File(dir, "missing")).listFiles().isEmpty())
    }
}

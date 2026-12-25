package com.dkorablin.quizapp.data.db.dao

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.LanguageEntity
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.db.entity.QuestionTypeEntity
import com.dkorablin.quizapp.data.db.entity.SourceEntity
import com.dkorablin.quizapp.data.db.entity.TopicEntity
import com.dkorablin.quizapp.data.db.isRejected
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет DAO справочников на базе в памяти. */
@RunWith(AndroidJUnit4::class)
class ReferenceDaosTest {
    @get:Rule
    val database = DatabaseRule()

    private val languages get() = database.db.languageDao()
    private val topics get() = database.db.topicDao()
    private val sources get() = database.db.sourceDao()

    @Test
    fun `язык добавляется, переименовывается и удаляется`(): Unit = runBlocking {
        val id = languages.insert(LanguageEntity(name = "Котлин"))
        languages.insert(LanguageEntity(name = "HTML"))
        assertTrue(isRejected { languages.insert(LanguageEntity(name = "HTML")) })

        assertEquals(1, languages.update(LanguageEntity(id, "Kotlin")))
        assertEquals("Kotlin", languages.findById(id)?.name)
        assertEquals(listOf("HTML", "Kotlin"), languages.observeAll().first().map { it.name })
        assertEquals(languages.observeAll().first(), languages.getAll())

        assertEquals(1, languages.deleteById(id))
        assertNull(languages.findById(id))
    }

    @Test
    fun `язык с темами удалить нельзя`(): Unit = runBlocking {
        val id = languages.insert(LanguageEntity(name = "Kotlin"))
        topics.insert(TopicEntity(languageId = id, name = "Основы"))
        assertEquals(1, languages.countTopics(id))
        assertTrue(isRejected { languages.deleteById(id) })
        assertNotNull(languages.findById(id))
    }

    @Test
    fun `тема ищется по языку, в том числе без языка`(): Unit = runBlocking {
        val kotlin = languages.insert(LanguageEntity(name = "Kotlin"))
        val withLanguage = topics.insert(TopicEntity(languageId = kotlin, name = "Основы"))
        val withoutLanguage = topics.insert(TopicEntity(languageId = null, name = "Основы"))

        assertEquals(withLanguage, topics.find(kotlin, "Основы")?.id)
        assertEquals(listOf(withLanguage, withoutLanguage), topics.getAll().map { it.id })
        assertEquals(withoutLanguage, topics.find(null, "Основы")?.id)
        assertNull(topics.find(null, "Коллекции"))
        assertTrue(isRejected { topics.insert(TopicEntity(languageId = kotlin, name = "Основы")) })
    }

    @Test
    fun `тему с тестами удалить нельзя, пустую можно`(): Unit = runBlocking {
        val kotlin = languages.insert(LanguageEntity(name = "Kotlin"))
        val used = topics.insert(TopicEntity(languageId = kotlin, name = "Основы"))
        val empty = topics.insert(TopicEntity(languageId = null, name = "Пустая"))
        database.addTest("used", topicId = used, authorId = database.addUser("teacher"))

        val details = topics.observeAll().first().associateBy { it.topic.id }
        assertEquals("Kotlin", details.getValue(used).languageName)
        assertEquals(1, details.getValue(used).testCount)
        assertNull(details.getValue(empty).languageName)
        assertEquals(0, details.getValue(empty).testCount)

        assertEquals(1, topics.countTests(used))
        assertTrue(isRejected { topics.deleteById(used) })
        assertEquals(1, topics.deleteById(empty))
        assertNull(topics.findById(empty))
    }

    @Test
    fun `удаление источника сохраняет загруженные тесты`(): Unit = runBlocking {
        val source = SourceEntity(name = "Основной", owner = "owner", repo = "repo", branch = "main", path = "tests")
        val id = sources.insert(source)
        assertTrue(isRejected { sources.insert(source.copy(name = "Повтор")) })

        assertEquals(1, sources.updateLastSync(id, 42))
        assertEquals(42L, sources.findById(id)?.lastSyncAt)
        assertEquals(1, sources.update(source.copy(id = id, branch = "develop")))
        assertEquals("develop", sources.observeAll().first().single().branch)

        val topic = topics.insert(TopicEntity(languageId = null, name = "Импортированные"))
        database.addTest("imported", topicId = topic, authorId = database.addUser("teacher"), sourceId = id)
        assertEquals(1, sources.deleteById(id))
        assertEquals(1, topics.countTests(topic))
    }

    @Test
    fun `типы вопросов читаются по коду`(): Unit = runBlocking {
        val types = database.db.questionTypeDao()
        QuestionTypeCode.entries.forEach { types.insert(QuestionTypeEntity(code = it, name = it.code)) }
        assertEquals(QuestionTypeCode.entries.toList(), types.getAll().map { it.code })
        assertEquals(QuestionTypeCode.TEXT_BOX, types.findByCode(QuestionTypeCode.TEXT_BOX)?.code)
    }
}

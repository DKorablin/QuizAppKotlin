package com.dkorablin.quizapp.data.repository

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.auth.CurrentUser
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.LanguageEntity
import com.dkorablin.quizapp.data.db.entity.TopicEntity
import com.dkorablin.quizapp.data.db.entity.UserRole
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет правила справочника тем на базе в памяти. */
@RunWith(AndroidJUnit4::class)
class RoomTopicRepositoryTest {
    @get:Rule
    val rule = DatabaseRule()

    private var user: CurrentUser? = CurrentUser(1, "teacher", "Преподаватель", UserRole.TEACHER)
    private val repository by lazy { RoomTopicRepository(rule.db) { user } }

    @Test
    fun `тема добавляется, меняет язык и удаляется`(): Unit = runBlocking {
        val kotlin = addLanguage("Kotlin")
        assertEquals(ChangeResult.DONE, repository.save(TopicEntity(languageId = null, name = "Корутины")))
        val id = repository.observeAll().first().single().topic.id
        assertEquals(ChangeResult.DONE, repository.save(TopicEntity(id, kotlin, "Корутины")))
        assertEquals("Kotlin", repository.observeAll().first().single().languageName)
        assertEquals(TopicEntity(id, kotlin, "Корутины"), repository.find(id))
        assertEquals(ChangeResult.DONE, repository.delete(id))
        assertEquals(ChangeResult.NOT_FOUND, repository.delete(id))
        assertEquals(ChangeResult.NOT_FOUND, repository.save(TopicEntity(id, kotlin, "Корутины")))
    }

    @Test
    fun `повтор отклоняется только внутри одного языка`(): Unit = runBlocking {
        val kotlin = addLanguage("Kotlin")
        val html = addLanguage("HTML")
        listOf(kotlin, null).forEach { language ->
            assertEquals(ChangeResult.DONE, repository.save(TopicEntity(languageId = language, name = "Основы")))
            assertEquals(ChangeResult.DUPLICATE, repository.save(TopicEntity(languageId = language, name = "ОСНОВЫ")))
        }
        assertEquals(ChangeResult.DONE, repository.save(TopicEntity(languageId = html, name = "Основы")))
        // Перенос темы к языку, где такое название уже занято, тоже повтор.
        val htmlTopic = checkNotNull(rule.db.topicDao().find(html, "Основы"))
        assertEquals(ChangeResult.DUPLICATE, repository.save(htmlTopic.copy(languageId = kotlin)))
    }

    @Test
    fun `тема с тестами не удаляется`(): Unit = runBlocking {
        val id = rule.addTopic()
        rule.addTest("test", id, rule.addUser("author"))
        assertEquals(ChangeResult.IN_USE, repository.delete(id))
        assertEquals(1, repository.observeAll().first().single().testCount)
    }

    @Test
    fun `студент и работа без входа не меняют справочник`(): Unit = runBlocking {
        val id = rule.addTopic()
        listOf(CurrentUser(2, "student", "Студент", UserRole.STUDENT), null).forEach {
            user = it
            assertEquals(ChangeResult.DENIED, repository.save(TopicEntity(languageId = null, name = "Новая")))
            assertEquals(ChangeResult.DENIED, repository.delete(id))
        }
        assertEquals(listOf(id), repository.observeAll().first().map { it.topic.id })
    }

    private suspend fun addLanguage(name: String) = rule.db.languageDao().insert(LanguageEntity(name = name))
}

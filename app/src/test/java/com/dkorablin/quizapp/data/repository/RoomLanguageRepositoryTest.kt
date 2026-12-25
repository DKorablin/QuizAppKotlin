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

/** Проверяет правила справочника языков на базе в памяти. */
@RunWith(AndroidJUnit4::class)
class RoomLanguageRepositoryTest {
    @get:Rule
    val rule = DatabaseRule()

    private var user: CurrentUser? = CurrentUser(1, "teacher", "Преподаватель", UserRole.TEACHER)
    private val repository by lazy { RoomLanguageRepository(rule.db) { user } }

    @Test
    fun `язык добавляется, изменяется и удаляется`(): Unit = runBlocking {
        assertEquals(ChangeResult.DONE, repository.save(LanguageEntity(name = "Котлин")))
        val id = repository.observeAll().first().single().id
        assertEquals(ChangeResult.DONE, repository.save(LanguageEntity(id, "Kotlin")))
        assertEquals(LanguageEntity(id, "Kotlin"), repository.find(id))
        assertEquals(ChangeResult.DONE, repository.delete(id))
        assertEquals(ChangeResult.NOT_FOUND, repository.delete(id))
        assertEquals(ChangeResult.NOT_FOUND, repository.save(LanguageEntity(id, "Kotlin")))
    }

    @Test
    fun `повтор названия отклоняется без учёта регистра, в том числе кириллицы`(): Unit = runBlocking {
        repository.save(LanguageEntity(name = "Паскаль"))
        assertEquals(ChangeResult.DUPLICATE, repository.save(LanguageEntity(name = "ПАСКАЛЬ")))
        // Сменить регистр собственного названия можно.
        val id = repository.observeAll().first().single().id
        assertEquals(ChangeResult.DONE, repository.save(LanguageEntity(id, "ПАСКАЛЬ")))
    }

    @Test
    fun `язык с темами не удаляется`(): Unit = runBlocking {
        val id = rule.db.languageDao().insert(LanguageEntity(name = "Kotlin"))
        rule.db.topicDao().insert(TopicEntity(languageId = id, name = "Основы"))
        assertEquals(ChangeResult.IN_USE, repository.delete(id))
    }

    @Test
    fun `студент и работа без входа не меняют справочник`(): Unit = runBlocking {
        val id = rule.db.languageDao().insert(LanguageEntity(name = "Kotlin"))
        listOf(CurrentUser(2, "student", "Студент", UserRole.STUDENT), null).forEach {
            user = it
            assertEquals(ChangeResult.DENIED, repository.save(LanguageEntity(name = "HTML")))
            assertEquals(ChangeResult.DENIED, repository.delete(id))
        }
        assertEquals(listOf(LanguageEntity(id, "Kotlin")), repository.observeAll().first())
    }
}

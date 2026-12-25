package com.dkorablin.quizapp.data.db.dao

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dkorablin.quizapp.data.db.DatabaseRule
import com.dkorablin.quizapp.data.db.entity.SourceEntity
import com.dkorablin.quizapp.data.db.entity.SyncLogEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Проверяет журнал импорта на базе в памяти. */
@RunWith(AndroidJUnit4::class)
class SyncLogDaoTest {
    @get:Rule
    val database = DatabaseRule()

    @Test
    fun `журнал хранит итог и удаляется вместе с источником`(): Unit = runBlocking {
        val log = database.db.syncLogDao()
        val sources = database.db.sourceDao()
        val userId = database.addUser("teacher")
        val sourceId = sources.insert(SourceEntity(name = "GitHub", owner = "owner", repo = "repo", branch = "main", path = "tests"))

        log.insert(SyncLogEntity(sourceId = sourceId, userId = userId, startedAt = 100))
        val entry = SyncLogEntity(sourceId = sourceId, userId = userId, startedAt = 200)
        val id = log.insert(entry)
        assertEquals(1, log.update(entry.copy(id = id, finishedAt = 300, added = 5, failed = 1, message = "bad.json")))

        assertEquals(2, log.observeBySource(sourceId, limit = 10).first().size)
        val latest = log.observeBySource(sourceId, limit = 1).first().single()
        assertEquals(id, latest.id)
        assertEquals(5, latest.added)
        assertEquals("bad.json", latest.message)

        sources.deleteById(sourceId)
        assertTrue(log.observeBySource(sourceId, limit = 10).first().isEmpty())
    }
}

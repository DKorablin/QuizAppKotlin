package com.dkorablin.quizapp.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.dkorablin.quizapp.data.db.entity.SyncLogEntity
import kotlinx.coroutines.flow.Flow

/** Доступ к журналу импорта. */
@Dao
interface SyncLogDao {
    /** Последние [limit] записей по источнику, начиная с новой; список обновляется при изменении данных. */
    @Query("SELECT * FROM SyncLog WHERE SourceId = :sourceId ORDER BY StartedAt DESC, Id DESC LIMIT :limit")
    fun observeBySource(sourceId: Long, limit: Int): Flow<List<SyncLogEntity>>

    /** Добавляет запись о начале импорта и возвращает её идентификатор. */
    @Insert
    suspend fun insert(entry: SyncLogEntity): Long

    /** Сохраняет итог импорта и возвращает количество изменённых записей. */
    @Update
    suspend fun update(entry: SyncLogEntity): Int
}

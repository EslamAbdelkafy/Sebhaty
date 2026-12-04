package com.tasbeeh.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DhikrDao {
    @Query("SELECT * FROM adhkar ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<DhikrEntity>>

    @Query("SELECT * FROM adhkar ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllSync(): List<DhikrEntity>

    @Query("SELECT * FROM adhkar WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DhikrEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM adhkar")
    suspend fun getMaxSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(dhikr: DhikrEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<DhikrEntity>)

    @Update
    suspend fun update(dhikr: DhikrEntity)

    @Update
    suspend fun updateAll(items: List<DhikrEntity>)

    @Delete
    suspend fun delete(dhikr: DhikrEntity)

    @Query("UPDATE adhkar SET currentCount = currentCount + :delta, totalCount = totalCount + :delta WHERE id = :id")
    suspend fun addDelta(id: Long, delta: Int)

    @Query("UPDATE adhkar SET currentCount = 0 WHERE id = :id")
    suspend fun resetCurrentCount(id: Long)

    @Query("DELETE FROM adhkar")
    suspend fun deleteAll()
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions ORDER BY endedAt DESC")
    fun observeAll(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions ORDER BY endedAt DESC")
    suspend fun getAllSync(): List<SessionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: SessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<SessionEntity>)

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()
}

@Dao
interface DailyStatDao {
    @Query("SELECT * FROM daily_stats ORDER BY dateStr DESC")
    fun observeAll(): Flow<List<DailyStatEntity>>

    @Query("SELECT * FROM daily_stats ORDER BY dateStr DESC")
    suspend fun getAllSync(): List<DailyStatEntity>

    @Query("SELECT * FROM daily_stats WHERE dateStr = :dateStr LIMIT 1")
    suspend fun getByDate(dateStr: String): DailyStatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stat: DailyStatEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(stats: List<DailyStatEntity>)

    @Query("DELETE FROM daily_stats")
    suspend fun deleteAll()
}

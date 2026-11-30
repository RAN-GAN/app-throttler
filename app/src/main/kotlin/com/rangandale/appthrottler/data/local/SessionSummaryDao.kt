package com.rangandale.appthrottler.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionSummaryDao {
    @Query("SELECT * FROM session_summaries ORDER BY startTimeMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<SessionSummaryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(summary: SessionSummaryEntity): Long

    @Query("DELETE FROM session_summaries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM session_summaries")
    suspend fun deleteAll()
}

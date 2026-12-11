package com.orga.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY createdAt DESC, id DESC")
    fun getAllMemories(): Flow<List<MemoryFact>>

    @Query("SELECT * FROM memories ORDER BY createdAt ASC, id ASC")
    suspend fun getAllMemoriesList(): List<MemoryFact>

    @Insert
    suspend fun insert(fact: MemoryFact): Long

    @Query("SELECT COUNT(*) FROM memories WHERE text = :text")
    suspend fun countWithText(text: String): Int

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM memories")
    suspend fun clearAll()
}

package com.orga.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages ORDER BY timestamp ASC, id ASC")
    fun getAllMessages(): Flow<List<Message>>

    @Query("SELECT * FROM messages ORDER BY timestamp DESC, id DESC LIMIT :n")
    suspend fun getLast(n: Int): List<Message>

    @Insert
    suspend fun insertMessage(message: Message)

    @Query("DELETE FROM messages")
    suspend fun clearAll()
}
package com.orga.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A durable fact the assistant may reuse, managed by the user in the Memory screen. */
@Entity(tableName = "memories")
data class MemoryFact(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val conversationId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

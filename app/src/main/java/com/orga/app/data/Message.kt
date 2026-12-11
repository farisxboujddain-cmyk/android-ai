package com.orga.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Kinds of stored rows. Only [KIND_CHAT] rows are sent to the model as history. */
const val KIND_CHAT = "chat"
const val KIND_TOOL = "tool"
const val KIND_ERROR = "error"

@Entity(
    tableName = "messages",
    indices = [Index(value = ["conversationId", "timestamp"])]
)
data class Message(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis(),
    val conversationId: Long = 1,
    val kind: String = KIND_CHAT,
    val imagePath: String? = null
)

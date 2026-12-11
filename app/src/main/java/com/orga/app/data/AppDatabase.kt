package com.orga.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 -> v2 (Jarvis 2.0):
 * - new tables: conversations, notes, memories
 * - messages gain conversationId (existing rows belong to conversation 1),
 *   kind (existing rows are chat) and imagePath
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `conversations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `notes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `body` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `memories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, `conversationId` INTEGER, `createdAt` INTEGER NOT NULL)"
        )
        db.execSQL("ALTER TABLE `messages` ADD COLUMN `conversationId` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `messages` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'chat'")
        db.execSQL("ALTER TABLE `messages` ADD COLUMN `imagePath` TEXT DEFAULT NULL")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_messages_conversationId_timestamp` ON `messages` (`conversationId`, `timestamp`)"
        )
        val now = System.currentTimeMillis()
        db.execSQL(
            "INSERT INTO `conversations` (`id`, `title`, `createdAt`, `updatedAt`) VALUES (1, 'Nouvelle discussion', $now, $now)"
        )
    }
}

@Database(
    entities = [Message::class, Conversation::class, Note::class, MemoryFact::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun conversationDao(): ConversationDao
    abstract fun noteDao(): NoteDao
    abstract fun memoryDao(): MemoryDao
}

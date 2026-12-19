package com.nexora.titanium

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.content.ContentValues

/**
 * On-device shared work memory.
 * Provider adapters can read the same project transcript/checkpoint when they are added.
 */
class WorkMemoryStore(context: Context) : SQLiteOpenHelper(
    context, "nexora_work_memory.db", null, 1
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                project_id TEXT NOT NULL,
                body TEXT NOT NULL,
                from_user INTEGER NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE checkpoints (
                project_id TEXT PRIMARY KEY,
                summary TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                message_count INTEGER NOT NULL
            )""".trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Versioned migrations will be added as the schema evolves.
    }

    fun saveMessage(projectId: String, body: String, fromUser: Boolean) {
        val values = ContentValues().apply {
            put("project_id", projectId)
            put("body", body)
            put("from_user", if (fromUser) 1 else 0)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insert("messages", null, values)
    }

    fun loadMessages(projectId: String): List<ChatMessage> {
        val result = mutableListOf<ChatMessage>()
        readableDatabase.query(
            "messages", arrayOf("body", "from_user"), "project_id = ?",
            arrayOf(projectId), null, null, "id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += ChatMessage(cursor.getString(0), cursor.getInt(1) == 1)
            }
        }
        return result
    }

    /** Save a compact handoff snapshot shared by all provider adapters. */
    fun saveCheckpoint(projectId: String, summary: String, messageCount: Int) {
        val values = ContentValues().apply {
            put("project_id", projectId)
            put("summary", summary)
            put("updated_at", System.currentTimeMillis())
            put("message_count", messageCount)
        }
        writableDatabase.insertWithOnConflict(
            "checkpoints", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun loadCheckpoint(projectId: String): String? =
        readableDatabase.query(
            "checkpoints", arrayOf("summary"), "project_id = ?",
            arrayOf(projectId), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    fun closeStore() = close()
}

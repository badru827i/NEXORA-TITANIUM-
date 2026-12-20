package com.nexora.titanium

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class ProjectMemory(
    val projectId: String,
    val title: String,
    val instructions: String,
    val summary: String,
    val progress: String,
    val updatedAt: Long
)

/**
 * On-device project memory shared by every provider/account profile.
 * Provider credentials are deliberately kept outside this database.
 */
class WorkMemoryStore(context: Context) : SQLiteOpenHelper(
    context.applicationContext, "nexora_work_memory.db", null, DATABASE_VERSION
) {
    companion object {
        private const val DATABASE_VERSION = 2
        private const val DEFAULT_TITLE = "Untitled project"
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        createProjectsTable(db)
        createMessagesTable(db)
        createCheckpointsTable(db)
        createIndexes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Migrations must be additive: existing conversations are never dropped.
        if (oldVersion < 2) {
            createProjectsTable(db)
            db.execSQL(
                """INSERT OR IGNORE INTO projects
                   (project_id, title, instructions, summary, progress, created_at, updated_at)
                   SELECT project_id, ?, '', '', '', MIN(created_at), MAX(created_at)
                   FROM messages GROUP BY project_id""".trimIndent(),
                arrayOf(DEFAULT_TITLE)
            )
            createIndexes(db)
        }
    }

    private fun createProjectsTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS projects (
                project_id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                instructions TEXT NOT NULL DEFAULT '',
                summary TEXT NOT NULL DEFAULT '',
                progress TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )""".trimIndent()
        )
    }

    private fun createMessagesTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                project_id TEXT NOT NULL,
                body TEXT NOT NULL,
                from_user INTEGER NOT NULL CHECK(from_user IN (0, 1)),
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
    }

    private fun createCheckpointsTable(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS checkpoints (
                project_id TEXT PRIMARY KEY NOT NULL,
                summary TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                message_count INTEGER NOT NULL CHECK(message_count >= 0)
            )""".trimIndent()
        )
    }

    private fun createIndexes(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS index_messages_project_id_id ON messages(project_id, id)")
    }

    private fun ensureProject(db: SQLiteDatabase, projectId: String) {
        require(projectId.isNotBlank()) { "Project ID cannot be blank." }
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("project_id", projectId)
            put("title", DEFAULT_TITLE)
            put("created_at", now)
            put("updated_at", now)
        }
        db.insertWithOnConflict("projects", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun saveMessage(projectId: String, body: String, fromUser: Boolean) {
        require(projectId.isNotBlank()) { "Project ID cannot be blank." }
        require(body.isNotBlank()) { "Message cannot be blank." }
        val db = writableDatabase
        db.beginTransaction()
        try {
            ensureProject(db, projectId)
            val values = ContentValues().apply {
                put("project_id", projectId)
                put("body", body)
                put("from_user", if (fromUser) 1 else 0)
                put("created_at", System.currentTimeMillis())
            }
            val id = db.insertOrThrow("messages", null, values)
            check(id > 0) { "Unable to save message." }
            db.execSQL(
                "UPDATE projects SET updated_at = ? WHERE project_id = ?",
                arrayOf(System.currentTimeMillis(), projectId)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadMessages(projectId: String): List<ChatMessage> {
        if (projectId.isBlank()) return emptyList()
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

    fun saveProjectContext(
        projectId: String,
        title: String,
        instructions: String,
        summary: String,
        progress: String
    ) {
        require(projectId.isNotBlank()) { "Project ID cannot be blank." }
        val db = writableDatabase
        db.beginTransaction()
        try {
            ensureProject(db, projectId)
            val values = ContentValues().apply {
                put("title", title.trim().ifEmpty { DEFAULT_TITLE })
                put("instructions", instructions)
                put("summary", summary)
                put("progress", progress)
                put("updated_at", System.currentTimeMillis())
            }
            db.update("projects", values, "project_id = ?", arrayOf(projectId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadProject(projectId: String): ProjectMemory? {
        if (projectId.isBlank()) return null
        return readableDatabase.query(
            "projects",
            arrayOf("project_id", "title", "instructions", "summary", "progress", "updated_at"),
            "project_id = ?", arrayOf(projectId), null, null, null
        ).use { cursor ->
            if (!cursor.moveToFirst()) null else ProjectMemory(
                projectId = cursor.getString(0),
                title = cursor.getString(1),
                instructions = cursor.getString(2),
                summary = cursor.getString(3),
                progress = cursor.getString(4),
                updatedAt = cursor.getLong(5)
            )
        }
    }

    /** Save a compact handoff snapshot shared by all provider adapters. */
    fun saveCheckpoint(projectId: String, summary: String, messageCount: Int) {
        require(projectId.isNotBlank()) { "Project ID cannot be blank." }
        require(messageCount >= 0) { "Message count cannot be negative." }
        val db = writableDatabase
        db.beginTransaction()
        try {
            ensureProject(db, projectId)
            val values = ContentValues().apply {
                put("project_id", projectId)
                put("summary", summary)
                put("updated_at", System.currentTimeMillis())
                put("message_count", messageCount)
            }
            db.insertWithOnConflict(
                "checkpoints", null, values, SQLiteDatabase.CONFLICT_REPLACE
            )
            db.execSQL(
                "UPDATE projects SET summary = ?, updated_at = ? WHERE project_id = ?",
                arrayOf(summary, System.currentTimeMillis(), projectId)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun loadCheckpoint(projectId: String): String? {
        if (projectId.isBlank()) return null
        return readableDatabase.query(
            "checkpoints", arrayOf("summary"), "project_id = ?",
            arrayOf(projectId), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }

    fun closeStore() = close()
}

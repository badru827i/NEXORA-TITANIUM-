package com.nexora.titanium

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

data class WorkspaceProject(
    val id: String,
    val title: String,
    val description: String,
    val instructions: String,
    val pinned: Boolean,
    val updatedAt: Long
)

data class WorkspaceConversation(
    val id: String,
    val projectId: String,
    val title: String,
    val providerPreference: String,
    val updatedAt: Long
)

data class ProjectFileRecord(
    val id: String,
    val projectId: String,
    val displayName: String,
    val uri: String,
    val mimeType: String,
    val sizeBytes: Long,
    val source: String,
    val checksum: String?
)

/**
 * Provider-neutral local workspace memory. Provider adapters share the same projects,
 * conversations, transcript and checkpoint history. Credentials are stored elsewhere
 * in the Android Keystore-backed provider vault.
 */
class WorkMemoryStore(context: Context) : SQLiteOpenHelper(
    context.applicationContext, "nexora_work_memory.db", null, 2
) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        createWorkspaceTables(db)
        createMessageTables(db)
        createOperationalTables(db)
        val now = System.currentTimeMillis()
        db.insert("projects", null, ContentValues().apply {
            put("id", DEFAULT_PROJECT_ID)
            put("title", "My Workspace")
            put("description", "")
            put("instructions", "")
            put("created_at", now)
            put("updated_at", now)
            put("pinned", 1)
        })
        db.insert("conversations", null, ContentValues().apply {
            put("id", DEFAULT_CONVERSATION_ID)
            put("project_id", DEFAULT_PROJECT_ID)
            put("title", "New chat")
            put("provider_preference", "Auto Router")
            put("created_at", now)
            put("updated_at", now)
        })
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) migrateV1ToV2(db)
    }

    private fun migrateV1ToV2(db: SQLiteDatabase) {
        createWorkspaceTables(db)
            db.execSQL("ALTER TABLE messages ADD COLUMN conversation_id TEXT NOT NULL DEFAULT 'legacy-default'")
            db.execSQL("ALTER TABLE messages ADD COLUMN provider_id TEXT")
            db.execSQL("ALTER TABLE messages ADD COLUMN account_id TEXT")
            db.execSQL("ALTER TABLE messages ADD COLUMN status TEXT NOT NULL DEFAULT 'complete'")
            db.execSQL("ALTER TABLE messages ADD COLUMN attachment_json TEXT NOT NULL DEFAULT '[]'")
            createOperationalTables(db)

            val projectIds = mutableListOf<String>()
            db.rawQuery("SELECT DISTINCT project_id FROM messages", null).use { cursor ->
                while (cursor.moveToNext()) projectIds += cursor.getString(0)
            }
            db.rawQuery("SELECT DISTINCT project_id FROM checkpoints", null).use { cursor ->
                while (cursor.moveToNext()) projectIds += cursor.getString(0)
            }
            if (projectIds.isEmpty()) projectIds += DEFAULT_PROJECT_ID
            val now = System.currentTimeMillis()
            projectIds.distinct().forEach { projectId ->
                db.insertWithOnConflict("projects", null, ContentValues().apply {
                    put("id", projectId)
                    put("title", if (projectId == DEFAULT_PROJECT_ID) "My Workspace" else "Imported project")
                    put("description", "")
                    put("instructions", "")
                    put("created_at", now)
                    put("updated_at", now)
                    put("pinned", if (projectId == DEFAULT_PROJECT_ID) 1 else 0)
                }, SQLiteDatabase.CONFLICT_IGNORE)
                val conversationId = "legacy-$projectId"
                db.insertWithOnConflict("conversations", null, ContentValues().apply {
                    put("id", conversationId)
                    put("project_id", projectId)
                    put("title", "Imported chat")
                    put("provider_preference", "Auto Router")
                    put("created_at", now)
                    put("updated_at", now)
                }, SQLiteDatabase.CONFLICT_IGNORE)
                db.execSQL(
                    "UPDATE messages SET conversation_id = ? WHERE project_id = ?",
                    arrayOf(conversationId, projectId)
                )
            }

            db.rawQuery("SELECT project_id, summary, updated_at, message_count FROM checkpoints", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val projectId = cursor.getString(0)
                    db.insert("checkpoint_history", null, ContentValues().apply {
                        put("id", UUID.randomUUID().toString())
                        put("project_id", projectId)
                        put("conversation_id", "legacy-$projectId")
                        put("summary", cursor.getString(1))
                        put("decisions", "")
                        put("active_tasks", "")
                        put("files_json", "[]")
                        put("last_message_id", null as String?)
                        put("created_at", cursor.getLong(2))
                    })
                }
            }
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_project_conversation ON messages(project_id, conversation_id, id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_conversations_project_updated ON conversations(project_id, updated_at DESC)")
    }

    private fun createWorkspaceTables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS projects (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                description TEXT NOT NULL DEFAULT '',
                instructions TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                pinned INTEGER NOT NULL DEFAULT 0
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS conversations (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL,
                title TEXT NOT NULL,
                provider_preference TEXT NOT NULL DEFAULT 'Auto Router',
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE
            )""".trimIndent()
        )
    }

    private fun createMessageTables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                project_id TEXT NOT NULL,
                conversation_id TEXT NOT NULL,
                body TEXT NOT NULL,
                from_user INTEGER NOT NULL,
                provider_id TEXT,
                account_id TEXT,
                status TEXT NOT NULL DEFAULT 'complete',
                attachment_json TEXT NOT NULL DEFAULT '[]',
                created_at INTEGER NOT NULL,
                FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE,
                FOREIGN KEY(conversation_id) REFERENCES conversations(id) ON DELETE CASCADE
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE checkpoints (
                project_id TEXT PRIMARY KEY,
                summary TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                message_count INTEGER NOT NULL,
                FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE
            )""".trimIndent()
        )
    }

    private fun createOperationalTables(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS checkpoint_history (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL,
                conversation_id TEXT,
                summary TEXT NOT NULL,
                decisions TEXT NOT NULL DEFAULT '',
                active_tasks TEXT NOT NULL DEFAULT '',
                files_json TEXT NOT NULL DEFAULT '[]',
                last_message_id TEXT,
                created_at INTEGER NOT NULL,
                FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS project_files (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL,
                display_name TEXT NOT NULL,
                uri TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                size_bytes INTEGER NOT NULL DEFAULT 0,
                source TEXT NOT NULL DEFAULT 'local',
                checksum TEXT,
                created_at INTEGER NOT NULL,
                FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS routing_events (
                id TEXT PRIMARY KEY NOT NULL,
                project_id TEXT NOT NULL,
                conversation_id TEXT,
                requested_provider TEXT NOT NULL,
                selected_provider TEXT,
                selected_account TEXT,
                reason TEXT NOT NULL,
                outcome TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                FOREIGN KEY(project_id) REFERENCES projects(id) ON DELETE CASCADE
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS mcp_servers (
                id TEXT PRIMARY KEY NOT NULL,
                name TEXT NOT NULL,
                endpoint TEXT NOT NULL,
                transport TEXT NOT NULL DEFAULT 'streamable_http',
                credential_alias TEXT,
                trust_policy TEXT NOT NULL DEFAULT 'ask',
                enabled INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS tool_approvals (
                id TEXT PRIMARY KEY NOT NULL,
                server_id TEXT NOT NULL,
                tool_name TEXT NOT NULL,
                input_summary TEXT NOT NULL,
                decision TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_project_conversation ON messages(project_id, conversation_id, id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_conversations_project_updated ON conversations(project_id, updated_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_checkpoint_history_project_time ON checkpoint_history(project_id, created_at DESC)")
    }

    fun createProject(title: String, description: String = "", instructions: String = ""): WorkspaceProject {
        require(title.isNotBlank()) { "Project title cannot be empty." }
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        writableDatabase.insertOrThrow("projects", null, ContentValues().apply {
            put("id", id)
            put("title", title.trim())
            put("description", description.trim())
            put("instructions", instructions.trim())
            put("created_at", now)
            put("updated_at", now)
            put("pinned", 0)
        })
        createConversation(id, "New chat")
        return WorkspaceProject(id, title.trim(), description.trim(), instructions.trim(), false, now)
    }

    fun listProjects(): List<WorkspaceProject> {
        val result = mutableListOf<WorkspaceProject>()
        readableDatabase.query(
            "projects",
            arrayOf("id", "title", "description", "instructions", "pinned", "updated_at"),
            null, null, null, null, "pinned DESC, updated_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += WorkspaceProject(
                    cursor.getString(0), cursor.getString(1), cursor.getString(2),
                    cursor.getString(3), cursor.getInt(4) == 1, cursor.getLong(5)
                )
            }
        }
        return result
    }

    fun updateProjectInstructions(projectId: String, instructions: String) {
        writableDatabase.update(
            "projects",
            ContentValues().apply {
                put("instructions", instructions)
                put("updated_at", System.currentTimeMillis())
            },
            "id = ?",
            arrayOf(projectId)
        )
    }

    fun getProjectInstructions(projectId: String): String =
        readableDatabase.query(
            "projects", arrayOf("instructions"), "id = ?",
            arrayOf(projectId), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else "" }

    fun createConversation(projectId: String, title: String): WorkspaceConversation {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        writableDatabase.insertOrThrow("conversations", null, ContentValues().apply {
            put("id", id)
            put("project_id", projectId)
            put("title", title.ifBlank { "New chat" })
            put("provider_preference", "Auto Router")
            put("created_at", now)
            put("updated_at", now)
        })
        return WorkspaceConversation(id, projectId, title.ifBlank { "New chat" }, "Auto Router", now)
    }

    fun listConversations(projectId: String): List<WorkspaceConversation> {
        val result = mutableListOf<WorkspaceConversation>()
        readableDatabase.query(
            "conversations",
            arrayOf("id", "project_id", "title", "provider_preference", "updated_at"),
            "project_id = ?", arrayOf(projectId), null, null, "updated_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += WorkspaceConversation(
                    cursor.getString(0), cursor.getString(1), cursor.getString(2),
                    cursor.getString(3), cursor.getLong(4)
                )
            }
        }
        return result
    }

    fun saveMessage(
        projectId: String,
        body: String,
        fromUser: Boolean,
        conversationId: String = DEFAULT_CONVERSATION_ID,
        providerId: String? = null,
        accountId: String? = null,
        status: String = "complete",
        attachmentJson: String = "[]"
    ) {
        val resolvedConversationId = resolveConversationId(projectId, conversationId)
        ensureProjectAndConversation(projectId, resolvedConversationId)
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("project_id", projectId)
            put("conversation_id", resolvedConversationId)
            put("body", body)
            put("from_user", if (fromUser) 1 else 0)
            put("provider_id", providerId)
            put("account_id", accountId)
            put("status", status)
            put("attachment_json", attachmentJson)
            put("created_at", now)
        }
        writableDatabase.insert("messages", null, values)
        writableDatabase.update(
            "conversations",
            ContentValues().apply { put("updated_at", now) },
            "id = ?", arrayOf(resolvedConversationId)
        )
        writableDatabase.update(
            "projects",
            ContentValues().apply { put("updated_at", now) },
            "id = ?", arrayOf(projectId)
        )
    }

    private fun ensureProjectAndConversation(projectId: String, conversationId: String) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.insertWithOnConflict("projects", null, ContentValues().apply {
            put("id", projectId)
            put("title", if (projectId == DEFAULT_PROJECT_ID) "My Workspace" else "Project")
            put("created_at", now)
            put("updated_at", now)
            put("pinned", if (projectId == DEFAULT_PROJECT_ID) 1 else 0)
        }, SQLiteDatabase.CONFLICT_IGNORE)
        db.insertWithOnConflict("conversations", null, ContentValues().apply {
            put("id", conversationId)
            put("project_id", projectId)
            put("title", "New chat")
            put("provider_preference", "Auto Router")
            put("created_at", now)
            put("updated_at", now)
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun loadMessages(projectId: String, conversationId: String? = null): List<ChatMessage> {
        val result = mutableListOf<ChatMessage>()
        val selection = if (conversationId == null) "project_id = ?" else "project_id = ? AND conversation_id = ?"
        val args = if (conversationId == null) arrayOf(projectId) else arrayOf(projectId, conversationId)
        readableDatabase.query(
            "messages", arrayOf("body", "from_user"), selection,
            args, null, null, "id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += ChatMessage(cursor.getString(0), cursor.getInt(1) == 1)
            }
        }
        return result
    }

    /** Save the latest checkpoint and append an immutable handoff snapshot. */
    fun saveCheckpoint(
        projectId: String,
        summary: String,
        messageCount: Int,
        conversationId: String = DEFAULT_CONVERSATION_ID,
        decisions: String = "",
        activeTasks: String = "",
        filesJson: String = "[]",
        lastMessageId: String? = null
    ) {
        val resolvedConversationId = resolveConversationId(projectId, conversationId)
        ensureProjectAndConversation(projectId, resolvedConversationId)
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("project_id", projectId)
            put("summary", summary)
            put("updated_at", now)
            put("message_count", messageCount)
        }
        writableDatabase.insertWithOnConflict(
            "checkpoints", null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
        writableDatabase.insert("checkpoint_history", null, ContentValues().apply {
            put("id", UUID.randomUUID().toString())
            put("project_id", projectId)
            put("conversation_id", resolvedConversationId)
            put("summary", summary)
            put("decisions", decisions)
            put("active_tasks", activeTasks)
            put("files_json", filesJson)
            put("last_message_id", lastMessageId)
            put("created_at", now)
        })
    }

    fun loadCheckpoint(projectId: String): String? =
        readableDatabase.query(
            "checkpoints", arrayOf("summary"), "project_id = ?",
            arrayOf(projectId), null, null, null
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    fun recordRoutingEvent(
        projectId: String,
        conversationId: String?,
        requestedProvider: String,
        selectedProvider: String?,
        selectedAccount: String?,
        reason: String,
        outcome: String
    ) {
        writableDatabase.insert("routing_events", null, ContentValues().apply {
            put("id", UUID.randomUUID().toString())
            put("project_id", projectId)
            put("conversation_id", conversationId)
            put("requested_provider", requestedProvider)
            put("selected_provider", selectedProvider)
            put("selected_account", selectedAccount)
            put("reason", reason)
            put("outcome", outcome)
            put("created_at", System.currentTimeMillis())
        })
    }

    fun addProjectFile(
        projectId: String,
        displayName: String,
        uri: String,
        mimeType: String,
        sizeBytes: Long,
        source: String = "local",
        checksum: String? = null
    ): ProjectFileRecord {
        val record = ProjectFileRecord(
            UUID.randomUUID().toString(), projectId, displayName, uri,
            mimeType, sizeBytes, source, checksum
        )
        writableDatabase.insertOrThrow("project_files", null, ContentValues().apply {
            put("id", record.id)
            put("project_id", projectId)
            put("display_name", displayName)
            put("uri", uri)
            put("mime_type", mimeType)
            put("size_bytes", sizeBytes)
            put("source", source)
            put("checksum", checksum)
            put("created_at", System.currentTimeMillis())
        })
        return record
    }

    fun listProjectFiles(projectId: String): List<ProjectFileRecord> {
        val result = mutableListOf<ProjectFileRecord>()
        readableDatabase.query(
            "project_files",
            arrayOf("id", "project_id", "display_name", "uri", "mime_type", "size_bytes", "source", "checksum"),
            "project_id = ?", arrayOf(projectId), null, null, "created_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += ProjectFileRecord(
                    cursor.getString(0), cursor.getString(1), cursor.getString(2),
                    cursor.getString(3), cursor.getString(4), cursor.getLong(5),
                    cursor.getString(6), cursor.getString(7)
                )
            }
        }
        return result
    }

    private fun resolveConversationId(projectId: String, conversationId: String): String =
        if (projectId != DEFAULT_PROJECT_ID && conversationId == DEFAULT_CONVERSATION_ID) {
            "default-$projectId"
        } else {
            conversationId
        }

    fun deleteProject(projectId: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            listOf("messages", "checkpoints", "checkpoint_history", "project_files", "routing_events", "conversations")
                .forEach { table -> db.delete(table, "project_id = ?", arrayOf(projectId)) }
            db.delete("projects", "id = ?", arrayOf(projectId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun closeStore() = close()

    companion object {
        const val DEFAULT_PROJECT_ID = "default-project"
        const val DEFAULT_CONVERSATION_ID = "default-conversation"
    }
}

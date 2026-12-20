package com.nexora.titanium

import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WorkMemoryStoreTest {
    @Test fun persistsProjectTranscriptAttachmentsDecisionsAndCheckpoint() {
        val context = RuntimeEnvironment.getApplication<Context>()
        context.deleteDatabase("nexora_work_memory.db")
        var store = WorkMemoryStore(context)
        store.saveProjectContext("project-a", "Project A", "Use concise answers", "Current summary", "Phase 2")
        store.saveMessage("project-a", "User request", true)
        store.saveMessage("project-a", "Assistant response", false)
        store.saveCheckpoint("project-a", "Handoff summary", 2)
        store.saveAttachment("project-a", "brief.pdf", "application/pdf", "content://test/brief")
        store.saveDecision("project-a", "Keep one shared project transcript")
        store.closeStore()

        store = WorkMemoryStore(context)
        assertEquals("Project A", store.loadProject("project-a")?.title)
        assertEquals(2, store.loadMessages("project-a").size)
        assertEquals("Handoff summary", store.loadCheckpoint("project-a"))
        assertEquals("brief.pdf", store.loadAttachments("project-a").single().displayName)
        assertEquals("Keep one shared project transcript", store.loadDecisions("project-a").single().decision)
        assertTrue(store.loadMessages("project-b").isEmpty())
        store.closeStore()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBlankMessage() {
        val store = WorkMemoryStore(RuntimeEnvironment.getApplication())
        store.saveMessage("project-a", "   ", true)
    }
}

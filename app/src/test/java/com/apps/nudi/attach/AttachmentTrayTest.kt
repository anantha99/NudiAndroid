package com.apps.nudi.attach

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentTrayTest {
    private var now = 0L
    private val tray = AttachmentTray(maxItems = 3, ttlMillis = 1_000L, clock = { now })

    @Test
    fun add_capsAtMaxItemsDroppingOldest() {
        repeat(4) { index -> tray.add(attachment("a$index")) }

        assertEquals(listOf("a1", "a2", "a3"), tray.items.value.map { it.id })
    }

    @Test
    fun add_capEvictionDeletesDroppedBackingFile() {
        val oldest = File.createTempFile("nudi", ".bin")
        tray.add(attachment("a0", file = oldest))
        repeat(3) { index -> tray.add(attachment("b$index")) }

        assertFalse(oldest.exists())
    }

    @Test
    fun current_evictsExpiredEntries() {
        val expired = File.createTempFile("nudi", ".bin")
        tray.add(attachment("old", file = expired))
        now = 1_500L
        tray.add(attachment("new"))

        assertEquals(listOf("new"), tray.current().map { it.id })
        assertFalse(expired.exists())
    }

    @Test
    fun remove_deletesOnlyThatEntry() {
        val file = File.createTempFile("nudi", ".bin")
        tray.add(attachment("keep"))
        tray.add(attachment("drop", file = file))

        tray.remove("drop")

        assertEquals(listOf("keep"), tray.items.value.map { it.id })
        assertFalse(file.exists())
    }

    @Test
    fun clear_emptiesTrayAndDeletesFiles() {
        val file = File.createTempFile("nudi", ".bin")
        tray.add(attachment("a", file = file))
        tray.add(attachment("b"))

        tray.clear()

        assertTrue(tray.items.value.isEmpty())
        assertFalse(file.exists())
    }

    private fun attachment(id: String, file: File? = null): Attachment = Attachment(
        id = id,
        kind = AttachmentKind.Text,
        mimeType = "text/plain",
        displayName = id,
        localFile = file,
        text = "text-$id",
        sizeBytes = 1,
        sourcePackage = null,
        addedAtMillis = now,
    )
}

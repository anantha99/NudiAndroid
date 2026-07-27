package com.apps.nudi.attach

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory holding area for content the user shared with Nudi, waiting for a spoken command.
 * Oldest entries fall off past [maxItems]; anything older than [ttlMillis] is evicted lazily.
 */
class AttachmentTray(
    private val maxItems: Int = DEFAULT_MAX_ITEMS,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutableItems = MutableStateFlow<List<Attachment>>(emptyList())
    val items: StateFlow<List<Attachment>> = mutableItems.asStateFlow()

    fun add(attachment: Attachment) {
        val now = clock()
        val (fresh, expired) = mutableItems.value.partition { now - it.addedAtMillis < ttlMillis }
        val combined = fresh + attachment
        val next = combined.takeLast(maxItems)
        val dropped = expired + combined.take(combined.size - next.size)
        dropped.forEach(::deleteBackingFile)
        mutableItems.value = next
    }

    fun remove(id: String) {
        val (removed, kept) = mutableItems.value.partition { it.id == id }
        removed.forEach(::deleteBackingFile)
        mutableItems.value = kept
    }

    fun clear() {
        mutableItems.value.forEach(::deleteBackingFile)
        mutableItems.value = emptyList()
    }

    /** Evicts expired entries and returns what's left; call before building a prompt. */
    fun current(): List<Attachment> {
        val now = clock()
        val (kept, expired) = mutableItems.value.partition { now - it.addedAtMillis < ttlMillis }
        if (expired.isNotEmpty()) {
            expired.forEach(::deleteBackingFile)
            mutableItems.value = kept
        }
        return kept
    }

    private fun deleteBackingFile(attachment: Attachment) {
        attachment.localFile?.let { file -> runCatching { file.delete() } }
    }

    companion object {
        const val DEFAULT_MAX_ITEMS = 5
        const val DEFAULT_TTL_MILLIS = 15 * 60 * 1000L

        val shared = AttachmentTray()
    }
}

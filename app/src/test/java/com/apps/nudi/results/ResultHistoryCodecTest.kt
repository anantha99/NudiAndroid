package com.apps.nudi.results

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultHistoryCodecTest {
    @Test
    fun encodeThenDecode_roundTrips() {
        val records = listOf(record("a", 1L), record("b", 2L))

        val decoded = ResultHistoryCodec.decode(ResultHistoryCodec.encode(records))

        assertEquals(records, decoded)
    }

    @Test
    fun decode_toleratesGarbage() {
        assertTrue(ResultHistoryCodec.decode("not-json").isEmpty())
        assertTrue(ResultHistoryCodec.decode(null).isEmpty())
        assertTrue(ResultHistoryCodec.decode("").isEmpty())
    }

    @Test
    fun prune_ordersNewestFirstAndCaps() {
        val records = (1..25).map { record("r$it", it.toLong()) }

        val pruned = ResultHistoryCodec.prune(records, maxRecords = 20) { true }

        assertEquals(20, pruned.size)
        assertEquals("r25", pruned.first().id)
        assertEquals("r6", pruned.last().id)
    }

    @Test
    fun prune_dropsRecordsWithMissingFiles() {
        val records = listOf(record("keep", 2L), record("gone", 1L))

        val pruned = ResultHistoryCodec.prune(records, maxRecords = 20) { path -> !path.contains("gone") }

        assertEquals(listOf("keep"), pruned.map { it.id })
    }

    private fun record(id: String, createdAt: Long): ResultRecord = ResultRecord(
        id = id,
        title = "title-$id",
        mimeType = "application/pdf",
        filePath = "/tmp/$id.pdf",
        createdAtMillis = createdAt,
        savedToDownloads = true,
    )
}

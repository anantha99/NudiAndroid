package com.apps.nudi.results

import org.json.JSONArray
import org.json.JSONObject

data class ResultRecord(
    val id: String,
    val title: String,
    val mimeType: String,
    val filePath: String,
    val createdAtMillis: Long,
    val savedToDownloads: Boolean,
)

/** JSON (de)serialization and pruning kept pure so they can be unit tested. */
object ResultHistoryCodec {
    fun encode(records: List<ResultRecord>): String {
        val array = JSONArray()
        records.forEach { record ->
            array.put(
                JSONObject()
                    .put("id", record.id)
                    .put("title", record.title)
                    .put("mimeType", record.mimeType)
                    .put("filePath", record.filePath)
                    .put("createdAtMillis", record.createdAtMillis)
                    .put("savedToDownloads", record.savedToDownloads),
            )
        }
        return array.toString()
    }

    fun decode(json: String?): List<ResultRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                ResultRecord(
                    id = item.optString("id"),
                    title = item.optString("title"),
                    mimeType = item.optString("mimeType"),
                    filePath = item.optString("filePath"),
                    createdAtMillis = item.optLong("createdAtMillis"),
                    savedToDownloads = item.optBoolean("savedToDownloads"),
                )
            }
        }.getOrElse { emptyList() }
    }

    /** Newest first, capped, and without records whose backing file is gone. */
    fun prune(records: List<ResultRecord>, maxRecords: Int, fileExists: (String) -> Boolean): List<ResultRecord> =
        records
            .filter { fileExists(it.filePath) }
            .sortedByDescending { it.createdAtMillis }
            .take(maxRecords)
}

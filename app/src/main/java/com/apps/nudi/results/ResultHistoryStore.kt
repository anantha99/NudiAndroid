package com.apps.nudi.results

import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface ResultHistoryStore {
    val records: StateFlow<List<ResultRecord>>
    fun add(record: ResultRecord)
    fun refresh()
}

class AndroidResultHistoryStore(context: Context) : ResultHistoryStore {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mutableRecords = MutableStateFlow(load())
    override val records: StateFlow<List<ResultRecord>> = mutableRecords.asStateFlow()

    override fun add(record: ResultRecord) {
        val next = ResultHistoryCodec.prune(load() + record, MAX_RECORDS) { path -> File(path).exists() }
        prefs.edit().putString(KEY_RECORDS, ResultHistoryCodec.encode(next)).apply()
        mutableRecords.value = next
    }

    override fun refresh() {
        val pruned = ResultHistoryCodec.prune(load(), MAX_RECORDS) { path -> File(path).exists() }
        prefs.edit().putString(KEY_RECORDS, ResultHistoryCodec.encode(pruned)).apply()
        mutableRecords.value = pruned
    }

    private fun load(): List<ResultRecord> = ResultHistoryCodec.decode(prefs.getString(KEY_RECORDS, null))

    private companion object {
        const val PREFS_NAME = "nudi_result_history"
        const val KEY_RECORDS = "records"
        const val MAX_RECORDS = 20
    }
}

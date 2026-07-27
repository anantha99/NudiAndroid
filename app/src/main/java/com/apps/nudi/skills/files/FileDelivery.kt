package com.apps.nudi.skills.files

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.apps.nudi.R
import com.apps.nudi.agent.SkillResult
import com.apps.nudi.results.ResultHistoryStore
import com.apps.nudi.results.ResultRecord
import java.io.File
import java.util.UUID

/**
 * Where produced files go. Every file is written under filesDir/nudi_out first (it must exist
 * before the user decides anything); the spoken request then either named a target — share intent,
 * never touches Downloads — or didn't, in which case the file is copied to Downloads/Nudi and that
 * location is named on the result card. A result notification with actions survives app switches.
 */
class FileDelivery(
    private val context: Context,
    private val historyStore: ResultHistoryStore,
) {
    fun outputDir(): File = File(context.filesDir, "nudi_out").apply { mkdirs() }

    fun newOutputFile(name: String): File = File(File(outputDir(), UUID.randomUUID().toString()).apply { mkdirs() }, name)

    fun deliver(files: List<File>, mimeType: String, destination: String): SkillResult {
        if (files.isEmpty()) return SkillResult("Nothing was produced", success = false)
        files.forEach { file ->
            historyStore.add(
                ResultRecord(
                    id = UUID.randomUUID().toString(),
                    title = file.name,
                    mimeType = mimeType,
                    filePath = file.absolutePath,
                    createdAtMillis = System.currentTimeMillis(),
                    savedToDownloads = destination != DESTINATION_SHARE,
                ),
            )
        }

        val result = when (destination) {
            DESTINATION_SHARE -> share(files, mimeType)
            else -> saveToDownloads(files, mimeType)
        }
        if (result.success) postResultNotification(files, mimeType, result.message)
        return result
    }

    private fun share(files: List<File>, mimeType: String): SkillResult {
        val uris = ArrayList(files.map(::contentUri))
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
        }
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, "Share via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            SkillResult(if (files.size == 1) "Sharing ${files.first().name}" else "Sharing ${files.size} files")
        } catch (error: Exception) {
            saveToDownloads(files, mimeType)
        }
    }

    private fun saveToDownloads(files: List<File>, mimeType: String): SkillResult {
        var saved = 0
        files.forEach { file ->
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, file.name)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Nudi")
            }
            val uri = runCatching {
                context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            }.getOrNull() ?: return@forEach
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    file.inputStream().use { input -> input.copyTo(output) }
                }
                saved += 1
            }.onFailure { runCatching { context.contentResolver.delete(uri, null, null) } }
        }
        return if (saved == 0) {
            SkillResult("Couldn't save to Downloads", success = false)
        } else {
            SkillResult(
                if (saved == 1) "Saved ${files.first().name} to Downloads/Nudi" else "Saved $saved files to Downloads/Nudi",
            )
        }
    }

    private fun postResultNotification(files: List<File>, mimeType: String, message: String) {
        val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
        // Separate DEFAULT-importance channel: the foreground-service channel is LOW and would
        // silently minimize "your file is ready".
        notificationManager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notification_channel_results), NotificationManager.IMPORTANCE_DEFAULT),
        )

        val uri = contentUri(files.first())
        val open = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openPending = PendingIntent.getActivity(
            context,
            0,
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(R.string.notification_result_ready))
            .setContentText(message)
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .build()
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun contentUri(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    companion object {
        const val DESTINATION_SHARE = "share"
        const val DESTINATION_SAVE = "save"
        const val CHANNEL_ID = "nudi_results"
        const val NOTIFICATION_ID = 2001

        /** Common `destination` JSON-schema fragment for file-producing skills. */
        const val DESTINATION_SCHEMA =
            """"destination": {"type": "string", "enum": ["share", "save"], "description": "share opens the Android share sheet (use when the user named a target app or said to send it); save puts the file in Downloads/Nudi (default)."}"""
    }
}

package com.apps.nudi.attach

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Patterns
import android.widget.Toast
import java.io.File
import java.util.UUID

/**
 * Invisible entry point for the share sheet and the text-selection toolbar. The share sheet's URI
 * grant dies when this activity finishes, but the bubble service reads attachments later, so each
 * stream is copied into [trayDir] before finish().
 */
class ShareReceiverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val added = when (intent?.action) {
            Intent.ACTION_SEND -> handleSend(intent)
            Intent.ACTION_SEND_MULTIPLE -> handleSendMultiple(intent)
            Intent.ACTION_PROCESS_TEXT -> handleProcessText(intent)
            else -> 0
        }
        val message = when {
            added == 0 -> getString(com.apps.nudi.R.string.share_receive_failed)
            added == 1 -> getString(com.apps.nudi.R.string.share_receive_one)
            else -> getString(com.apps.nudi.R.string.share_receive_many, added)
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun handleSend(intent: Intent): Int {
        @Suppress("DEPRECATION")
        val stream = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        if (stream != null) return if (copyStreamToTray(stream, intent.type)) 1 else 0

        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim()
        if (!text.isNullOrBlank()) {
            addTextAttachment(text)
            return 1
        }
        return 0
    }

    private fun handleSendMultiple(intent: Intent): Int {
        @Suppress("DEPRECATION")
        val streams = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM) ?: return 0
        return streams.count { copyStreamToTray(it, intent.type) }
    }

    private fun handleProcessText(intent: Intent): Int {
        val text = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim()
        if (text.isNullOrBlank()) return 0
        addTextAttachment(text)
        return 1
    }

    private fun addTextAttachment(text: String) {
        val isLink = Patterns.WEB_URL.matcher(text).matches()
        AttachmentTray.shared.add(
            Attachment(
                id = UUID.randomUUID().toString(),
                kind = if (isLink) AttachmentKind.Link else AttachmentKind.Text,
                mimeType = "text/plain",
                displayName = text.take(40),
                localFile = null,
                text = text,
                sizeBytes = text.length.toLong(),
                sourcePackage = callingPackage,
                addedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    private fun copyStreamToTray(uri: Uri, declaredType: String?): Boolean {
        val mimeType = contentResolver.getType(uri) ?: declaredType
        val displayName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "shared"
        val id = UUID.randomUUID().toString()
        val target = File(trayDir(), "$id-${displayName.replace('/', '_').takeLast(60)}")

        return try {
            var copied = 0L
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        copied += read
                        if (copied > MAX_ATTACHMENT_BYTES) throw IllegalStateException("Attachment too large")
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return false

            AttachmentTray.shared.add(
                Attachment(
                    id = id,
                    kind = AttachmentKind.fromMimeType(mimeType),
                    mimeType = mimeType,
                    displayName = displayName,
                    localFile = target,
                    text = null,
                    sizeBytes = copied,
                    sourcePackage = callingPackage,
                    addedAtMillis = System.currentTimeMillis(),
                ),
            )
            true
        } catch (error: Exception) {
            runCatching { target.delete() }
            false
        }
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private fun trayDir(): File = File(cacheDir, "nudi_tray").apply { mkdirs() }

    private companion object {
        const val MAX_ATTACHMENT_BYTES = 100L * 1024 * 1024
    }
}

package com.apps.nudi.attach

import java.io.File

enum class AttachmentKind {
    Text,
    Link,
    Image,
    Pdf,
    Audio,
    File,
    ScreenText,
    ;

    companion object {
        fun fromMimeType(mimeType: String?): AttachmentKind = when {
            mimeType == null -> File
            mimeType.startsWith("image/") -> Image
            mimeType == "application/pdf" -> Pdf
            mimeType.startsWith("audio/") -> Audio
            mimeType.startsWith("text/") -> Text
            else -> File
        }
    }
}

data class Attachment(
    val id: String,
    val kind: AttachmentKind,
    val mimeType: String?,
    val displayName: String,
    val localFile: File?,
    val text: String?,
    val sizeBytes: Long,
    val sourcePackage: String?,
    val addedAtMillis: Long,
)

package com.apps.nudi.skills.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.apps.nudi.agent.NudiSkill
import com.apps.nudi.agent.SkillExecutionContext
import com.apps.nudi.agent.SkillResult
import com.apps.nudi.attach.Attachment
import com.apps.nudi.attach.AttachmentKind
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private fun destinationOf(args: JSONObject): String =
    if (args.optString("destination") == FileDelivery.DESTINATION_SHARE) FileDelivery.DESTINATION_SHARE else FileDelivery.DESTINATION_SAVE

private fun imageAttachments(context: SkillExecutionContext): List<Attachment> =
    context.attachments.filter { it.kind == AttachmentKind.Image && it.localFile?.exists() == true }

private fun pdfAttachment(context: SkillExecutionContext): Attachment? =
    context.attachments.firstOrNull { it.kind == AttachmentKind.Pdf && it.localFile?.exists() == true }

/** convert_image: re-encode attached images to png/jpeg/webp. */
class ConvertImageSkill(private val delivery: FileDelivery) : NudiSkill {
    override val name: String = "convert_image"
    override val description: String =
        "Convert the attached image(s) to another image format (png, jpeg, or webp), optionally with a quality setting."
    override val parameters: JSONObject = JSONObject(
        """
        {
          "type": "object",
          "properties": {
            "format": {"type": "string", "enum": ["png", "jpeg", "webp"], "description": "Target image format."},
            "quality": {"type": "integer", "minimum": 1, "maximum": 100, "description": "Compression quality for jpeg/webp. Default 90."},
            ${FileDelivery.DESTINATION_SCHEMA}
          },
          "required": ["format"]
        }
        """.trimIndent(),
    )

    override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult =
        withContext(Dispatchers.IO) {
            val args = JSONObject(argumentsJson)
            val sources = imageAttachments(executionContext)
            if (sources.isEmpty()) return@withContext SkillResult("Share an image with Nudi first", success = false)

            val format = args.optString("format", "png").lowercase()
            val quality = args.optInt("quality", 90).coerceIn(1, 100)
            val (compressFormat, extension, mimeType) = when (format) {
                "jpeg", "jpg" -> Triple(Bitmap.CompressFormat.JPEG, "jpg", "image/jpeg")
                "webp" -> Triple(Bitmap.CompressFormat.WEBP_LOSSY, "webp", "image/webp")
                else -> Triple(Bitmap.CompressFormat.PNG, "png", "image/png")
            }

            val outputs = sources.mapNotNull { attachment ->
                val bitmap = BitmapFactory.decodeFile(attachment.localFile!!.absolutePath) ?: return@mapNotNull null
                val target = delivery.newOutputFile("${attachment.displayName.substringBeforeLast('.')}.$extension")
                target.outputStream().use { output -> bitmap.compress(compressFormat, quality, output) }
                bitmap.recycle()
                target
            }
            if (outputs.isEmpty()) return@withContext SkillResult("Couldn't decode the attached image", success = false)
            delivery.deliver(outputs, mimeType, destinationOf(args))
        }
}

/** images_to_pdf: one page per attached image. */
class ImagesToPdfSkill(private val delivery: FileDelivery) : NudiSkill {
    override val name: String = "images_to_pdf"
    override val description: String = "Combine the attached image(s) into a single PDF, one page per image, in the order they were shared."
    override val parameters: JSONObject = JSONObject(
        """
        {
          "type": "object",
          "properties": {
            "file_name": {"type": "string", "description": "Base name for the PDF, without extension."},
            ${FileDelivery.DESTINATION_SCHEMA}
          }
        }
        """.trimIndent(),
    )

    override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult =
        withContext(Dispatchers.IO) {
            val args = JSONObject(argumentsJson)
            val sources = imageAttachments(executionContext)
            if (sources.isEmpty()) return@withContext SkillResult("Share an image with Nudi first", success = false)

            val document = PdfDocument()
            try {
                var pageNumber = 0
                sources.forEach { attachment ->
                    val bitmap = BitmapFactory.decodeFile(attachment.localFile!!.absolutePath) ?: return@forEach
                    pageNumber += 1
                    val page = document.startPage(
                        PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, pageNumber).create(),
                    )
                    page.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    document.finishPage(page)
                    bitmap.recycle()
                }
                if (pageNumber == 0) return@withContext SkillResult("Couldn't decode the attached images", success = false)

                val baseName = args.optString("file_name").ifBlank { "nudi" }
                val target = delivery.newOutputFile("$baseName.pdf")
                target.outputStream().use { output -> document.writeTo(output) }
                delivery.deliver(listOf(target), "application/pdf", destinationOf(args))
            } finally {
                document.close()
            }
        }
}

/** pdf_to_images: render each page of the attached PDF to a PNG. */
class PdfToImagesSkill(private val delivery: FileDelivery) : NudiSkill {
    override val name: String = "pdf_to_images"
    override val description: String = "Render the attached PDF's pages as PNG images (up to $MAX_PAGES pages)."
    override val parameters: JSONObject = JSONObject(
        """
        {
          "type": "object",
          "properties": {
            ${FileDelivery.DESTINATION_SCHEMA}
          }
        }
        """.trimIndent(),
    )

    override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult =
        withContext(Dispatchers.IO) {
            val args = JSONObject(argumentsJson)
            val source = pdfAttachment(executionContext)
                ?: return@withContext SkillResult("Share a PDF with Nudi first", success = false)

            val outputs = mutableListOf<File>()
            ParcelFileDescriptor.open(source.localFile!!, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val pages = renderer.pageCount.coerceAtMost(MAX_PAGES)
                    val baseName = source.displayName.substringBeforeLast('.')
                    for (index in 0 until pages) {
                        renderer.openPage(index).use { page ->
                            val bitmap = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val target = delivery.newOutputFile("$baseName-page${index + 1}.png")
                            target.outputStream().use { output -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, output) }
                            bitmap.recycle()
                            outputs.add(target)
                        }
                    }
                }
            }
            if (outputs.isEmpty()) return@withContext SkillResult("The PDF had no pages", success = false)
            delivery.deliver(outputs, "image/png", destinationOf(args))
        }

    private companion object {
        const val MAX_PAGES = 20
    }
}

/** text_to_pdf: lay finished text out on A4 pages. */
class TextToPdfSkill(private val delivery: FileDelivery) : NudiSkill {
    override val name: String = "text_to_pdf"
    override val description: String =
        "Create a PDF from text. Use when the user wants produced or attached text as a PDF document; pass the full text."
    override val parameters: JSONObject = JSONObject(
        """
        {
          "type": "object",
          "properties": {
            "text": {"type": "string", "description": "The full text content of the PDF."},
            "file_name": {"type": "string", "description": "Base name for the PDF, without extension."},
            ${FileDelivery.DESTINATION_SCHEMA}
          },
          "required": ["text"]
        }
        """.trimIndent(),
    )

    override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult =
        withContext(Dispatchers.IO) {
            val args = JSONObject(argumentsJson)
            val text = args.optString("text", "").trim()
            if (text.isBlank()) return@withContext SkillResult("Nudi produced no text for the PDF", success = false)

            val paint = TextPaint().apply {
                color = Color.BLACK
                textSize = 12f * 2
                isAntiAlias = true
            }
            val contentWidth = PAGE_WIDTH - 2 * MARGIN
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .build()

            val document = PdfDocument()
            try {
                val contentHeight = PAGE_HEIGHT - 2 * MARGIN
                var top = 0
                var pageNumber = 0
                while (top < layout.height) {
                    pageNumber += 1
                    val page = document.startPage(
                        PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create(),
                    )
                    val canvas: Canvas = page.canvas
                    canvas.drawColor(Color.WHITE, android.graphics.PorterDuff.Mode.SRC)
                    canvas.save()
                    canvas.clipRect(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - MARGIN)
                    canvas.translate(MARGIN.toFloat(), (MARGIN - top).toFloat())
                    layout.draw(canvas)
                    canvas.restore()
                    document.finishPage(page)
                    top += contentHeight
                }

                val baseName = args.optString("file_name").ifBlank { "nudi" }
                val target = delivery.newOutputFile("$baseName.pdf")
                target.outputStream().use { output -> document.writeTo(output) }
                delivery.deliver(listOf(target), "application/pdf", destinationOf(args))
            } finally {
                document.close()
            }
        }

    private companion object {
        // A4 at ~144 dpi for crisp text.
        const val PAGE_WIDTH = 1190
        const val PAGE_HEIGHT = 1684
        const val MARGIN = 96
    }
}

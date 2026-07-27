package com.apps.nudi.skills

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import com.apps.nudi.agent.NudiSkill
import com.apps.nudi.agent.SkillExecutionContext
import com.apps.nudi.agent.SkillResult
import com.apps.nudi.dictation.TextInjector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * The language-tools skill: the model does the translating/summarizing/drafting itself and hands
 * over finished text; this skill only decides where that text lands.
 */
class RespondWithTextSkill(
    private val context: Context,
    private val textInjector: TextInjector,
) : NudiSkill {
    override val name: String = "respond_with_text"

    override val description: String =
        "Deliver finished text to the user. Use for translation, transliteration, summaries, rewrites, " +
            "drafted replies, explanations, or text read from an attachment. destination 'insert' types it " +
            "into the focused text field, 'copy' puts it on the clipboard, 'share' opens the Android share sheet."

    override val parameters: JSONObject = JSONObject(
        """
        {
          "type": "object",
          "properties": {
            "text": {"type": "string", "description": "The finished text to deliver."},
            "destination": {"type": "string", "enum": ["insert", "copy", "share"], "description": "Where the text goes. Default insert."}
          },
          "required": ["text"]
        }
        """.trimIndent(),
    )

    override suspend fun execute(argumentsJson: String, executionContext: SkillExecutionContext): SkillResult {
        val args = runCatching { JSONObject(argumentsJson) }.getOrElse { return SkillResult("Nudi produced unreadable arguments", success = false) }
        val text = args.optString("text", "").trim()
        if (text.isBlank()) return SkillResult("Nudi produced no text", success = false)

        return when (args.optString("destination", "insert")) {
            "copy" -> copyToClipboard(text)
            "share" -> shareOut(text)
            else -> insert(text)
        }
    }

    private suspend fun insert(text: String): SkillResult = withContext(Dispatchers.Main) {
        val result = textInjector.injectText(text)
        if (result.inserted) {
            SkillResult(result.message)
        } else {
            // No usable field: fall back to the clipboard so the text isn't lost.
            copyToClipboard(text, prefix = "${result.message} — ")
        }
    }

    private fun copyToClipboard(text: String, prefix: String = ""): SkillResult {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val clip = ClipData.newPlainText("Nudi", text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboard.setPrimaryClip(clip)
        return SkillResult("${prefix}Copied to clipboard")
    }

    private fun shareOut(text: String): SkillResult {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(send, "Share via").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooser)
            SkillResult("Opening share sheet")
        } catch (error: Exception) {
            copyToClipboard(text, prefix = "Couldn't open share sheet — ")
        }
    }
}

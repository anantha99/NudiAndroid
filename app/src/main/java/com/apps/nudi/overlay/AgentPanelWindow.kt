package com.apps.nudi.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.apps.nudi.agent.AgentPhase
import com.apps.nudi.agent.AgentState

/**
 * Second overlay window under the bubble showing an Ask Nudi session: what was heard, what Nudi
 * plans or produced, and Confirm/Cancel when a side-effecting skill needs sign-off. Plain views,
 * like the bubble — Compose inside a service isn't worth the lifecycle plumbing.
 */
class AgentPanelWindow(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onConfirm: () -> Unit,
    private val onCancel: () -> Unit,
) {
    private var panel: LinearLayout? = null
    private var transcriptView: TextView? = null
    private var messageView: TextView? = null
    private var buttonRow: LinearLayout? = null
    private var confirmButton: TextView? = null
    private var cancelButton: TextView? = null

    fun update(state: AgentState) {
        if (state.phase == AgentPhase.Idle) {
            remove()
            return
        }
        val view = panel ?: build().also { addToWindow(it) }

        transcriptView?.apply {
            visibility = if (state.transcript.isBlank()) View.GONE else View.VISIBLE
            text = "“${state.transcript}”"
        }
        messageView?.text = state.message

        val awaiting = state.phase == AgentPhase.AwaitingConfirmation
        buttonRow?.visibility = if (awaiting || state.phase == AgentPhase.Done || state.phase == AgentPhase.Error) View.VISIBLE else View.GONE
        confirmButton?.visibility = if (awaiting) View.VISIBLE else View.GONE
        cancelButton?.text = if (awaiting) "Cancel" else "Dismiss"
        view.requestLayout()
    }

    fun remove() {
        panel?.let { view -> runCatching { windowManager.removeView(view) } }
        panel = null
        transcriptView = null
        messageView = null
        buttonRow = null
        confirmButton = null
        cancelButton = null
    }

    private fun build(): LinearLayout {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = GradientDrawable().apply {
                setColor(PANEL_BACKGROUND)
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), PANEL_BORDER)
            }
            elevation = dp(10).toFloat()
        }

        val title = TextView(context).apply {
            text = "Nudi"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(ACCENT)
        }
        container.addView(title)

        val transcript = TextView(context).apply {
            textSize = 14f
            setTypeface(Typeface.DEFAULT, Typeface.ITALIC)
            setTextColor(MUTED)
            setPadding(0, dp(6), 0, 0)
        }
        container.addView(transcript)

        val message = TextView(context).apply {
            textSize = 15f
            setTextColor(TEXT)
            setPadding(0, dp(8), 0, 0)
        }
        container.addView(message)

        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, 0)
        }
        val cancel = pillButton("Cancel", filled = false).apply {
            setOnClickListener { onCancel() }
        }
        val confirm = pillButton("Confirm", filled = true).apply {
            setOnClickListener { onConfirm() }
        }
        buttons.addView(cancel, LinearLayout.LayoutParams(0, WindowManager.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(8) })
        buttons.addView(confirm, LinearLayout.LayoutParams(0, WindowManager.LayoutParams.WRAP_CONTENT, 1f))
        container.addView(buttons)

        panel = container
        transcriptView = transcript
        messageView = message
        buttonRow = buttons
        confirmButton = confirm
        cancelButton = cancel
        return container
    }

    private fun pillButton(label: String, filled: Boolean): TextView = TextView(context).apply {
        text = label
        gravity = Gravity.CENTER
        textSize = 14f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(if (filled) PANEL_BACKGROUND else TEXT)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = GradientDrawable().apply {
            cornerRadius = dp(22).toFloat()
            if (filled) setColor(ACCENT) else setStroke(dp(1), PANEL_BORDER)
        }
    }

    private fun addToWindow(view: View) {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = dp(110)
            horizontalMargin = 0.04f
        }
        runCatching { windowManager.addView(view, params) }
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    private companion object {
        val PANEL_BACKGROUND = Color.rgb(0x1F, 0x1E, 0x1B)
        val PANEL_BORDER = Color.rgb(0x3A, 0x36, 0x31)
        val TEXT = Color.rgb(0xE8, 0xE4, 0xDF)
        val MUTED = Color.rgb(0x8C, 0x88, 0x82)
        val ACCENT = Color.rgb(0xC5, 0x9B, 0x6D)
    }
}

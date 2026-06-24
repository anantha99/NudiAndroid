package com.apps.unmute.dictation

interface TextInjector {
    fun injectText(text: String): TextInjectionResult
}

data class TextInjectionResult(
    val outcome: TextInjectionOutcome,
    val message: String,
    val copiedToClipboard: Boolean = false,
) {
    val inserted: Boolean
        get() = outcome == TextInjectionOutcome.InsertedWithSetText || outcome == TextInjectionOutcome.InsertedWithPaste
}

enum class TextInjectionOutcome {
    InsertedWithSetText,
    InsertedWithPaste,
    CopiedToClipboardFallback,
    NoAccessibilityService,
    NoFocusedField,
    SecureField,
}

object TextInsertion {
    fun insertAtSelection(current: String, selectionStart: Int, selectionEnd: Int, insertion: String): String? {
        if (selectionStart < 0 || selectionEnd < 0) return null
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, current.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, current.length)
        return current.substring(0, start) + insertion + current.substring(end)
    }
}

package com.apps.unmute.accessibility

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.view.accessibility.AccessibilityNodeInfo
import com.apps.unmute.dictation.TextInjectionOutcome
import com.apps.unmute.dictation.TextInjectionResult
import com.apps.unmute.dictation.TextInsertion
import java.lang.ref.WeakReference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AccessibilityBridge {
    private val lock = Any()
    private var serviceRef: WeakReference<UnmuteAccessibilityService>? = null
    private var focusedNode: AccessibilityNodeInfo? = null
    private val mutableFocusedField = MutableStateFlow<FocusedField?>(null)

    val focusedField: StateFlow<FocusedField?> = mutableFocusedField.asStateFlow()

    fun attach(service: UnmuteAccessibilityService) {
        serviceRef = WeakReference(service)
        refreshFromRoot(service)
    }

    fun detach(service: UnmuteAccessibilityService) {
        if (serviceRef?.get() == service) serviceRef = null
        clearFocusedNode()
    }

    fun updateFocusedNode(service: UnmuteAccessibilityService, source: AccessibilityNodeInfo?) {
        val candidate = source?.let { findFocusedEditableNode(it) } ?: findCurrentInputNode(service)
        if (candidate == null || !candidate.isEnabled || candidate.isPassword) {
            clearFocusedNode()
            return
        }

        synchronized(lock) {
            recycleFocusedNodeLocked()
            focusedNode = AccessibilityNodeInfo.obtain(candidate)
        }
        mutableFocusedField.value = FocusedField(
            packageName = candidate.packageName?.toString(),
            className = candidate.className?.toString(),
            isPassword = candidate.isPassword,
        )
    }

    fun refreshFromRoot(service: UnmuteAccessibilityService) {
        updateFocusedNode(service, null)
    }

    fun injectText(text: String): TextInjectionResult {
        val service = serviceRef?.get()
            ?: return TextInjectionResult(TextInjectionOutcome.NoAccessibilityService, "Enable Unmute Accessibility Service")
        val node = findCurrentInputNode(service)?.let { AccessibilityNodeInfo.obtain(it) }
            ?: synchronized(lock) { focusedNode?.let { AccessibilityNodeInfo.obtain(it) } }
            ?: return TextInjectionResult(TextInjectionOutcome.NoFocusedField, "No focused text field")

        try {
            if (!node.refresh() || !isUsableTextInput(node)) {
                return TextInjectionResult(TextInjectionOutcome.NoFocusedField, "Focused field disappeared")
            }
            if (node.isPassword) {
                return TextInjectionResult(TextInjectionOutcome.SecureField, "Secure fields are not supported")
            }

            val currentText = node.text?.toString().orEmpty()
            val replacement = TextInsertion.insertAtSelection(
                current = currentText,
                selectionStart = node.textSelectionStart,
                selectionEnd = node.textSelectionEnd,
                insertion = text,
            )
            if (replacement != null && setText(node, replacement)) {
                return TextInjectionResult(TextInjectionOutcome.InsertedWithSetText, "Inserted")
            }

            copyToClipboard(service, text)
            if (node.performAction(AccessibilityNodeInfo.ACTION_PASTE)) {
                scheduleClipboardClear(service, text, SUCCESSFUL_PASTE_CLIPBOARD_TTL_MS)
                return TextInjectionResult(TextInjectionOutcome.InsertedWithPaste, "Pasted", copiedToClipboard = true)
            }

            scheduleClipboardClear(service, text, MANUAL_FALLBACK_CLIPBOARD_TTL_MS)
            return TextInjectionResult(TextInjectionOutcome.CopiedToClipboardFallback, "Copied — paste manually", copiedToClipboard = true)
        } finally {
            runCatching { node.recycle() }
        }
    }

    private fun setText(node: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun copyToClipboard(service: UnmuteAccessibilityService, text: String) {
        val clipboard = service.getSystemService(ClipboardManager::class.java)
        clipboard.setPrimaryClip(sensitiveClip(text))
    }

    private fun sensitiveClip(text: String): ClipData {
        val clip = ClipData.newPlainText("Unmute transcript", text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        return clip
    }

    private fun scheduleClipboardClear(service: UnmuteAccessibilityService, text: String, delayMs: Long) {
        Handler(Looper.getMainLooper()).postDelayed({
            val clipboard = service.getSystemService(ClipboardManager::class.java)
            val current = clipboard.primaryClip
                ?.takeIf { it.itemCount > 0 }
                ?.getItemAt(0)
                ?.coerceToText(service)
                ?.toString()
            if (current == text) clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
        }, delayMs)
    }

    private fun clearFocusedNode() {
        synchronized(lock) { recycleFocusedNodeLocked() }
        mutableFocusedField.value = null
    }

    private fun findCurrentInputNode(service: UnmuteAccessibilityService): AccessibilityNodeInfo? {
        val inputFocus = service.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        return inputFocus?.let { findFocusedEditableNode(it) ?: it.takeIf(::isUsableTextInput) }
            ?: findFocusedEditableNode(service.rootInActiveWindow)
    }

    private fun recycleFocusedNodeLocked() {
        focusedNode?.let { node -> runCatching { node.recycle() } }
        focusedNode = null
    }

    private fun findFocusedEditableNode(node: AccessibilityNodeInfo?, depth: Int = 0): AccessibilityNodeInfo? {
        if (node == null || depth > MAX_SEARCH_DEPTH) return null
        if (isUsableTextInput(node) && (node.isFocused || node.textSelectionStart >= 0)) return node

        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val match = findFocusedEditableNode(child, depth + 1)
            if (match != null) return match
        }
        return null
    }

    private fun isUsableTextInput(node: AccessibilityNodeInfo): Boolean {
        if (!node.isEnabled || node.isPassword) return false
        return node.isEditable ||
            node.inputType != 0 ||
            node.textSelectionStart >= 0 ||
            node.supportsAction(AccessibilityNodeInfo.ACTION_SET_TEXT) ||
            node.supportsAction(AccessibilityNodeInfo.ACTION_PASTE) ||
            node.className?.toString()?.contains("EditText", ignoreCase = true) == true
    }

    private fun AccessibilityNodeInfo.supportsAction(actionId: Int): Boolean =
        actionList.any { action -> action.id == actionId }

    private const val MAX_SEARCH_DEPTH = 8
    private const val SUCCESSFUL_PASTE_CLIPBOARD_TTL_MS = 750L
    private const val MANUAL_FALLBACK_CLIPBOARD_TTL_MS = 10_000L
}

data class FocusedField(
    val packageName: String?,
    val className: String?,
    val isPassword: Boolean,
)

package com.apps.unmute.accessibility

import com.apps.unmute.dictation.TextInjectionResult
import com.apps.unmute.dictation.TextInjector

class AccessibilityTextInjector : TextInjector {
    override fun injectText(text: String): TextInjectionResult = AccessibilityBridge.injectText(text)
}

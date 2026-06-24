package com.apps.nudi.accessibility

import com.apps.nudi.dictation.TextInjectionResult
import com.apps.nudi.dictation.TextInjector

class AccessibilityTextInjector : TextInjector {
    override fun injectText(text: String): TextInjectionResult = AccessibilityBridge.injectText(text)
}

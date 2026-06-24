package com.apps.unmute.overlay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FloatingBubbleStateTest {
    @Test
    fun markRunning_updatesRunningState() {
        FloatingBubbleState.markRunning(false)
        assertFalse(FloatingBubbleState.running.value)

        FloatingBubbleState.markRunning(true)
        assertTrue(FloatingBubbleState.running.value)

        FloatingBubbleState.markRunning(false)
        assertFalse(FloatingBubbleState.running.value)
    }
}

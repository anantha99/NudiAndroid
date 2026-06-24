package com.apps.unmute.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextInsertionTest {
    @Test
    fun insertAtSelection_insertsAtCursor() {
        assertEquals(
            "hello dictated world",
            TextInsertion.insertAtSelection("hello  world", 6, 6, "dictated"),
        )
    }

    @Test
    fun insertAtSelection_replacesSelection() {
        assertEquals(
            "hello transcript",
            TextInsertion.insertAtSelection("hello draft", 6, 11, "transcript"),
        )
    }

    @Test
    fun insertAtSelection_handlesReversedSelection() {
        assertEquals(
            "hello transcript",
            TextInsertion.insertAtSelection("hello draft", 11, 6, "transcript"),
        )
    }

    @Test
    fun insertAtSelection_clampsOutOfRangeSelection() {
        assertEquals(
            "hello transcript",
            TextInsertion.insertAtSelection("hello", 99, 120, " transcript"),
        )
    }

    @Test
    fun insertAtSelection_returnsNullWhenEitherCursorBoundIsUnknown() {
        assertNull(TextInsertion.insertAtSelection("hello", -1, 2, "world"))
        assertNull(TextInsertion.insertAtSelection("hello", 2, -1, "world"))
    }

    @Test
    fun insertAtSelection_returnsNullWhenCursorUnknown() {
        assertNull(TextInsertion.insertAtSelection("hello", -1, -1, "world"))
    }
}

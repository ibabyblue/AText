package com.ibabyblue.atext

import com.ibabyblue.atext.canvas.*
import org.junit.Assert.*
import org.junit.Test

class DocumentTests {
    @Test
    fun emojiAndCombiningSequencesRevealOnce() {
        val clusters = listOf("A", "e\u0301", "👨‍👩‍👧‍👦", "🇨🇳", "👍🏽", "文")
        val ends = clusters.runningFold(0) { n, s -> n + s.length }.drop(1).toIntArray()
        assertArrayEquals(ends, graphemeEnds(clusters.joinToString("")))
        assertArrayEquals(intArrayOf(2, 3), graphemeEnds("a\u200db"))
    }

    @Test
    fun editingMovesUtf16AnchorsAndUndoBranches() {
        val image = CanvasImage("image", anchorOffset = 6)
        assertEquals(8, image.afterEdit(1, 0, "🎈".length).anchorOffset)
        assertEquals(3, image.afterEdit(2, 5, 1).anchorOffset)
        val initial = CanvasDocument("one", listOf(image))
        val edited = initial.copy(text = "two")
        val history = DocumentHistory(2)
        history.record(initial)
        assertEquals(initial, history.undo(edited))
        assertEquals(edited, history.redo(initial))
        history.undo(edited)
        history.record(initial)
        assertFalse(history.canRedo)
        history.record(edited)
        history.record(initial)
        history.undo(edited)
        history.undo(initial)
        assertFalse(history.canUndo)
    }
}

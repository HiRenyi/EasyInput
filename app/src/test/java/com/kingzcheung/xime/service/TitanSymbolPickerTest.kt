package com.kingzcheung.xime.service

import org.junit.Assert.*
import org.junit.Test

class TitanSymbolPickerTest {
    @Test fun opensWithFirstSymbolHighlightedAndPicksByDigitOrSpace() {
        var state = TitanSymbolPickerState().open(ascii = false)
        assertTrue(state.active)
        assertEquals(0, state.page)
        assertEquals(0, state.highlightIndex)
        assertEquals("，", state.highlightedSymbol)
        assertFalse(state.hasPrevPage)
        assertTrue(state.hasNextPage)

        // Default Space/Enter picks the 1st symbol and closes.
        val (first, afterFirst) = state.pickHighlighted()
        assertEquals("，", first)
        assertFalse(afterFirst.active)

        // Digit 4 picks the 4th symbol ("！") and closes.
        val (fourth, afterFourth) = state.pickDigit(4)
        assertEquals("！", fourth)
        assertFalse(afterFourth.active)

        // Out-of-range digit is ignored cleanly.
        val (none, same) = state.pickDigit(0)
        assertNull(none)
        assertTrue(same.active)
    }

    @Test fun pagesDownAndUpResetHighlightToFirstAndRespectAsciiMode() {
        var state = TitanSymbolPickerState().open(ascii = false)
        state = state.pageBy(1)
        assertEquals(1, state.page)
        assertEquals(0, state.highlightIndex)
        assertEquals("（", state.highlightedSymbol)
        assertTrue(state.hasPrevPage)

        // Moving highlight right crosses into next page at index 0.
        repeat(8) { state = state.moveHighlight(1) }
        assertEquals(1, state.page)
        assertEquals(8, state.highlightIndex)
        state = state.moveHighlight(1)
        assertEquals(2, state.page)
        assertEquals(0, state.highlightIndex)

        // Moving left crosses back to end of previous page.
        state = state.moveHighlight(-1)
        assertEquals(1, state.page)
        assertEquals(8, state.highlightIndex)

        // English/ASCII mode starts with ASCII punctuation.
        val ascii = TitanSymbolPickerState().open(ascii = true)
        assertEquals(",", ascii.highlightedSymbol)
        assertEquals("?", ascii.pickDigit(3).first)
    }

    @Test fun wrapPagingSupportsTabForwardAndBackward() {
        var state = TitanSymbolPickerState().open(ascii = false)
        // Shift+Tab from page 0 wraps to last page.
        state = state.pageBy(-1, wrap = true)
        assertEquals(state.pageCount - 1, state.page)
        assertEquals(0, state.highlightIndex)

        // Tab from last page wraps back to page 0.
        state = state.pageBy(1, wrap = true)
        assertEquals(0, state.page)
        assertEquals(0, state.highlightIndex)
    }
}

package com.kingzcheung.xime.service

import com.kingzcheung.xime.settings.HardwareKeyboardPreferences
import org.junit.Assert.*
import org.junit.Test

class TitanSymbolPickerTest {
    @Test fun titanNumberRowEndsWithHalfWidthSlash() {
        assertEquals(
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", ".", "/"),
            HardwareKeyboardPreferences.titanKeys,
        )
    }

    @Test fun opensInMixedModeWithFavoriteAsciiSymbolsFirstAndPicksByDigitOrSpace() {
        val state = TitanSymbolPickerState().open(ascii = false)
        assertTrue(state.active)
        assertEquals(TitanSymbolMode.MIXED, state.mode)
        assertEquals("混", state.mode.badge)
        assertEquals(0, state.page)
        assertEquals(0, state.highlightIndex)
        // Kevin's exact Page 1 order: 1:， 2:。 3:- 4:~ 5:/ 6:\ 7:* 8:> 9:！
        assertEquals(listOf("，", "。", "-", "~", "/", "\\", "*", ">", "！"), state.pageItems)
        assertEquals("，", state.highlightedSymbol)
        assertFalse(state.hasPrevPage)
        assertTrue(state.hasNextPage)

        // Default Space/Enter picks the 1st symbol ("，") and closes.
        val (first, afterFirst) = state.pickHighlighted()
        assertEquals("，", first)
        assertFalse(afterFirst.active)

        // Digit 5 picks "/" and closes; digit 6 picks "\\" and closes; digit 9 picks "！".
        assertEquals("/", state.pickDigit(5).first)
        assertEquals("\\", state.pickDigit(6).first)
        assertEquals("！", state.pickDigit(9).first)

        // Out-of-range digit is ignored cleanly.
        val (none, same) = state.pickDigit(0)
        assertNull(none)
        assertTrue(same.active)
    }

    @Test fun shiftCyclesMixedAsciiAndChineseModes() {
        var state = TitanSymbolPickerState().open(ascii = false)
        assertEquals(TitanSymbolMode.MIXED, state.mode)
        assertEquals("，", state.highlightedSymbol)

        // Shift 1 -> ASCII (all half-width, starting with - ~ / \ * > _ | #)
        state = state.pageBy(1).cycleMode()
        assertEquals(TitanSymbolMode.ASCII, state.mode)
        assertEquals("英", state.mode.badge)
        assertEquals(0, state.page)
        assertEquals(0, state.highlightIndex)
        assertEquals(listOf("-", "~", "/", "\\", "*", ">", "_", "|", "#"), state.pageItems)

        // Shift 2 -> CHINESE (full-width Chinese punctuation)
        state = state.cycleMode()
        assertEquals(TitanSymbolMode.CHINESE, state.mode)
        assertEquals("中", state.mode.badge)
        assertEquals(listOf("，", "。", "？", "！", "、", "：", "；", "“", "”"), state.pageItems)

        // Shift 3 -> back to MIXED
        state = state.cycleMode()
        assertEquals(TitanSymbolMode.MIXED, state.mode)
    }

    @Test fun usageCountsPromoteFrequentlyUsedSymbolsToFrontAndSerializeCleanly() {
        val counts = mapOf("|" to 5, "$" to 3, "「" to 4)
        val roundTrip = TitanSymbolUsageStore.parse(TitanSymbolUsageStore.serialize(counts))
        assertEquals(counts, roundTrip)

        // In MIXED mode: "|" (5), "「" (4), "$" (3) bubble to slots 1, 2, 3; untouched defaults keep order after.
        val mixed = TitanSymbolPickerState().open(ascii = false, usageCounts = counts)
        assertEquals(listOf("|", "「", "$", "，", "。", "-", "~", "/", "\\"), mixed.pageItems)

        // In ASCII mode: only ASCII symbols appear ("|" then "$"), Chinese "「" stays out.
        val ascii = mixed.cycleMode(counts)
        assertEquals(listOf("|", "$", "-", "~", "/", "\\", "*", ">", "_"), ascii.pageItems)

        // In CHINESE mode: "「" (4) bubbles to slot 1, ASCII symbols stay out.
        val zh = ascii.cycleMode(counts)
        assertEquals("「", zh.pageItems.first())
        assertFalse("|" in zh.pageItems)
    }

    @Test fun pagesDownAndUpAndWrapWithTab() {
        var state = TitanSymbolPickerState().open(ascii = false)
        state = state.pageBy(1)
        assertEquals(1, state.page)
        assertEquals(0, state.highlightIndex)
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

        // Shift+Tab from page 0 wraps to last page, Tab from last wraps to page 0.
        state = TitanSymbolPickerState().open(ascii = false).pageBy(-1, wrap = true)
        assertEquals(state.pageCount - 1, state.page)
        state = state.pageBy(1, wrap = true)
        assertEquals(0, state.page)
    }
}

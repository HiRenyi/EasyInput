package com.kingzcheung.xime.service

import android.view.KeyEvent.*
import com.kingzcheung.xime.settings.HardwareKeyboardOptions
import com.kingzcheung.xime.settings.InputModes
import com.kingzcheung.xime.settings.VoiceShortcut
import org.junit.Assert.*
import org.junit.Test

class TitanKeyboardTest {
    private val titan = HardwareKeyboardOptions(titanDevice = true, titanRow = true)
    private val english = InputUIState(isCompact = true, hardwareOptions = titan, isAsciiMode = true)
    private val shortcuts = HardwareLanguageShortcuts()

    @Test fun englishDeliversExactlyTheTypedKeys() {
        val keys = listOf("i", "space", "I", "m", "e", "space", "space", "3", ".", "1", "4", "/", "?", "@", "'")
        assertEquals("i Ime  3.14/?@'", keys.joinToString("") { english.titanLiteral(it, true)!! })
        assertTrue(english.titanEnglishBar)
        assertEquals("A", english.titanLiteral(keyCodeToKey(KEYCODE_A, true)!!, true))
        assertEquals(".", english.titanLiteral(keyCodeToKey(KEYCODE_PERIOD, false)!!, true))
        assertEquals("a", english.copy(isAsciiMode = false, currentSchemaId = InputModes.ENGLISH_WORDS)
            .titanLiteral("a", true))
    }

    @Test fun leavesChineseSoftInputAndNavigationAlone() {
        assertNull(english.copy(isAsciiMode = false, currentSchemaId = "rime_ice").titanLiteral("a", true))
        assertNull(english.copy(hardwareOptions = HardwareKeyboardOptions()).titanLiteral("a", true))
        assertNull(english.titanLiteral("a", false))
        assertFalse(english.copy(isCompact = false).titanEnglishBar)
        for (key in listOf("ime_switch", "delete", "enter", "hardware_candidate_left", "\t"))
            assertNull(english.titanLiteral(key, true))
    }

    private fun press(code: Int, scan: Int, repeat: Int = 0, options: HardwareKeyboardOptions = titan) =
        shortcuts.down(code, 10, repeat, false, false, false, false, options, titanScan = scan)

    @Test fun sideKeyTogglesOnlyOnceUntilReleased() {
        assertEquals(HardwareToolShortcut.MICROPHONE, press(KEYCODE_UNKNOWN, 250).tool)
        assertEquals(HardwareShortcutResult(consume = true), press(KEYCODE_UNKNOWN, 250, 1))
        assertTrue(shortcuts.up(KEYCODE_UNKNOWN, 20, false, titan).consume)
        assertEquals(HardwareToolShortcut.MICROPHONE, press(KEYCODE_UNKNOWN, 250).tool)
    }

    @Test fun leavesCtrlAndUnrelatedKeyCodesAloneWhileRestoringSymAndFnSymbols() {
        assertFalse(press(KEYCODE_CTRL_LEFT, 253).consume)
        assertFalse(press(KEYCODE_CTRL_RIGHT, 250).consume)
        assertEquals(HardwareToolShortcut.SYMBOL, press(KEYCODE_SYM, 253).tool)
        assertTrue(shortcuts.up(KEYCODE_SYM, 20, false, titan).consume)
        assertEquals(HardwareToolShortcut.SYMBOL, press(KEYCODE_SYM, 0).tool)
        assertTrue(shortcuts.up(KEYCODE_SYM, 20, false, titan).consume)
        assertFalse(press(250, 0).consume)
        assertFalse(press(KEYCODE_UNKNOWN, 249).consume)
        assertFalse(press(KEYCODE_UNKNOWN, 250, options = HardwareKeyboardOptions()).consume)
        assertEquals(HardwareToolShortcut.SYMBOL,
            press(KEYCODE_SYM, 253, options = titan.copy(voiceShortcut = VoiceShortcut(KEYCODE_SYM, 0))).tool)
        assertTrue(shortcuts.up(KEYCODE_SYM, 20, false, titan).consume)

        // Tap Fn (KEYCODE_FUNCTION or Titan FUNC3 scan 251) alone opens symbols; holding Fn+C does not.
        shortcuts.reset()
        assertFalse(press(KEYCODE_FUNCTION, 251).consume)
        assertEquals(HardwareToolShortcut.SYMBOL, shortcuts.up(KEYCODE_FUNCTION, 80, false, titan).tool)
        assertFalse(press(KEYCODE_UNKNOWN, VoiceShortcut.TITAN_FN_SCAN).consume)
        assertEquals(HardwareToolShortcut.SYMBOL, shortcuts.up(KEYCODE_UNKNOWN, 80, false, titan).tool)

        assertFalse(press(KEYCODE_FUNCTION, 251).consume)
        assertFalse(press(KEYCODE_C, 46).consume)
        assertFalse(shortcuts.up(KEYCODE_C, 40, false, titan).consume)
        assertNull(shortcuts.up(KEYCODE_FUNCTION, 80, false, titan).tool)
    }

    @Test fun canLearnOtherSideKeyAndKeepExplicitChords() {
        for (binding in listOf(VoiceShortcut.FUNC1, VoiceShortcut.FUNC2))
            assertEquals(binding, VoiceShortcut.decode(binding.encode()))
        assertNull(VoiceShortcut.decode("-250/1"))
        val custom = titan.copy(voiceShortcut = VoiceShortcut.FUNC1)
        assertFalse(press(KEYCODE_UNKNOWN, 250, options = custom).consume)
        assertEquals(HardwareToolShortcut.MICROPHONE, press(KEYCODE_UNKNOWN, 249, options = custom).tool)
        val chord = titan.copy(voiceShortcut = VoiceShortcut(KEYCODE_J, 1))
        assertEquals(HardwareToolShortcut.MICROPHONE, shortcuts.down(KEYCODE_J, 1, 0, true, false, false, false, chord).tool)
    }
}

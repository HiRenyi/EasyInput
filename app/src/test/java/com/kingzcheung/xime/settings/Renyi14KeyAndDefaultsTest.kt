package com.kingzcheung.xime.settings

import com.kingzcheung.xime.ui.keyboard.KeyboardInputPreferences
import com.kingzcheung.xime.ui.keyboard.letterLabelsUppercase
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class Renyi14KeyAndDefaultsTest {
    @Test fun fourteenKeyDoublePinyinBaseAndZnabcIncludeEnglishAndMixedTranslators() {
        val baseFile = File("src/main/assets/rime_chinese/double_pinyin_flypy_14jian.schema.yaml")
        assertTrue("base schema missing: ${baseFile.absolutePath}", baseFile.isFile)
        val base = baseFile.readText()
        assertTrue(base.contains("- cyime_k14_english"))
        assertTrue(base.contains("- t9_english_translator@k14_english"))
        assertTrue(base.contains("- cyime_mixed_input"))
        assertTrue(base.contains("- cyime_mixed_order"))
        assertTrue(base.contains("k14_english:\n  dictionary: cyime_k14_english"))

        val znabc = DoublePinyinScheme.ALL_BUILTINS.first { it.id == DoublePinyinScheme.ZNABC_ID }
        val k14 = znabc.k14Schema(base)
        assertTrue(k14.contains("schema_id: ${DoublePinyinScheme.k14Id(DoublePinyinScheme.ZNABC_ID)}"))
        assertTrue(k14.contains("- cyime_k14_english"))
        assertTrue(k14.contains("- t9_english_translator@k14_english"))
        assertTrue(k14.contains("- cyime_mixed_input"))
        assertTrue(k14.contains("- cyime_mixed_order"))
        assertTrue(k14.contains("k14_english:\n  dictionary: cyime_k14_english"))
    }

    @Test fun fourteenKeyLabelsUppercaseWhenPreferenceEnabled() {
        val profile = InputProfiles.describe("double_pinyin_abc_14jian")
        val prefs = KeyboardInputPreferences(uppercaseKeyLabels = true)
        assertTrue(letterLabelsUppercase(prefs, ascii = false, profile = profile))
        assertTrue(letterLabelsUppercase(prefs, ascii = true, profile = profile))
        assertEquals("QW", keyLabelWithCase("qw", isShifted = true))
        assertEquals("ER", keyLabelWithCase("er", isShifted = true))
        assertEquals("L", keyLabelWithCase("l", isShifted = true))
        assertEquals("M", keyLabelWithCase("m", isShifted = true))
        assertEquals(";", keyLabelWithCase(";", isShifted = true))
    }
}

package com.kingzcheung.xime.settings

import com.kingzcheung.xime.ui.keyboard.*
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
        assertTrue(base.contains("exact_quality: 2.5"))
        assertTrue(base.contains("completion_quality: 2.4"))
        assertTrue(base.contains("completion_min_keys: 5"))
        assertTrue(base.contains("common_short_quality: 2.3"))

        val znabc = DoublePinyinScheme.ALL_BUILTINS.first { it.id == DoublePinyinScheme.ZNABC_ID }
        val k14 = znabc.k14Schema(base)
        assertTrue(k14.contains("schema_id: ${DoublePinyinScheme.k14Id(DoublePinyinScheme.ZNABC_ID)}"))
        assertTrue(k14.contains("- cyime_k14_english"))
        assertTrue(k14.contains("- t9_english_translator@k14_english"))
        assertTrue(k14.contains("- cyime_mixed_input"))
        assertTrue(k14.contains("- cyime_mixed_order"))
        assertTrue(k14.contains("k14_english:\n  dictionary: cyime_k14_english"))
        assertTrue(k14.contains("completion_quality: 2.4"))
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

    @Test fun strokeAssistRestoreOverridesConflictingMergedLetterSwipe() {
        val broken = KeyboardInputPreferences().withKeySlide(SlideKeyboard.MERGED, KeySlide.KEY_LETTERS)
        assertTrue(KeySlide.KEY_LETTERS in broken.keySlides[SlideKeyboard.MERGED])
        assertFalse(KeySlide.STROKE in broken.keySlides[SlideKeyboard.MERGED])

        val restored = RenyiInputDefaults.gestures(broken)
        assertTrue(KeySlide.STROKE in restored.keySlides[SlideKeyboard.MERGED])
        assertFalse(KeySlide.KEY_LETTERS in restored.keySlides[SlideKeyboard.MERGED])
        assertTrue(KeySlide.STROKE in restored.keySlides[SlideKeyboard.CHINESE_LETTERS])
    }

    @Test fun defaultDarkModeFollowsSystem() {
        assertEquals(2, SettingsPreferences.defaultDarkMode)
    }

    @Test fun mergedEnglishSpellSessionSpellsLinuxCommandsAndAutoAdvancesSingles() {
        // TmUZ -> t, (auto m), u, x -> tmux
        var s = MergedEnglishSpellSession.fromRawInput("TmUZ")
        assertEquals(listOf('t', 'y'), s.currentChoices())
        assertEquals("", s.resolved)
        s = s.pickLetter('t')
        // 'm' auto-advanced!
        assertEquals("tm", s.resolved)
        assertEquals(listOf('u', 'i'), s.currentChoices())
        s = s.pickLetter('u')
        assertEquals("tmu", s.resolved)
        assertEquals(listOf('z', 'x'), s.currentChoices())
        s = s.pickLetter('x')
        assertTrue(s.isComplete)
        assertEquals("tmux", s.resolved)
        assertEquals(listOf("tmux", "Tmux", "TMUX"), s.commitCandidates())

        // Backspace rewinds merged key 'zx' so user can re-pick 'z'
        val rewound = s.backspace()!!
        assertFalse(rewound.isComplete)
        assertEquals("tmu", rewound.resolved)
        assertEquals(listOf('z', 'x'), rewound.currentChoices())

        // Append extra key 'as' after completing tmux -> tmuxs
        val extended = s.appendKey("as")!!
        assertFalse(extended.isComplete)
        assertEquals(listOf('a', 's'), extended.currentChoices())
        // Backspace removes newly appended unresolved key
        val backToTmux = extended.backspace()!!
        assertTrue(backToTmux.isComplete)
        assertEquals("tmux", backToTmux.resolved)

        // Toggle Aa for CamelCase (e.g. WireGuard)
        var wg = MergedEnglishSpellSession.fromRawInput("QU").toggleUppercase()
        assertEquals(listOf('Q', 'W'), wg.currentChoices())
        wg = wg.pickLetter('W')
        assertEquals(listOf('u', 'i'), wg.currentChoices())
        wg = wg.pickLetter('i')
        assertEquals("Wi", wg.resolved)
    }

    @Test fun explicitEnglishMemoryStoresShortLinuxCommands() {
        val dir = java.nio.file.Files.createTempDirectory("renyi-en-mem").toFile()
        try {
            assertTrue(EnglishWordMemory.rememberExplicitWord(dir, "wg"))
            assertTrue(EnglishWordMemory.rememberExplicitWord(dir, "tmux"))
            assertTrue(EnglishWordMemory.rememberExplicitWord(dir, "rsync"))
            // Duplicate same-case returns false
            assertFalse(EnglishWordMemory.rememberExplicitWord(dir, "rsync"))
            // Re-casing updates in place
            assertTrue(EnglishWordMemory.rememberExplicitWord(dir, "TMUX"))
            val lines = File(dir, EnglishWordMemory.FILE_NAME).readLines()
            assertEquals(listOf("wg", "rsync", "TMUX"), lines)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun englishSuggestionIndexMatchesResolvedPrefixAndRemaining14Keys() {
        val user = listOf(
            MergedEnglishSuggestionIndex.WordEntry("renyi", "renyi", 200001),
            MergedEnglishSuggestionIndex.WordEntry("rsync", "rsync", 200002),
            MergedEnglishSuggestionIndex.WordEntry("tmux", "tmux", 200003),
        )
        val dict = listOf(
            MergedEnglishSuggestionIndex.WordEntry("WireGuard", "wireguard", 100000),
            MergedEnglishSuggestionIndex.WordEntry("tennis", "tennis", 7065),
            MergedEnglishSuggestionIndex.WordEntry("render", "render", 5000),
            MergedEnglishSuggestionIndex.WordEntry("rental", "rental", 4800),
            MergedEnglishSuggestionIndex.WordEntry("rebuilt", "rebuilt", 4200),
        )

        // EEBTU (renyi): even at step 0 before picking letters, learned "renyi" surfaces first!
        val eebtu = MergedEnglishSpellSession.fromRawInput("EEBTU")
        assertEquals(listOf("renyi"), MergedEnglishSuggestionIndex.suggestFrom(eebtu, user, dict))

        // After picking 'r', 'e', 'n', 'y', 'i' -> complete "renyi"
        val done = eebtu.pickLetter('r').pickLetter('e').pickLetter('n').pickLetter('y').pickLetter('i')
        assertTrue(done.isComplete)
        assertEquals("renyi", done.resolved)
        assertEquals(listOf("renyi", "Renyi", "RENYI"), done.commitCandidates())

        // QUEEG (wireg): step 0 suggests WireGuard; picking 'w' still suggests WireGuard
        val queeg = MergedEnglishSpellSession.fromRawInput("QUEEG")
        assertEquals(listOf("WireGuard"), MergedEnglishSuggestionIndex.suggestFrom(queeg, user, dict))
        assertEquals(listOf("WireGuard"), MergedEnglishSuggestionIndex.suggestFrom(queeg.pickLetter('w'), user, dict))

        // TEBBU (tenni): picking 't' still suggests tennis
        val tebbu = MergedEnglishSpellSession.fromRawInput("TEBBU").pickLetter('t')
        assertEquals(listOf("tennis"), MergedEnglishSuggestionIndex.suggestFrom(tebbu, user, dict))

        // Custom merged 14-key+semicolon layout sends lowercase merged keys ("eebtu" -> renyi, "tmuz" -> tmux)
        val customGroups = listOf("qw", "er", "ty", "ui", "op", "as", "df", "gh", "jk", "zx", "cv", "bn")
        var custom = MergedEnglishSpellSession.fromRawInput("eebtu", customGroups, lowercaseMerged = true)
        assertEquals(listOf('e', 'r'), custom.currentChoices())
        custom = custom.pickLetter('r')
        assertEquals(listOf('e', 'r'), custom.currentChoices())
        custom = custom.pickLetter('e')
        assertEquals(listOf('b', 'n'), custom.currentChoices())
        custom = custom.pickLetter('n')
        assertEquals(listOf('t', 'y'), custom.currentChoices())
        custom = custom.pickLetter('y')
        assertEquals(listOf('u', 'i'), custom.currentChoices())
        custom = custom.pickLetter('i')
        assertTrue(custom.isComplete)
        assertEquals("renyi", custom.resolved)

        // Custom layout tapping lowercase "e" in EN mode appends merged group "er"
        val appended = custom.appendKey("e")!!
        assertEquals(listOf('e', 'r'), appended.currentChoices())
    }

    @Test fun merged14SwipeSymbolsPreserveExactHalfWidthOrderInChineseMode() {
        val keys = FourteenKeySymbols.keys
        assertEquals(
            listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "\"", "@", "#", "%"),
            keys.map { MergedKeySymbols.up(keys).getValue(it) },
        )
        assertEquals(
            listOf("，", "。", "-", "~", "/", "\\", "*", ">", "！", "？", "_", "【", "】", "……"),
            keys.map { MergedKeySymbols.down(keys).getValue(it) },
        )
        // Verify half-width ASCII symbols stay strictly half-width on Chinese screen keyboard.
        for (sym in listOf("-", "~", "/", "\\", "*", ">", "\"", "@", "#", "%", "_", ":", "|")) {
            assertEquals(
                sym,
                com.kingzcheung.xime.service.keyboardLiteralWidth(
                    text = sym,
                    full = true,
                    japanese = false,
                    chineseKeyboard = true,
                ),
            )
        }

        // Custom 14-key + semicolon layout: ';' gets ':' up and '|' down without shifting any letter key.
        val layoutWithSemi = CustomKeyboardLayout(
            id = "custom_14_semi_test",
            name = "14键加分号",
            rows = listOf(
                listOf("qw", "er", "ty", "ui", "op"),
                listOf("as", "df", "gh", "jk", "l", ";"),
                listOf("zx", "cv", "bn", "m"),
            ),
        )
        val keysWithSemi = CustomLayoutSymbols.keys(layoutWithSemi)
        assertTrue(";" in keysWithSemi)
        assertEquals(":", MergedKeySymbols.up(keysWithSemi).getValue(";"))
        assertEquals("|", MergedKeySymbols.down(keysWithSemi).getValue(";"))
        // Letter keys after ';' (zx/cv/bn/m) keep exact same symbols without shifting!
        assertEquals("\"", MergedKeySymbols.up(keysWithSemi).getValue("zx"))
        assertEquals("_", MergedKeySymbols.down(keysWithSemi).getValue("zx"))
        assertEquals("……", MergedKeySymbols.down(keysWithSemi).getValue("m"))
        // User override on ';' works cleanly.
        val edited = MergedKeySymbols.apply(keysWithSemi, ";", null, mapOf("up.;" to "：", "down.;" to "&"))!!
        assertEquals("：", edited.swipeUp!!.value)
        assertEquals("&", edited.swipeDown!!.value)
    }

    @Test fun voiceSignalLightMapsLiveFinishAndErrorWithoutBlockingCandidates() {
        // Idle -> no dot
        assertEquals(
            null,
            com.kingzcheung.xime.ui.keyboard.resolveVoiceSignalLight(
                voiceNotice = null,
                state = com.kingzcheung.xime.speech.RecognitionState.IDLE,
                inVoiceMode = false,
                indicatorLabel = "准备中",
            ),
        )
        // Listening & connecting -> Yellow; live Volcengine stream -> Green
        assertEquals(
            com.kingzcheung.xime.ui.keyboard.VoiceSignalLight.YELLOW,
            com.kingzcheung.xime.ui.keyboard.resolveVoiceSignalLight(
                voiceNotice = null,
                state = com.kingzcheung.xime.speech.RecognitionState.LISTENING,
                inVoiceMode = true,
                indicatorLabel = "火山连接中",
            ),
        )
        assertEquals(
            com.kingzcheung.xime.ui.keyboard.VoiceSignalLight.GREEN,
            com.kingzcheung.xime.ui.keyboard.resolveVoiceSignalLight(
                voiceNotice = null,
                state = com.kingzcheung.xime.speech.RecognitionState.LISTENING,
                inVoiceMode = true,
                indicatorLabel = "火山实时",
            ),
        )
        // Finished notices: final -> Green, preview/fallback -> Yellow, error -> Red
        assertEquals(
            com.kingzcheung.xime.ui.keyboard.VoiceSignalLight.GREEN,
            com.kingzcheung.xime.ui.keyboard.resolveVoiceSignalLight(
                voiceNotice = com.kingzcheung.xime.speech.VoiceSource.VOLC_FINAL.title,
                state = com.kingzcheung.xime.speech.RecognitionState.IDLE,
                inVoiceMode = false,
            ),
        )
        assertEquals(
            com.kingzcheung.xime.ui.keyboard.VoiceSignalLight.YELLOW,
            com.kingzcheung.xime.ui.keyboard.resolveVoiceSignalLight(
                voiceNotice = com.kingzcheung.xime.speech.VoiceSource.VOLC_PREVIEW.title,
                state = com.kingzcheung.xime.speech.RecognitionState.IDLE,
                inVoiceMode = false,
            ),
        )
        assertEquals(
            com.kingzcheung.xime.ui.keyboard.VoiceSignalLight.RED,
            com.kingzcheung.xime.ui.keyboard.resolveVoiceSignalLight(
                voiceNotice = "请允许麦克风权限",
                state = com.kingzcheung.xime.speech.RecognitionState.IDLE,
                inVoiceMode = false,
            ),
        )
        assertEquals(
            com.kingzcheung.xime.ui.keyboard.VoiceSignalLight.RED,
            com.kingzcheung.xime.ui.keyboard.resolveVoiceSignalLight(
                voiceNotice = null,
                state = com.kingzcheung.xime.speech.RecognitionState.ERROR,
                inVoiceMode = true,
            ),
        )
    }

    @Test fun titanInlineRawCodeGroupsEveryTwoLettersWithApostrophe() {
        assertEquals("", com.kingzcheung.xime.service.formatTitanInlineRawCode("", "", true))
        assertEquals("n", com.kingzcheung.xime.service.formatTitanInlineRawCode("n", "n", true))
        assertEquals("ni", com.kingzcheung.xime.service.formatTitanInlineRawCode("ni", "ni", true))
        assertEquals("ni'h", com.kingzcheung.xime.service.formatTitanInlineRawCode("nih", "ni h", true))
        assertEquals("ni'hc", com.kingzcheung.xime.service.formatTitanInlineRawCode("nihc", "ni hao", true))
        assertEquals("ni'hc'u", com.kingzcheung.xime.service.formatTitanInlineRawCode("nihcu", "ni hao u", true))
        assertEquals("ni'hc'ui'jp", com.kingzcheung.xime.service.formatTitanInlineRawCode("nihcuijp", "ni hao shi jie", true))
        // Preserves manual apostrophe boundaries cleanly without double quotes
        assertEquals("ni'hc", com.kingzcheung.xime.service.formatTitanInlineRawCode("ni'hc", "ni'hao", true))
        assertEquals("ni'", com.kingzcheung.xime.service.formatTitanInlineRawCode("ni'", "ni'", true))
        assertEquals("a'bc'de", com.kingzcheung.xime.service.formatTitanInlineRawCode("a'bcde", "a'bcde", true))
        // Partial confirmation in long sentence keeps confirmed Chinese prefix + paired raw remaining keys
        assertEquals("你好ui'jp", com.kingzcheung.xime.service.formatTitanInlineRawCode("nihcuijp", "你好shi jie", true))
        assertEquals("你好ui'j", com.kingzcheung.xime.service.formatTitanInlineRawCode("nihcuij", "你好shi j", true))
    }

    @Test fun personalDictCorrectorRecoversDroppedSwappedAndExtraKeyOn14KeyDoublePinyin() {
        val merged14 = listOf("qw", "er", "ty", "ui", "op", "as", "df", "gh", "jk", "l", "zx", "cv", "bn", "m")
        // 智能 ABC 双拼: 金(jc) 发(fa) 奖(jt) -> jcfajt -> merged reps: jcdajt
        val abc = com.kingzcheung.xime.service.PersonalDictCorrector.resolveScheme("${DoublePinyinScheme.ZNABC_ID}_14jian")!!
        assertEquals(DoublePinyinScheme.ZNABC, com.kingzcheung.xime.service.PersonalDictCorrector.resolveScheme("double_pinyin_abc"))
        val entries = listOf(
            com.kingzcheung.xime.service.PersonalDictCorrector.RawEntry("jin fa jiang", "金发奖", 12),
            com.kingzcheung.xime.service.PersonalDictCorrector.RawEntry("ni hao shi jie", "你好世界", 20),
            com.kingzcheung.xime.service.PersonalDictCorrector.RawEntry("ren yi", "任易", 35),
        )
        val (repMap, byLen) = com.kingzcheung.xime.service.PersonalDictCorrector.buildIndex(entries, abc, merged14)
        // Missing 'a' in jcfajt -> jcfjt (5 keys)
        val missingA = com.kingzcheung.xime.service.PersonalDictCorrector.lookup(
            com.kingzcheung.xime.service.PersonalDictCorrector.normalizeInput("jcfjt", repMap),
            byLen,
            emptySet(),
        )
        assertEquals(listOf("金发奖"), missingA.map { it.text })
        assertEquals("纠错", missingA.first().comment)

        // Swapped adjacent keys: jcafjt -> 金发奖
        val swapped = com.kingzcheung.xime.service.PersonalDictCorrector.lookup(
            com.kingzcheung.xime.service.PersonalDictCorrector.normalizeInput("jcafjt", repMap),
            byLen,
            emptySet(),
        )
        assertEquals(listOf("金发奖"), swapped.map { it.text })

        // Extra accidental double-tap: jcfaajt -> 金发奖
        val extra = com.kingzcheung.xime.service.PersonalDictCorrector.lookup(
            com.kingzcheung.xime.service.PersonalDictCorrector.normalizeInput("jcfaajt", repMap),
            byLen,
            emptySet(),
        )
        assertEquals(listOf("金发奖"), extra.map { it.text })

        // High-frequency 2-char personal word with 1 missing key (3 keys typed: flypy ren=rf, yi=yi -> rfyi, missing 'y' -> rfi)
        val flypy = DoublePinyinSchemes.find("double_pinyin_flypy")!!
        val (repFlypy, byLenFlypy) = com.kingzcheung.xime.service.PersonalDictCorrector.buildIndex(entries, flypy, merged14)
        val missingInRenyi = com.kingzcheung.xime.service.PersonalDictCorrector.lookup(
            com.kingzcheung.xime.service.PersonalDictCorrector.normalizeInput("rfi", repFlypy),
            byLenFlypy,
            emptySet(),
        )
        assertEquals(listOf("任易"), missingInRenyi.map { it.text })
    }
}

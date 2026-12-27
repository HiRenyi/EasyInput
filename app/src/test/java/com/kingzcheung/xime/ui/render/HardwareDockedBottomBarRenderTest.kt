package com.kingzcheung.xime.ui.render

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.Alignment
import com.kingzcheung.xime.ui.keyboard.HardwareKeyboardCandidateBar
import com.kingzcheung.xime.service.titanDockTopPx
import com.kingzcheung.xime.settings.HardwareCandidateMode
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kingzcheung.xime.settings.FrostedGlassConfig
import com.kingzcheung.xime.ui.keyboard.CandidateBarVisuals
import com.kingzcheung.xime.ui.keyboard.HardwareCandidateGrid
import com.kingzcheung.xime.ui.keyboard.HardwareCandidateRow
import com.kingzcheung.xime.ui.keyboard.HardwareKeyboardToolbar
import com.kingzcheung.xime.ui.keyboard.HardwareToolbarPosition
import com.kingzcheung.xime.ui.keyboard.KeyboardInputPreferences
import com.kingzcheung.xime.ui.keyboard.LocalKeyboardInputPreferences
import com.kingzcheung.xime.ui.keyboard.packHardwareGridRows
import com.kingzcheung.xime.ui.theme.KeyboardThemes
import com.kingzcheung.xime.ui.theme.LocalKeyboardPalette
import com.kingzcheung.xime.ui.theme.keyboardBackground
import com.kingzcheung.xime.ui.theme.resolveKeyboardPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 12-10 手机竖屏（384dp 窄宽）物理键盘固定到底部回归测试：
 * 1. 长句拼音 `ce shi ce shi ce shi` 在顶行全宽显示，不再切走候选栏 35% 宽度；
 * 2. 首项为长整句 `测失策失策失策是` 时，支持手指横向滑动点选第 2..N 候选，且支持点「⌄」展开自适应多行网格点选任意候选；
 * 3. 打字中「展开屏幕键盘」按钮始终保留可见并可一键点按。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w384dp-h820dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HardwareDockedBottomBarRenderTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun titanSideScanRecognizesBuiltinFuncAndFnKeysWithoutHijackingSym() {
        val binding = com.kingzcheung.xime.settings.VoiceShortcut
        fun scan(code: Int, hardware: Int, titan: Boolean = true) = binding.titanScan(
            android.view.KeyEvent(0L, 1L, android.view.KeyEvent.ACTION_DOWN, code, 0, 0, -1, hardware), titan)
        val sym = android.view.KeyEvent.KEYCODE_SYM
        val ctrl = android.view.KeyEvent.KEYCODE_CTRL_LEFT
        assertTrue(binding.FUNC2.matches(sym, false, false, false, false, scan(sym, 250)))
        assertFalse(binding.FUNC2.matches(sym, false, false, false, false, scan(sym, 0)))
        assertFalse(binding.FUNC2.matches(sym, false, false, false, false, scan(sym, 253)))
        assertFalse(binding.FUNC2.matches(ctrl, false, false, false, false, scan(ctrl, 253)))
        assertFalse(binding.FUNC2.matches(sym, false, false, false, false, scan(sym, 250, false)))
        assertEquals(binding.TITAN_FN_SCAN, scan(android.view.KeyEvent.KEYCODE_FUNCTION, 251))
        assertEquals("下侧键（Func2）", binding.FUNC2.label())
    }

    @Test fun titanVoiceNoticeDismissesWithoutStartingAnotherRecording() {
        KeyboardThemes.initFromConfig(ApplicationProvider.getApplicationContext<Context>())
        val palette = resolveKeyboardPalette("pure_black", true)
        var live by mutableStateOf(true)
        var whisper by mutableStateOf(false)
        var label by mutableStateOf<String?>("正在听写 · 点此结束")
        var stops = 0
        rule.setContent {
            Box(Modifier.width(384.dp).height(160.dp)) {
                CompositionLocalProvider(LocalKeyboardPalette provides palette,
                    LocalKeyboardInputPreferences provides KeyboardInputPreferences()) {
                    HardwareKeyboardToolbar(
                        onShowKeyboard = {}, onEmoji = {}, onClipboard = {}, onSwitchLanguage = {},
                        backgroundColor = palette.background, contentColor = palette.candidateText,
                        onBoundsChanged = {}, position = HardwareToolbarPosition(0.5f, 1f),
                        onPositionChange = {}, positionLocked = true, titanRow = true,
                        customSymbols = com.kingzcheung.xime.settings.HardwareKeyboardPreferences.titanKeys,
                        voiceActive = live, titanVoiceMessage = label, dismissVoiceMessage = { label = null },
                        titanWhisperBoost = whisper, onToggleTitanWhisper = {
                            whisper = !whisper
                            label = if (whisper) "气声听写中 · 点此结束" else "正在听写 · 点此结束"
                        },
                        onVoice = { stops++; live = false; label = "请允许麦克风权限" })
                }
            }
        }
        rule.onNodeWithTag("titan-whisper-toggle").assertIsDisplayed().performClick()
        rule.onNodeWithTag("titan-voice-stop").assertTextEquals("气声听写中 · 点此结束").performClick()
        rule.onNodeWithTag("titan-voice-notice").assertTextEquals("请允许麦克风权限").performClick()
        rule.onNodeWithTag("titan-number-row").assertIsDisplayed()
        rule.runOnIdle { assertEquals(1, stops); assertTrue(whisper) }
    }

    @Test fun titanInkTapsUndoAndNumberToggle() {
        KeyboardThemes.initFromConfig(ApplicationProvider.getApplicationContext<Context>())
        val palette = resolveKeyboardPalette("pure_black", true)
        val symbols = com.kingzcheung.xime.settings.HardwareKeyboardPreferences.titanKeys
        val typed = mutableListOf<String>()
        rule.setContent {
            Box(Modifier.width(384.dp).height(160.dp).background(Color(0xFF101216))) {
                CompositionLocalProvider(
                    LocalKeyboardPalette provides palette,
                    LocalKeyboardInputPreferences provides KeyboardInputPreferences(),
                ) {
                    HardwareKeyboardToolbar(
                        onShowKeyboard = {}, onEmoji = {}, onClipboard = {}, onSwitchLanguage = {},
                        backgroundColor = palette.background, contentColor = palette.candidateText,
                        onBoundsChanged = {}, position = HardwareToolbarPosition(0.5f, 1f),
                        onPositionChange = {}, positionLocked = true, titanRow = true,
                        onTitanStroke = { typed.add(it.toString()) }, onTitanUndo = { typed.add("undo") },
                        customSymbols = symbols, onCommitSymbol = { typed.add(it) },
                    )
                }
            }
        }
        rule.waitForIdle()
        val ink = rule.onNodeWithTag("titan-ink").assertIsDisplayed()
        val row = rule.onNodeWithTag("titan-stroke-row").fetchSemanticsNode().boundsInRoot
        System.getenv("CYIME_RENDER_OUT")?.let { dir ->
            val root = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            rule.runOnIdle { root.draw(android.graphics.Canvas(bitmap)) }
            val crop = Bitmap.createBitmap(bitmap, row.left.toInt(), row.top.toInt(), row.width.toInt(), row.height.toInt())
            File(dir, "titan-strokes.png").outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        for (c in "hspnz") rule.onNodeWithTag("titan-stroke-$c").performClick()
        ink.performTouchInput { swipe(Offset(width * .5f, height * .05f), Offset(width * .5f, height * .95f), 120) }
        ink.performTouchInput { swipe(Offset(width * .2f, height * .5f), Offset(width * .8f, height * .5f), 120) }
        rule.onNodeWithTag("titan-undo").performClick()
        rule.onNodeWithTag("titan-digits").performClick()
        rule.onNodeWithTag("hardware-toolbar-symbol:1").performClick()
        rule.onNodeWithTag("hardware-toolbar-symbol:笔").performClick()
        ink.assertIsDisplayed()
        rule.runOnIdle { assertEquals(listOf("h", "s", "p", "n", "z", "s", "h", "undo", "1"), typed) }
    }

    @Test fun capturePhysicalKeyWithoutStealingAnOrdinaryLetter() {
        var recorded by mutableStateOf<com.kingzcheung.xime.settings.VoiceShortcut?>(null)
        rule.setContent {
            androidx.compose.foundation.layout.Column {
                com.kingzcheung.xime.ui.settings.VoiceShortcutSetting(recorded) { recorded = it }
            }
        }
        rule.onNodeWithTag("voice-bind").performClick()
        val capture = rule.onNodeWithTag("voice-capture")
        capture.performKeyInput { pressKey(Key.A) }
        rule.onNodeWithTag("voice-save").assertIsNotEnabled()
        capture.performKeyInput { pressKey(Key(android.view.KeyEvent.KEYCODE_SYM)) }
        rule.onNodeWithTag("voice-save").performClick()
        rule.runOnIdle { assertEquals(android.view.KeyEvent.KEYCODE_SYM, recorded?.key) }
    }

    @Test fun titanDockKeepsEditorAboveNumbersStrokesPreeditAndExpandedGrid() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.kingzcheung.xime.ui.keyboard.AppFonts.initialize(context as android.app.Application)
        KeyboardThemes.initFromConfig(context)
        val palette = resolveKeyboardPalette("pure_black", true)
        var composing by mutableStateOf(false)
        var showLabel by mutableStateOf(true)
        var toolbar by mutableStateOf<android.graphics.Rect?>(null)
        var card by mutableStateOf<android.graphics.Rect?>(null)
        var steadyTop by mutableStateOf<Int?>(null)
        var label by mutableStateOf<android.graphics.Rect?>(null)
        var frame by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
        var langClicks = 0
        var symbolClicks = 0
        val words = listOf("时间", "实践", "事件", "视见", "试件", "时", "十", "事", "是", "识", "诗", "使", "式", "师")
        rule.setContent {
            val density = LocalDensity.current
            val nav = 48.dp
            Box(Modifier.width(384.dp).height(480.dp).background(Color(0xFF18202A))
                .onGloballyPositioned { frame = it.boundsInWindow() }) {
                val bottom = frame.bottom.toInt()
                val top = titanDockTopPx(bottom, with(density) { nav.roundToPx() }, density.density,
                    true, true, toolbar?.top, steadyTop ?: card?.top, label?.top)
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (bottom-top).toDp() })) {
                    Box(Modifier.width(360.dp).height(48.dp).background(Color.White).testTag("test-editor"),
                        contentAlignment = Alignment.CenterStart) {
                        androidx.compose.material3.Text("  输入框里的文字", color = Color.Black)
                    }
                }
                Box(Modifier.fillMaxSize().padding(bottom = nav)) {
                    CompositionLocalProvider(LocalKeyboardPalette provides palette,
                        LocalKeyboardInputPreferences provides KeyboardInputPreferences()) {
                        HardwareKeyboardCandidateBar(
                            inputSessionId = 1L, inputText = if (composing) "shijian" else "",
                            preeditText = if (composing) "shi jian" else "",
                            auxCodeLabel = if (composing && showLabel) "逐字 丨·丶" else "",
                            showPreedit = showLabel, candidates = if (composing) words.take(5) else emptyList(),
                            comments = if (composing) listOf("shí jiān", "shí jiàn", "shì jiàn", "shì jiàn", "shì jiàn") else emptyList(),
                            gridCandidates = words, hasNextPage = false, hasPrevPage = false,
                            cursorAnchor = null, highlightIndex = 0, cardBackgroundColor = palette.background,
                            candidateTextColor = palette.candidateText, activeColor = palette.accent,
                            candidateMode = HardwareCandidateMode.FIXED_BOTTOM, fullWidthBottomBar = true,
                            titanDock = true, onSteadyTopChanged = { steadyTop = it },
                            titanLanguageLabel = "中", onTitanSwitchLanguage = { langClicks++ },
                            onTitanOpenSymbols = { symbolClicks++ },
                            avoidBoundsInWindow = toolbar, onBoundsChanged = { card = it },
                            onPreeditBoundsChanged = { label = it },
                        )
                        HardwareKeyboardToolbar(
                            onShowKeyboard = {}, onEmoji = {}, onClipboard = {}, onSwitchLanguage = {},
                            backgroundColor = palette.background, contentColor = palette.candidateText,
                            onBoundsChanged = { toolbar = it }, position = HardwareToolbarPosition(.5f, 1f),
                            onPositionChange = {}, positionLocked = true, titanRow = true,
                            onTitanStroke = if (composing) ({ _ -> }) else null, onTitanUndo = {},
                            customSymbols = com.kingzcheung.xime.settings.HardwareKeyboardPreferences.titanKeys,
                        )
                    }
                }
            }
        }
        fun box(tag: String) = rule.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        fun checkStack(vararg tags: String) {
            rule.waitForIdle()
            val boxes = (listOf("test-editor") + tags + "hardware-keyboard-toolbar").map { box(it) }
            boxes.zipWithNext().forEach { (above, below) ->
                assertTrue("overlap $above vs $below", above.bottom <= below.top + 1f)
                assertTrue("gap $above vs $below", below.top - above.bottom <= 18f)
            }
        }
        fun shot(name: String) {
            System.getenv("CYIME_RENDER_OUT")?.let { dir ->
                val root = rule.activity.window.decorView
                val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                rule.runOnIdle { root.draw(android.graphics.Canvas(bitmap)) }
                val crop = Bitmap.createBitmap(bitmap, frame.left.toInt(), frame.bottom.toInt() - 780, frame.width.toInt(), 780)
                File(dir, "titan-$name.png").outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        checkStack("hardware-candidate-card")
        rule.onNodeWithTag("titan-candidate-idle").assertIsDisplayed()
        rule.onNodeWithTag("titan-idle-lang").performClick()
        rule.onNodeWithTag("titan-idle-symbols").performClick()
        rule.runOnIdle { assertEquals(1, langClicks); assertEquals(1, symbolClicks) }
        val initial = box("test-editor").bottom
        shot("idle")
        rule.runOnIdle { composing = true }
        checkStack("hardware-candidate-card")
        rule.onNodeWithTag("hardware-preedit-card").assertIsDisplayed()
        rule.onNodeWithText("shí jiān", substring = true).assertDoesNotExist()
        rule.onNodeWithText("shi jian", substring = true).assertDoesNotExist()
        assertEquals(initial, box("test-editor").bottom, 1f)
        shot("composing")
        rule.onNodeWithTag("titan-digits").performClick()
        checkStack("hardware-candidate-card")
        assertEquals(initial, box("test-editor").bottom, 1f)
        rule.onNodeWithTag("hardware-candidate-expand").performClick()
        rule.onNodeWithTag("hardware-candidate-grid").assertIsDisplayed()
        assertEquals(initial, box("test-editor").bottom, 1f)
        rule.onNodeWithTag("hardware-candidate-collapse").performClick()
        rule.runOnIdle { showLabel = false }
        checkStack("hardware-candidate-card")
        rule.onNodeWithTag("hardware-preedit-card").assertDoesNotExist()
        assertEquals(initial, box("test-editor").bottom, 1f)
        shot("composing-clean")
        rule.runOnIdle { composing = false }
        checkStack("hardware-candidate-card")
        assertEquals(initial, box("test-editor").bottom, 1f)
    }

    @Test fun titanWideDisplayHidesCandidatePinyinCommentsEvenWhenModeIsAutoOrShow() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.kingzcheung.xime.ui.keyboard.AppFonts.initialize(context as android.app.Application)
        KeyboardThemes.initFromConfig(context)
        com.kingzcheung.xime.settings.SettingsPreferences.setCandidateCommentMode(
            context, com.kingzcheung.xime.settings.CandidateCommentMode.SHOW)
        val palette = resolveKeyboardPalette("pure_black", true)
        rule.setContent {
            Box(Modifier.width(576.dp).height(180.dp)) {
                CompositionLocalProvider(
                    LocalKeyboardPalette provides palette,
                    LocalKeyboardInputPreferences provides KeyboardInputPreferences(),
                ) {
                    HardwareKeyboardCandidateBar(
                        inputSessionId = 2L, inputText = "uijm", preeditText = "shi jian",
                        showPreedit = true, candidates = listOf("时间", "实践", "事件"),
                        comments = listOf("shí jiān", "shí jiàn", "shì jiàn"),
                        hasNextPage = false, hasPrevPage = false, cursorAnchor = null, highlightIndex = 0,
                        cardBackgroundColor = palette.background, candidateTextColor = palette.candidateText,
                        activeColor = palette.accent, candidateMode = HardwareCandidateMode.FIXED_BOTTOM,
                        fullWidthBottomBar = true, titanDock = true,
                    )
                }
            }
        }
        rule.waitForIdle()
        rule.onNodeWithText("时间", substring = true).assertIsDisplayed()
        rule.onNodeWithText("shí jiān", substring = true).assertDoesNotExist()
        rule.onNodeWithText("shí jiàn", substring = true).assertDoesNotExist()
        rule.onNodeWithText("shi jian", substring = true).assertDoesNotExist()
        com.kingzcheung.xime.settings.SettingsPreferences.setCandidateCommentMode(
            context, com.kingzcheung.xime.settings.CandidateCommentMode.AUTO)
    }

    @Test fun titanSingleRowSymbolStripKeepsEditorSteadyAndSelectsByNumber() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.kingzcheung.xime.ui.keyboard.AppFonts.initialize(context as android.app.Application)
        KeyboardThemes.initFromConfig(context)
        val palette = resolveKeyboardPalette("pure_black", true)
        var picker by mutableStateOf(com.kingzcheung.xime.service.TitanSymbolPickerState())
        var toolbar by mutableStateOf<android.graphics.Rect?>(null)
        var steadyTop by mutableStateOf<Int?>(null)
        var frame by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
        val committed = mutableListOf<String>()
        rule.setContent {
            val density = LocalDensity.current
            val nav = 48.dp
            Box(Modifier.width(384.dp).height(480.dp).background(Color(0xFF18202A))
                .onGloballyPositioned { frame = it.boundsInWindow() }) {
                val bottom = frame.bottom.toInt()
                val top = titanDockTopPx(bottom, with(density) { nav.roundToPx() }, density.density,
                    true, true, toolbar?.top, steadyTop, null)
                Box(Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (bottom - top).toDp() })) {
                    Box(Modifier.width(360.dp).height(48.dp).background(Color.White).testTag("test-editor"))
                }
                Box(Modifier.fillMaxSize().padding(bottom = nav)) {
                    CompositionLocalProvider(LocalKeyboardPalette provides palette,
                        LocalKeyboardInputPreferences provides KeyboardInputPreferences()) {
                        HardwareKeyboardCandidateBar(
                            inputSessionId = 3L, inputText = "", preeditText = "",
                            candidates = picker.pageItems, hasNextPage = picker.hasNextPage,
                            hasPrevPage = picker.hasPrevPage, cursorAnchor = null,
                            highlightIndex = picker.highlightIndex, cardBackgroundColor = palette.background,
                            candidateTextColor = palette.candidateText, activeColor = palette.accent,
                            onPrevious = { picker = picker.pageBy(-1) },
                            onNext = { picker = picker.pageBy(1) },
                            onCandidateSelect = { idx ->
                                val (sym, next) = picker.pickIndex(idx)
                                picker = next
                                sym?.let(committed::add)
                            },
                            candidateMode = HardwareCandidateMode.FIXED_BOTTOM, fullWidthBottomBar = true,
                            titanDock = true, onSteadyTopChanged = { steadyTop = it },
                            titanLanguageLabel = "中", onTitanSwitchLanguage = {},
                            onTitanOpenSymbols = { picker = picker.toggle(false) },
                            titanSymbolMode = picker.active, showNumberLabels = true,
                            avoidBoundsInWindow = toolbar,
                        )
                        HardwareKeyboardToolbar(
                            onShowKeyboard = {}, onEmoji = {}, onClipboard = {}, onSwitchLanguage = {},
                            backgroundColor = palette.background, contentColor = palette.candidateText,
                            onBoundsChanged = { toolbar = it }, position = HardwareToolbarPosition(.5f, 1f),
                            onPositionChange = {}, positionLocked = true, titanRow = true,
                            customSymbols = com.kingzcheung.xime.settings.HardwareKeyboardPreferences.titanKeys,
                            onCommitSymbol = { sym ->
                                if (picker.active && sym.length == 1 && sym[0] in '1'..'9') {
                                    val (picked, next) = picker.pickDigit(sym[0] - '0')
                                    picker = next
                                    picked?.let(committed::add)
                                }
                            },
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
        val idleBottom = rule.onNodeWithTag("test-editor").fetchSemanticsNode().boundsInRoot.bottom
        rule.onNodeWithTag("titan-idle-symbols").performClick()
        rule.waitForIdle()
        // Same single-row height: editor never jumps, no multi-line expand button.
        assertEquals(idleBottom, rule.onNodeWithTag("test-editor").fetchSemanticsNode().boundsInRoot.bottom, 1f)
        rule.onNodeWithTag("hardware-candidate-expand").assertDoesNotExist()
        rule.onNodeWithText("1 #", substring = true).assertIsDisplayed()
        // Page down to page 2 and select 3rd item ("\\") via bottom number row key "3".
        rule.onNodeWithTag("hardware-candidate-next").performClick()
        rule.waitForIdle()
        assertEquals(idleBottom, rule.onNodeWithTag("test-editor").fetchSemanticsNode().boundsInRoot.bottom, 1f)
        rule.onNodeWithText("1 _", substring = true).assertIsDisplayed()
        rule.onNodeWithTag("hardware-toolbar-symbol:3").performClick()
        rule.runOnIdle { assertEquals(listOf("\\"), committed); assertFalse(picker.active) }
        assertEquals(idleBottom, rule.onNodeWithTag("test-editor").fetchSemanticsNode().boundsInRoot.bottom, 1f)
    }

    @Test fun titanNumericStripIsOneRowAndCommitsEveryKey() {
        KeyboardThemes.initFromConfig(ApplicationProvider.getApplicationContext<Context>())
        val palette = resolveKeyboardPalette("pure_black", true)
        val symbols = com.kingzcheung.xime.settings.HardwareKeyboardPreferences.titanKeys
        val typed = mutableListOf<String>()
        rule.setContent {
            Box(Modifier.width(384.dp).height(160.dp).background(Color(0xFF101216))) {
                CompositionLocalProvider(
                    LocalKeyboardPalette provides palette,
                    LocalKeyboardInputPreferences provides KeyboardInputPreferences(),
                ) {
                    HardwareKeyboardToolbar(
                        onShowKeyboard = {}, onEmoji = {}, onClipboard = {}, onSwitchLanguage = {},
                        backgroundColor = palette.background, contentColor = palette.candidateText,
                        onBoundsChanged = {}, position = HardwareToolbarPosition(0.5f, 1f),
                        onPositionChange = {}, positionLocked = true, titanRow = true,
                        customSymbols = symbols, onCommitSymbol = { typed.add(it) },
                    )
                }
            }
        }
        rule.waitForIdle()
        val row = rule.onNodeWithTag("titan-number-row").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        var left = row.left
        for (symbol in symbols) {
            val node = rule.onNodeWithTag("hardware-toolbar-symbol:$symbol").assertIsDisplayed()
            val bounds = node.fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.left >= left - 1f && bounds.right <= row.right + 1f)
            assertTrue(bounds.top >= row.top && bounds.bottom <= row.bottom)
            left = bounds.right
            node.performClick()
        }
        rule.runOnIdle { assertEquals(symbols, typed) }
        System.getenv("CYIME_RENDER_OUT")?.let { dir ->
            val root = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            rule.runOnIdle { root.draw(android.graphics.Canvas(bitmap)) }
            val crop = Bitmap.createBitmap(bitmap, row.left.toInt(), row.top.toInt(), row.width.toInt(), row.height.toInt())
            File(dir, "titan-row.png").outputStream().use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun adaptiveGridPackingSpansLongSentencesWithoutClipping() {
        val rows = packHardwareGridRows(listOf(250, 75, 70, 80, 72, 68), columnWidthPx = 90, columns = 4)
        // 首项 250px 在 90px 列宽下跨 3 列，同排还能放 1 个短词（75px 跨 1 列）；其余短词 4 个一排。
        assertEquals(listOf(0 to 3, 1 to 1), rows[0])
        assertEquals(listOf(2 to 1, 3 to 1, 4 to 1, 5 to 1), rows[1])
    }

    @Test fun narrowPhoneDockedBarShowsFullPreeditSelectsOtherCandidatesAndKeepsScreenKeyboardButton() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        KeyboardThemes.initFromConfig(context)
        val palette = resolveKeyboardPalette("pure_black", true)
        val glass = FrostedGlassConfig.defaults(true, enabled = true)
        val candidates = listOf("测失策失策失策是", "测试", "侧室", "测视", "策士", "测", "侧", "册", "策", "厕")
        val selected = mutableListOf<Int>()
        var showKeyboardClicks = 0
        var expanded by mutableStateOf(false)

        rule.setContent {
            Box(Modifier.width(384.dp).height(340.dp).background(Color(0xFF101216))) {
                CompositionLocalProvider(
                    LocalKeyboardPalette provides palette,
                    LocalKeyboardInputPreferences provides KeyboardInputPreferences(frostedGlass = glass),
                ) {
                    val visuals = CandidateBarVisuals(
                        palette.background, palette.candidateText, Color.Transparent,
                        palette.accent, palette.selectedText,
                    )
                    HardwareKeyboardToolbar(
                        onShowKeyboard = { showKeyboardClicks++ },
                        onEmoji = {},
                        onClipboard = {},
                        onSwitchLanguage = {},
                        backgroundColor = palette.background,
                        contentColor = palette.candidateText,
                        selectedTextColor = palette.selectedText,
                        accentColor = palette.accent,
                        frostedGlass = glass,
                        surface = {
                            Modifier.keyboardBackground(
                                KeyboardThemes.getRenderingScheme("pure_black").keyboardBackground,
                                true, palette.background, frostedGlass = glass, translucentSurface = true,
                            )
                        },
                        onBoundsChanged = {},
                        position = HardwareToolbarPosition(0.5f, 1f),
                        onPositionChange = {},
                        dockAtEdge = true,
                        positionLocked = true,
                        bottomDocked = true,
                        composing = true,
                        preeditText = "ce shi ce shi ce shi",
                        candidatesExpanded = expanded,
                        bottomCandidateContent = {
                            HardwareCandidateRow(
                                candidates = candidates,
                                comments = emptyList(),
                                highlightIndex = 0,
                                hasPrevPage = false,
                                hasNextPage = true,
                                visuals = visuals,
                                onCandidateSelect = { selected += it },
                                onPrevious = {},
                                onNext = {},
                                showNumberLabels = true,
                                scrollable = true,
                                showPageArrows = false,
                                onExpand = { expanded = true },
                            )
                        },
                        bottomExpandedCandidateContent = { headerLeading, keyboardAction ->
                            HardwareCandidateGrid(
                                candidates = candidates,
                                highlightIndex = 0,
                                visuals = visuals,
                                onCandidateSelect = { expanded = false; selected += it },
                                onCollapse = { expanded = false },
                                showNumberLabels = true,
                                maxGridHeight = 200.dp,
                                hasNextPage = true,
                                onNextPage = {},
                                headerLeading = headerLeading,
                                headerTrailing = keyboardAction,
                            )
                        },
                    )
                }
            }
        }
        rule.waitForIdle()

        val outDir = System.getenv("CYIME_RENDER_OUT")?.takeIf { it.isNotBlank() }?.let(::File)?.apply { mkdirs() }
        fun shot(name: String) {
            val dir = outDir ?: return
            val root = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            rule.runOnIdle { root.draw(android.graphics.Canvas(bitmap)) }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

        // 1. 顶行拼音独立全宽，不再挤在 35% 窄槽里。
        val preeditBounds = rule.onNodeWithTag("hardware-docked-preedit").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val barBounds = rule.onNodeWithTag("hardware-keyboard-toolbar").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("preedit header uses nearly full toolbar width: $preeditBounds vs $barBounds",
            preeditBounds.width >= barBounds.width * 0.85f)

        // 2. 打字中「展开屏幕键盘」图标常驻可见且可一键点击。
        rule.onNodeWithTag("hardware-toolbar-keyboard").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(1, showKeyboardClicks) }

        shot("docked-phone-collapsed")

        // 3. 首屏已直接露出第 2 个候选（2 测试）可直接点选；横向左滑后还能看到并点选更后面的候选（5 策士）。
        rule.onNodeWithTag("bar-candidate:1").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(listOf(1), selected) }
        rule.onNodeWithTag("candidate-scroll-row").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        shot("docked-phone-scrolled")
        rule.onNodeWithTag("bar-candidate:4").assertIsDisplayed().performClick()
        rule.runOnIdle { assertEquals(listOf(1, 4), selected) }

        // 4. 点击「⌄」展开自适应多行网格，可看全长整句与全部候选并直接点选非首项候选。
        rule.onNodeWithTag("hardware-candidate-expand").assertIsDisplayed().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("hardware-candidate-grid").assertIsDisplayed()
        shot("docked-phone-expanded")
        rule.onNodeWithTag("hardware-grid-candidate:2").assertIsDisplayed().performClick()
        rule.runOnIdle {
            assertEquals(listOf(1, 4, 2), selected)
            assertEquals(false, expanded)
        }
    }

    @Test fun floatingToolbarCollapsesShortExpandsAndCommitsCustomSymbols() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.kingzcheung.xime.ui.keyboard.AppFonts.initialize(context)
        KeyboardThemes.initFromConfig(context)
        val palette = resolveKeyboardPalette("soft_blue", false)
        val glass = FrostedGlassConfig.defaults(false, enabled = false)
        var toolbarExpanded by mutableStateOf(false)
        var fullWidthPunct by mutableStateOf(true)
        val committedSymbols = mutableListOf<String>()

        rule.setContent {
            Box(Modifier.width(560.dp).height(180.dp).background(Color(0xFFE8EEF5))) {
                CompositionLocalProvider(
                    LocalKeyboardPalette provides palette,
                    LocalKeyboardInputPreferences provides KeyboardInputPreferences(frostedGlass = glass),
                ) {
                    HardwareKeyboardToolbar(
                        onShowKeyboard = {},
                        onEmoji = {},
                        onClipboard = {},
                        onVoice = {},
                        onHandwriting = {},
                        onSwitchLanguage = {},
                        onTogglePunctuation = { fullWidthPunct = !fullWidthPunct },
                        fullWidthPunctuation = fullWidthPunct,
                        punctuationEnabled = true,
                        onOpenSettings = {},
                        customSymbols = listOf("、", "「」", "·"),
                        symbolsInCollapsed = false,
                        onCommitSymbol = { committedSymbols += it },
                        toolbarExpanded = toolbarExpanded,
                        onToggleExpanded = { toolbarExpanded = !toolbarExpanded },
                        backgroundColor = palette.background,
                        contentColor = palette.candidateText,
                        selectedTextColor = palette.selectedText,
                        accentColor = palette.accent,
                        frostedGlass = glass,
                        onBoundsChanged = {},
                        position = HardwareToolbarPosition(0.5f, 1f),
                        onPositionChange = {},
                        dockAtEdge = true,
                        bottomDocked = true,
                        composing = false,
                    )
                }
            }
        }
        rule.waitForIdle()

        val outDir = System.getenv("CYIME_RENDER_OUT")?.takeIf { it.isNotBlank() }?.let(::File)?.apply { mkdirs() }
        fun shot(name: String) {
            val dir = outDir ?: return
            val root = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            rule.runOnIdle { root.draw(android.graphics.Canvas(bitmap)) }
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

        // 1. 贴底空闲且收起时：不再铺成 720dp 空长条，而是紧凑短胶囊（148dp）。
        val density = rule.density.density
        val collapsedBounds = rule.onNodeWithTag("hardware-keyboard-toolbar").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val collapsedWidthDp = collapsedBounds.width / density
        assertTrue("collapsed capsule should be compact (~148dp), actual=${collapsedWidthDp}dp", collapsedWidthDp in 130f..165f)
        shot("toolbar-capsule-collapsed")

        // 2. 点击「⋯」展开工具栏：显示中英文标点切换键、自定义快捷符号与其余工具按钮。
        rule.onNodeWithTag("hardware-toolbar-expand").assertIsDisplayed().performClick()
        rule.waitForIdle()
        val expandedBounds = rule.onNodeWithTag("hardware-keyboard-toolbar").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val expandedWidthDp = expandedBounds.width / density
        assertTrue("expanded capsule should widen to fit tools & custom symbols, actual=${expandedWidthDp}dp", expandedWidthDp > 360f)
        shot("toolbar-capsule-expanded")

        // 3. 点击自定义符号直接触发上屏，点击标点切换键切换全半角，点击「‹」收起回短胶囊。
        rule.onNodeWithTag("hardware-toolbar-symbol:「」").assertIsDisplayed().performClick()
        rule.onNodeWithTag("hardware-toolbar-symbol:、").assertIsDisplayed().performClick()
        rule.onNodeWithTag("hardware-toolbar-punctuation").assertIsDisplayed().performClick()
        rule.runOnIdle {
            assertEquals(listOf("「」", "、"), committedSymbols)
            assertEquals(false, fullWidthPunct)
        }
        shot("toolbar-capsule-expanded-halfwidth")

        rule.onNodeWithTag("hardware-toolbar-collapse").assertIsDisplayed().performClick()
        rule.waitForIdle()
        val recollapsedWidthDp = rule.onNodeWithTag("hardware-keyboard-toolbar").fetchSemanticsNode().boundsInRoot.width / density
        assertTrue("re-collapsed capsule returns to ~148dp, actual=${recollapsedWidthDp}dp", recollapsedWidthDp in 130f..165f)
    }
}

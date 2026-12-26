package com.kingzcheung.xime.ui.render

import android.app.Application
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kingzcheung.xime.rime.T9InputController
import com.kingzcheung.xime.service.CandidateState
import com.kingzcheung.xime.settings.KeysConfigHelper
import com.kingzcheung.xime.ui.keyboard.AppFonts
import com.kingzcheung.xime.ui.keyboard.KeyboardCallbacks
import com.kingzcheung.xime.ui.keyboard.KeyboardInputPreferences
import com.kingzcheung.xime.ui.keyboard.KeyboardView
import com.kingzcheung.xime.ui.keyboard.SlideKeyboard
import com.kingzcheung.xime.ui.keyboard.KeySlide
import com.kingzcheung.xime.ui.keyboard.withLegacyFromSlides
import com.kingzcheung.xime.ui.keyboard.forSlideKeyboard
import com.kingzcheung.xime.ui.keyboard.CornerMode
import com.kingzcheung.xime.ui.keyboard.withCornerMode
import com.kingzcheung.xime.ui.keyboard.SymbolInputMode
import com.kingzcheung.xime.ui.theme.KeyboardThemes
import com.kingzcheung.xime.viewmodel.KeyboardUiState
import com.kingzcheung.xime.viewmodel.KeyboardViewModel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.spy
import org.mockito.kotlin.whenever
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

import androidx.compose.ui.test.*
import androidx.compose.ui.geometry.Offset
import com.kingzcheung.xime.settings.RenyiInputDefaults
import com.kingzcheung.xime.settings.SettingsPreferences
import com.kingzcheung.xime.ui.keyboard.withKeySlide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class, qualifiers = "zh-rCN-w600dp-h900dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RenyiStrokeTest {
    @get:Rule val rule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun upgradeAndDrawFiveStrokesOnAbc14() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        KeysConfigHelper.loadConfig(app)
        KeyboardThemes.initFromConfig(app)
        AppFonts.initialize(app)
        val previous = KeyboardInputPreferences.read(app).withKeySlide(SlideKeyboard.MERGED, KeySlide.KEY_LETTERS)
        previous.copy(mixedInput = false).save(app)
        RenyiInputDefaults.applyOnce(app)
        assertTrue(SettingsPreferences.isSttAutoPunctuation(app))
        SettingsPreferences.setSttAutoPunctuation(app, false)
        RenyiInputDefaults.applyOnce(app)
        assertFalse(SettingsPreferences.isSttAutoPunctuation(app))
        val prefs = KeyboardInputPreferences.read(app)
        assertTrue(prefs.mixedInput)
        assertTrue(prefs.forSlideKeyboard(SlideKeyboard.MERGED).strokeAssistSlideActive)
        assertFalse(prefs.forSlideKeyboard(SlideKeyboard.MERGED).fourteenLetterSwipeActive)
        assertTrue(prefs.forSlideKeyboard(SlideKeyboard.CHINESE_LETTERS).strokeAssistSlideActive)
        assertEquals(previous.keySlides.otherLetters, prefs.keySlides.otherLetters)
        val keys = mutableListOf<String>()
        val vm = spy(KeyboardViewModel(app))
        val callbacks = KeyboardCallbacks(onKeyPress = { k, _ -> keys.add(k) }, onCandidateSelect = {}, onAssociationSelect = {})
        doReturn(mock<T9InputController>()).whenever(vm).bindT9Controller(callbacks)
        val snapshot = mutableStateOf(CandidateState(candidates = listOf("是", "时", "十"),
            candidateComments = listOf("", "", ""), inputText = "CU", preeditText = "shi", isComposing = true, engineRevision = 2L))
        rule.setContent {
            KeyboardView(vm, KeyboardUiState(currentSchemaId = "double_pinyin_znabc_14jian", isDarkTheme = true),
                callbacks, modifier = Modifier.width(540.dp).height(300.dp),
                candidateState = snapshot, inputSessionManagedByHost = true)
        }
        rule.waitForIdle()
        val underlay = rule.onNodeWithTag("keyboard-underlay", useUnmergedTree = true)
        val box = underlay.fetchSemanticsNode().boundsInRoot
        val start = Offset(box.width * .48f, box.height * .12f)
        val len = box.height * .44f
        // Allow asynchronous stroke table loading and the first frame of the candidate bar.
        rule.waitUntil(timeoutMillis = 5000) {
            underlay.performTouchInput { swipe(start, start + Offset(len, 0f), 120) }
            rule.waitForIdle()
            keys.contains("stroke_filter:h")
        }
        keys.clear()
        fun draw(dx: Float, dy: Float) {
            underlay.performTouchInput { swipe(start, start + Offset(dx, dy), 100) }
            rule.waitForIdle()
        }
        draw(len, 0f)
        draw(0f, len)
        draw(-len, len)
        draw(len / 2, len)
        underlay.performTouchInput {
            down(start)
            for (i in 1..10) moveTo(start + Offset(len * i / 10, 0f), 10)
            for (i in 1..10) moveTo(start + Offset(len, len * i / 10), 10)
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf("stroke_filter:h", "stroke_filter:s", "stroke_filter:p", "stroke_filter:n", "stroke_filter:z"), keys)
        keys.clear()
        underlay.performTouchInput { click(start) }
        rule.waitForIdle()
        assertTrue(keys.isNotEmpty() && keys.none { it.startsWith("stroke_filter:") })
        SettingsPreferences.getPrefsPublic(app).edit().putBoolean("mixed_input", false).apply()
        RenyiInputDefaults.applyOnce(app)
        assertFalse(KeyboardInputPreferences.read(app).mixedInput)
    }
}

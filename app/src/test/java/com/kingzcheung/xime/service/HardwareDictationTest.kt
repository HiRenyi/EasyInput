package com.kingzcheung.xime.service

import android.view.KeyEvent.*
import com.kingzcheung.xime.settings.HardwareKeyboardOptions
import com.kingzcheung.xime.settings.VoiceShortcut
import com.kingzcheung.xime.speech.RecognitionState
import com.kingzcheung.xime.speech.SpeechStartProblems
import org.junit.Assert.*
import org.junit.Test

class HardwareDictationTest {
    private val ui = InputUIState(isSttEnabled = true, isCompact = true)

    @Test fun requestBeforeCaptureAndNeverRequestWhileStoppingOrBlocked() {
        assertEquals(HardwareDictation.REQUEST_MIC, ui.hardwareDictation(false) { false })
        assertEquals(HardwareDictation.START, ui.hardwareDictation(false) { true })
        assertEquals(HardwareDictation.STOP, ui.copy(isVoiceMode = true).hardwareDictation(true) { error("unexpected") })
        assertEquals(HardwareDictation.BLOCKED, ui.hardwareDictation(true) { error("unexpected") })
        assertEquals(HardwareDictation.DISABLED, ui.copy(isSttEnabled = false).hardwareDictation(false) { error("unexpected") })
    }

    @Test fun onlyShowListeningAfterActualCaptureAndKeepFailuresVisible() {
        val live = ui.copy(isVoiceMode = true)
        assertNull(ui.titanDictationLabel())
        assertTrue(live.copy(voiceRecognitionState = RecognitionState.PROCESSING).titanDictationLabel()!!.contains("准备"))
        assertTrue(live.copy(voiceRecognitionState = RecognitionState.LISTENING).titanDictationLabel()!!.contains("正在听写"))
        assertTrue(ui.copy(voiceNotice = MIC_PERMISSION_HINT).titanDictationLabel()!!.contains("允许"))
        assertTrue(ui.copy(voiceNotice = SpeechStartProblems.NOT_READY).titanDictationLabel()!!.contains("配置"))
        assertFalse(ui.copy(voiceNotice = "private sample").titanDictationLabel()!!.contains("private"))
    }

    @Test fun mediaOptInKeepsFunc2AndDoesNotTouchVolumeOrCtrl() {
        val keys = HardwareLanguageShortcuts()
        val titan = HardwareKeyboardOptions(titanDevice = true, mediaDictation = true)
        fun press(code: Int, repeat: Int = 0, ctrl: Boolean = false, options: HardwareKeyboardOptions = titan) =
            keys.down(code, 10, repeat, ctrl, false, false, false, options)
        for (code in listOf(KEYCODE_MEDIA_PLAY_PAUSE, KEYCODE_MEDIA_PLAY, KEYCODE_MEDIA_PAUSE, KEYCODE_MEDIA_RECORD, KEYCODE_MUSIC)) {
            val recorded = VoiceShortcut.of(code, false, false, false, false)!!
            assertEquals(recorded, VoiceShortcut.decode(recorded.encode()))
            assertFalse(press(code, options = titan.copy(mediaDictation = false)).consume)
            assertFalse(press(code, ctrl = true).consume)
            assertEquals(HardwareToolShortcut.MICROPHONE, press(code).tool)
            assertEquals(HardwareShortcutResult(consume = true), press(code, repeat = 1))
            assertTrue(keys.up(code, 11, false, titan).consume)
        }
        assertFalse(press(KEYCODE_VOLUME_UP).consume)
        assertFalse(press(KEYCODE_VOLUME_DOWN).consume)
        assertEquals(HardwareToolShortcut.MICROPHONE,
            keys.down(KEYCODE_UNKNOWN, 12, 0, false, false, false, false, titan, titanScan = 250).tool)
    }
}

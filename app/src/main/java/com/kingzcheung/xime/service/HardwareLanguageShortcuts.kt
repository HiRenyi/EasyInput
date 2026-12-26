package com.kingzcheung.xime.service

import com.kingzcheung.xime.settings.VoiceShortcut
import com.kingzcheung.xime.settings.matchesVoice
import com.kingzcheung.xime.settings.voiceBinding
import android.view.KeyEvent
import com.kingzcheung.xime.settings.HardwareKeyboardOptions
import com.kingzcheung.xime.settings.LanguageSwitchMode

internal enum class HardwareToolShortcut { PUNCTUATION, CLIPBOARD, MICROPHONE, SYMBOL }

internal data class HardwareShortcutResult(val consume: Boolean = false, val switchMode: LanguageSwitchMode? = null,
    val tool: HardwareToolShortcut? = null) {
    val switchLanguage: Boolean get() = switchMode != null
}

/** Stateful so holding Space cannot toggle repeatedly, and Shift/Fn chords never toggle on release. */
internal class HardwareLanguageShortcuts {
    private val pressed = mutableSetOf<Int>()
    private val held = mutableSetOf<Int>()
    private var shift: Int? = null
    private var shiftDownAt = 0L
    private var shiftUsed = false
    private var fnKey: Int? = null
    private var fnDownAt = 0L
    private var fnUsed = false
    fun reset() { pressed.clear(); held.clear(); shift = null; shiftUsed = false; fnKey = null; fnUsed = false }

    private fun isFnSymbolKey(key: Int, ctrl: Boolean, alt: Boolean, meta: Boolean, shifted: Boolean,
        options: HardwareKeyboardOptions, titanScan: Int): Boolean {
        if (!options.toolShortcuts || ctrl || alt || meta || shifted) return false
        if (key == KeyEvent.KEYCODE_FUNCTION) return true
        if (options.titanDevice && titanScan == VoiceShortcut.TITAN_FN_SCAN &&
            !KeyEvent.isModifierKey(key) && key != KeyEvent.KEYCODE_BACK &&
            key != KeyEvent.KEYCODE_HOME && key != KeyEvent.KEYCODE_APP_SWITCH) return true
        return false
    }

    /**
     * [altTypesChar]：这台键盘上 Alt 加这个键本身打得出字（全键盘手机 Titan 2 等的 Alt 数字层）。
     * 这时 Alt+V/H 是打数字，不当剪贴板、麦克风快捷键（GitHub #295）。
     */
    fun down(key: Int, time: Long, repeat: Int, ctrl: Boolean, alt: Boolean, meta: Boolean,
        shifted: Boolean, options: HardwareKeyboardOptions, altTypesChar: Boolean = false,
        titanScan: Int = 0): HardwareShortcutResult {
        val otherKeyHeld = pressed.any { it != key }
        pressed += key
        val isShift = key == KeyEvent.KEYCODE_SHIFT_LEFT || key == KeyEvent.KEYCODE_SHIFT_RIGHT
        if (shift != null && (!isShift || shift != key)) shiftUsed = true
        if (fnKey != null && fnKey != key) fnUsed = true
        if (key in held) return HardwareShortcutResult(consume = true)
        // Explicit recording takes precedence over the Titan Alt layer and the built-in SYM action.
        val tool = if (options.matchesVoice(key, ctrl, alt, meta, shifted, titanScan))
            HardwareToolShortcut.MICROPHONE
        else if (options.toolShortcuts && !meta && !shifted) when {
            ctrl && !alt && key == KeyEvent.KEYCODE_PERIOD -> HardwareToolShortcut.PUNCTUATION
            alt && !ctrl && !altTypesChar && key == KeyEvent.KEYCODE_V -> HardwareToolShortcut.CLIPBOARD
            options.voiceBinding == null && alt && !ctrl && !altTypesChar && key == KeyEvent.KEYCODE_H -> HardwareToolShortcut.MICROPHONE
            // 全键盘手机的 SYM 键（keycode 63）：打开符号页（GitHub #434）。
            // 系统把 SYM 改映射成 Ctrl 时发来的是 KEYCODE_CTRL_LEFT，不会命中这里。
            !ctrl && !alt && key == KeyEvent.KEYCODE_SYM -> HardwareToolShortcut.SYMBOL
            else -> null
        } else null
        if (tool != null) {
            held += key
            return HardwareShortcutResult(consume = true, tool = tool.takeIf { repeat == 0 })
        }
        if (isFnSymbolKey(key, ctrl, alt, meta, shifted, options, titanScan)) {
            if (repeat == 0 && fnKey == null) { fnKey = key; fnDownAt = time; fnUsed = otherKeyHeld }
            return HardwareShortcutResult(consume = false)
        }
        if (isShift && options.shiftTap) {
            held += key
            if (repeat == 0 && shift == null) { shift = key; shiftDownAt = time; shiftUsed = ctrl || alt || meta || otherKeyHeld }
            return HardwareShortcutResult(consume = true)
        }
        if (key == KeyEvent.KEYCODE_SPACE && ctrl && !alt && !meta && !shifted && options.ctrlSpace) {
            held += key
            return HardwareShortcutResult(consume = true,
                switchMode = LanguageSwitchMode.CYCLE.takeIf { repeat == 0 })
        }
        return HardwareShortcutResult()
    }
    fun up(key: Int, time: Long, canceled: Boolean, options: HardwareKeyboardOptions): HardwareShortcutResult {
        pressed.remove(key)
        val consumed = held.remove(key)
        val switch = key == shift && !shiftUsed && !canceled && options.shiftTap && time - shiftDownAt in 0..500
        if (key == shift) shift = null
        val fnTap = key == fnKey && !fnUsed && !canceled && options.toolShortcuts && time - fnDownAt in 0..500
        if (key == fnKey) fnKey = null
        return HardwareShortcutResult(
            consume = consumed || fnTap,
            switchMode = LanguageSwitchMode.CURRENT_ENGLISH.takeIf { switch },
            tool = HardwareToolShortcut.SYMBOL.takeIf { fnTap },
        )
    }
}

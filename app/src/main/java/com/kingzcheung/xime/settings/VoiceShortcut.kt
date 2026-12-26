package com.kingzcheung.xime.settings

import android.view.KeyEvent

/** Store only the main key and the four normalized modifiers, independent of keyboard side. */
data class VoiceShortcut(val key: Int, val modifiers: Int) {
    fun matches(code: Int, ctrl: Boolean, alt: Boolean, meta: Boolean, shift: Boolean) =
        code == key && modifiers == mask(ctrl, alt, meta, shift)

    fun label(): String = buildList {
        if (modifiers and 1 != 0) add("Ctrl")
        if (modifiers and 2 != 0) add("Alt")
        if (modifiers and 4 != 0) add("Meta")
        if (modifiers and 8 != 0) add("Shift")
        add(KeyEvent.keyCodeToString(key).removePrefix("KEYCODE_"))
    }.joinToString(" + ")

    fun encode() = "$key/$modifiers"

    companion object {
        private fun mask(ctrl: Boolean, alt: Boolean, meta: Boolean, shift: Boolean) =
            (if (ctrl) 1 else 0) + (if (alt) 2 else 0) + (if (meta) 4 else 0) + (if (shift) 8 else 0)

        fun of(key: Int, ctrl: Boolean, alt: Boolean, meta: Boolean, shift: Boolean): VoiceShortcut? {
            val dedicated = key == KeyEvent.KEYCODE_SYM || key == KeyEvent.KEYCODE_CAMERA ||
                key == KeyEvent.KEYCODE_SEARCH || key == KeyEvent.KEYCODE_VOICE_ASSIST ||
                key in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12 ||
                key in KeyEvent.KEYCODE_PROG_RED..KeyEvent.KEYCODE_PROG_BLUE ||
                key in KeyEvent.KEYCODE_MACRO_1..KeyEvent.KEYCODE_MACRO_4
            val printable = key in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z ||
                key in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 || key == KeyEvent.KEYCODE_SPACE
            if (!dedicated && !(printable && (ctrl || alt || meta))) return null
            if (key == KeyEvent.KEYCODE_SPACE && ctrl && !alt && !meta && !shift) return null
            return VoiceShortcut(key, mask(ctrl, alt, meta, shift))
        }

        fun decode(text: String?): VoiceShortcut? {
            val key = text?.substringBefore('/')?.toIntOrNull() ?: return null
            val flags = text.substringAfter('/', "").toIntOrNull()?.takeIf { it in 0..15 } ?: return null
            return of(key, flags and 1 != 0, flags and 2 != 0, flags and 4 != 0, flags and 8 != 0)
        }
    }
}

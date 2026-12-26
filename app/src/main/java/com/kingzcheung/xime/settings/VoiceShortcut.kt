package com.kingzcheung.xime.settings

import android.view.KeyEvent

/** Titan firmware reports FUNC1/2 as Linux scan codes. Keep them distinct from Android key codes. */
data class VoiceShortcut(val key: Int, val modifiers: Int) {
    fun matches(code: Int, ctrl: Boolean, alt: Boolean, meta: Boolean, shift: Boolean,
        titanScan: Int = 0): Boolean {
        if (modifiers != mask(ctrl, alt, meta, shift)) return false
        return if (key < 0) sideKey(code, titanScan) == this else code == key
    }

    fun label(): String = buildList {
        if (modifiers and 1 != 0) add("Ctrl")
        if (modifiers and 2 != 0) add("Alt")
        if (modifiers and 4 != 0) add("Meta")
        if (modifiers and 8 != 0) add("Shift")
        add(when (this@VoiceShortcut) {
            FUNC2 -> "下侧键（Func2）"
            FUNC1 -> "侧键（Func1）"
            VoiceShortcut(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, modifiers) -> "Media 播放/暂停"
            VoiceShortcut(KeyEvent.KEYCODE_MUSIC, modifiers) -> "Media 音乐"
            else -> KeyEvent.keyCodeToString(key).removePrefix("KEYCODE_")
        })
    }.joinToString(" + ")

    fun encode() = "$key/$modifiers"

    companion object {
        val FUNC1 = VoiceShortcut(-249, 0)
        val FUNC2 = VoiceShortcut(-250, 0)

        fun sideKey(code: Int, titanScan: Int): VoiceShortcut? {
            if (code == KeyEvent.KEYCODE_CTRL_LEFT || code == KeyEvent.KEYCODE_CTRL_RIGHT) return null
            return when (titanScan) {
                -FUNC1.key -> FUNC1
                -FUNC2.key -> FUNC2
                else -> null
            }
        }

        fun titanScan(event: KeyEvent, titanDevice: Boolean): Int =
            when {
                !titanDevice -> 0
                event.scanCode !in 249..250 && event.keyCode != KeyEvent.KEYCODE_SYM -> 0
                android.os.Build.VERSION.SDK_INT >= 29 && event.device?.isExternal == true -> 0
                // A side key mapped to "Sym Key" by the system may arrive without a scan code.
                event.scanCode == 0 && event.keyCode == KeyEvent.KEYCODE_SYM -> -FUNC2.key
                else -> event.scanCode
            }

        private fun mask(ctrl: Boolean, alt: Boolean, meta: Boolean, shift: Boolean) =
            (if (ctrl) 1 else 0) + (if (alt) 2 else 0) + (if (meta) 4 else 0) + (if (shift) 8 else 0)

        fun isMedia(key: Int) = key == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE ||
            key == KeyEvent.KEYCODE_MEDIA_PLAY || key == KeyEvent.KEYCODE_MEDIA_PAUSE ||
            key == KeyEvent.KEYCODE_MUSIC || key == KeyEvent.KEYCODE_MEDIA_RECORD

        fun of(key: Int, ctrl: Boolean, alt: Boolean, meta: Boolean, shift: Boolean): VoiceShortcut? {
            val dedicated = isMedia(key) || key == KeyEvent.KEYCODE_SYM || key == KeyEvent.KEYCODE_CAMERA ||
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
            if (flags == 0 && (key == FUNC1.key || key == FUNC2.key)) return VoiceShortcut(key, 0)
            return of(key, flags and 1 != 0, flags and 2 != 0, flags and 4 != 0, flags and 8 != 0)
        }
    }
}

internal val HardwareKeyboardOptions.voiceBinding: VoiceShortcut?
    get() = if (titanDevice && (voiceShortcut == null || voiceShortcut == VoiceShortcut(KeyEvent.KEYCODE_SYM, 0)))
        VoiceShortcut.FUNC2 else voiceShortcut

/** Only handle key events Android sends to the active editor. No global media session. */
internal fun HardwareKeyboardOptions.matchesVoice(code: Int, ctrl: Boolean, alt: Boolean,
    meta: Boolean, shift: Boolean, titanScan: Int): Boolean =
    voiceBinding?.matches(code, ctrl, alt, meta, shift, titanScan) == true ||
        (mediaDictation && !ctrl && !alt && !meta && !shift && VoiceShortcut.isMedia(code))

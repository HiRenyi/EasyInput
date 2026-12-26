package com.kingzcheung.xime.settings

import android.content.Context
import com.kingzcheung.xime.ui.keyboard.*

internal object RenyiInputDefaults {
    const val MIGRATION = "renyi_020_keyboard_defaults"

    fun gestures(previous: KeyboardInputPreferences): KeyboardInputPreferences =
        listOf(SlideKeyboard.MERGED, SlideKeyboard.CHINESE_LETTERS).fold(previous) { p, layout ->
            p.withKeySlide(layout, KeySlide.STROKE)
        }

    fun applyOnce(context: Context) {
        val prefs = SettingsPreferences.getPrefsPublic(context)
        if (prefs.getBoolean(MIGRATION, false)) return
        val slides = gestures(KeyboardInputPreferences.read(context)).keySlides
        val edit = prefs.edit()
        SlideKeyboard.entries.forEach { edit.putString(it.prefKey, slides[it].encode()) }
        KeyboardInputPreferences.LEGACY_SLIDE_KEYS.forEach { edit.remove(it) }
        edit.putBoolean(KeySlides.SETS_KEY, true)
            .putBoolean("aux_code_stroke", true)
            .putBoolean(KeyboardInputPreferences.MIXED_INPUT_KEY, true)
            .putString("space_hold_action", SpaceHoldAction.VOICE_TOGGLE.name)
            .putString("cursor_gesture_mode", CursorGestureMode.NONE.name)
            .putBoolean(MIGRATION, true).apply()
    }
}

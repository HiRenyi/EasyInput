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
        // 升级时打开一次，之后尊重用户在「语音标点」中的选择。
        if (!prefs.getBoolean("renyi_022_punctuation", false)) {
            prefs.edit().putBoolean(SettingsPreferences.KEY_STT_AUTO_PUNCTUATION, true)
                .putBoolean("renyi_022_punctuation", true).apply()
        }
        if (android.os.Build.MODEL.orEmpty().contains("titan", ignoreCase = true) &&
            !prefs.getBoolean("renyi_026_titan_mixed", false)) {
            prefs.edit().putBoolean(KeyboardInputPreferences.MIXED_INPUT_KEY, true)
                .putBoolean("renyi_026_titan_mixed", true).apply()
        }
        if (android.os.Build.MODEL.orEmpty().contains("titan", ignoreCase = true) &&
            !prefs.getBoolean("renyi_028_titan_hide_comments", false)) {
            SettingsPreferences.setCandidateCommentMode(context, CandidateCommentMode.HIDE)
            prefs.edit().putBoolean("renyi_028_titan_hide_comments", true).apply()
        }
        // Titan 实体全键盘中文输入时在输入框内直接显示原始字母（每两字母以单引号分隔），候选栏保持单行零跳动。
        if (android.os.Build.MODEL.orEmpty().contains("titan", ignoreCase = true) &&
            !prefs.getBoolean("renyi_0225_titan_inline_raw_code", false)) {
            SettingsPreferences.setInputTextLocation(context, SettingsPreferences.INPUT_TEXT_INPUT_BOX)
            prefs.edit().putBoolean("renyi_0225_titan_inline_raw_code", true).apply()
        }
        if (!prefs.getBoolean("renyi_0211_matex_defaults", false)) {
            prefs.edit()
                .putBoolean(KeyboardInputPreferences.MIXED_INPUT_KEY, true)
                .putBoolean(KeyboardInputPreferences.UPPERCASE_KEY_LABELS_KEY, true)
                .putBoolean("renyi_0211_matex_defaults", true)
                .apply()
        }
        // 恢复 14 键 / 26 键打拼音时划笔画筛选（避免曾误触「左右滑选字母」等互斥手势导致划笔画无响应）。
        if (!prefs.getBoolean("renyi_0212_restore_stroke_assist", false)) {
            val slides = gestures(KeyboardInputPreferences.read(context)).keySlides
            val edit = prefs.edit()
            SlideKeyboard.entries.forEach { edit.putString(it.prefKey, slides[it].encode()) }
            KeyboardInputPreferences.LEGACY_SLIDE_KEYS.forEach { edit.remove(it) }
            edit.putBoolean(KeySlides.SETS_KEY, true)
                .putBoolean("aux_code_stroke", true)
                .putBoolean("renyi_0212_restore_stroke_assist", true)
                .apply()
        }
        // 默认改为「跟随系统」深浅色模式（白天自动浅色、夜间自动深色；随时可在「主题与外观 → 显示模式」手动选浅色/深色/跟随系统）。
        if (!prefs.getBoolean("renyi_0214_follow_system_dark_mode", false)) {
            SettingsPreferences.setDarkMode(context, 2)
            prefs.edit().putBoolean("renyi_0214_follow_system_dark_mode", true).apply()
        }
        if (prefs.getBoolean(MIGRATION, false)) return
        val slides = gestures(KeyboardInputPreferences.read(context)).keySlides
        val edit = prefs.edit()
        SlideKeyboard.entries.forEach { edit.putString(it.prefKey, slides[it].encode()) }
        KeyboardInputPreferences.LEGACY_SLIDE_KEYS.forEach { edit.remove(it) }
        edit.putBoolean(KeySlides.SETS_KEY, true)
            .putBoolean("aux_code_stroke", true)
            .putBoolean(KeyboardInputPreferences.MIXED_INPUT_KEY, true)
            .putBoolean(KeyboardInputPreferences.UPPERCASE_KEY_LABELS_KEY, true)
            .putString("space_hold_action", SpaceHoldAction.VOICE_TOGGLE.name)
            .putString("cursor_gesture_mode", CursorGestureMode.NONE.name)
            .putBoolean(MIGRATION, true).apply()
    }
}

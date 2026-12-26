package com.kingzcheung.xime.speech

/** 来源跟着实际返回的片段走。连接成功、检测静音和界面开关都不能证明这句话的来源。 */
internal enum class VoiceSource(val title: String) {
    VOLC_FINAL("火山引擎 · 已收到定稿"),
    VOLC_PREVIEW("火山引擎 · 仅保留实时字幕"),
    VOLC_FALLBACK("火山未定稿 · 已用本地识别"),
    LOCAL("本地模型 · 已识别"),
    ONLINE("在线接口 · 已识别"),
    ONLINE_PREVIEW("在线接口 · 仅保留实时字幕"),
    FALLBACK("在线未定稿 · 已用本地识别");

    companion object {
        fun online(official: Boolean, finalHasText: Boolean) = when {
            official && finalHasText -> VOLC_FINAL
            official -> VOLC_PREVIEW
            finalHasText -> ONLINE
            else -> ONLINE_PREVIEW
        }

        fun interrupted(official: Boolean, hasLocalText: Boolean) = when {
            !hasLocalText -> online(official, false)
            official -> VOLC_FALLBACK
            else -> FALLBACK
        }
    }
}

package com.kingzcheung.xime.service

import com.kingzcheung.xime.speech.RecognitionState
import com.kingzcheung.xime.speech.SpeechStartProblems
import com.kingzcheung.xime.speech.VoiceSource

internal enum class HardwareDictation { STOP, DISABLED, BLOCKED, REQUEST_MIC, START }

internal fun InputUIState.hardwareDictation(blocked: Boolean, granted: () -> Boolean): HardwareDictation = when {
    isVoiceMode -> HardwareDictation.STOP
    !isSttEnabled -> HardwareDictation.DISABLED
    blocked -> HardwareDictation.BLOCKED
    !granted() -> HardwareDictation.REQUEST_MIC
    else -> HardwareDictation.START
}

internal const val MIC_PERMISSION_HINT = "请在系统权限中允许任易输入法使用麦克风"

// Only short fixed messages go on the compact strip. Provider errors may contain private text.
internal fun InputUIState.titanDictationLabel(whisperBoost: Boolean = false): String? {
    if (isVoiceMode) return when (voiceRecognitionState) {
        RecognitionState.LISTENING -> if (whisperBoost) "气声听写中 · 点此结束" else "正在听写 · 点此结束"
        RecognitionState.ERROR -> "录音异常 · 点此结束"
        else -> if (whisperBoost) "正在准备气声语音 · 点此结束" else "正在准备语音 · 点此结束"
    }
    val notice = voiceNotice?.takeIf { it.isNotBlank() } ?: return null
    return when {
        VoiceSource.entries.any { it.title == notice } -> null
        notice == MIC_PERMISSION_HINT -> "请允许麦克风权限"
        "麦克风" in notice || "录音权限" in notice -> "麦克风不可用，请检查权限或占用"
        notice == SpeechStartProblems.NOT_READY -> "请配置在线语音或下载本地模型"
        "不支持" in notice -> "当前语音引擎不支持该语言"
        "模型" in notice -> "请检查语音模型是否已下载"
        "网络" in notice || "连接" in notice -> "语音连接失败，请检查网络"
        else -> "听写遇到问题，请检查语音设置"
    }
}

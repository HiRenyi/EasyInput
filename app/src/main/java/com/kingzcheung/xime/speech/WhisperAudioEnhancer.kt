package com.kingzcheung.xime.speech

import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * 夜间气声/耳语听写增强（16 kHz 单声道 16-bit PCM 原地处理）：
 * 1. 110 Hz 一阶高通：去除贴近麦克风呼气造成的直流偏置与低频喷麦轰鸣；
 * 2. 1.5–6 kHz 气声辅音提升：人声耳语缺少基频，主要可懂度在高频摩擦音与共振峰；
 * 3. 自适应底噪门限 + 软拐点 AGC（最高 +24 dB）：把 -45～-30 dBFS 的轻声耳语平滑抬到识别甜区，
 *    同时纯静音保持低增益不放大底噪；
 * 4. tanh 软限幅：突发正常音量或咳嗽也不产生削波失真。
 */
internal class WhisperAudioEnhancer {
    private var hpPrevIn = 0f
    private var hpPrevOut = 0f
    private var shelfPrevIn = 0f
    private var noiseFloor = INITIAL_NOISE_FLOOR
    private var gain = DEFAULT_IDLE_GAIN

    fun reset() {
        hpPrevIn = 0f
        hpPrevOut = 0f
        shelfPrevIn = 0f
        noiseFloor = INITIAL_NOISE_FLOOR
        gain = DEFAULT_IDLE_GAIN
    }

    fun process(samples: ShortArray, count: Int) {
        if (count <= 0) return
        val n = minOf(count, samples.size)
        // Stage 1 + 2: 110 Hz high-pass + gentle high-frequency presence lift for whisper consonants.
        var sumSq = 0.0
        var prevIn = hpPrevIn
        var prevOut = hpPrevOut
        var sPrev = shelfPrevIn
        val filtered = FloatArray(n)
        for (i in 0 until n) {
            val x = samples[i] / 32768f
            val hp = HP_ALPHA * (prevOut + x - prevIn)
            prevIn = x
            prevOut = hp
            // Pre-emphasis shelf: lifts 1.5–6 kHz fricatives without ringing.
            val boosted = hp + SHELF_AMOUNT * (hp - SHELF_POLE * sPrev)
            sPrev = hp
            filtered[i] = boosted
            sumSq += (boosted * boosted).toDouble()
        }
        hpPrevIn = prevIn
        hpPrevOut = prevOut
        shelfPrevIn = sPrev

        val rms = sqrt(sumSq / n).toFloat()
        // Track room noise floor conservatively so whispers are never absorbed as noise.
        noiseFloor = when {
            rms < noiseFloor -> noiseFloor * 0.85f + rms * 0.15f
            rms < noiseFloor * 1.5f -> (noiseFloor * 0.985f + rms * 0.015f).coerceAtMost(MAX_NOISE_FLOOR)
            else -> noiseFloor
        }.coerceIn(MIN_NOISE_FLOOR, MAX_NOISE_FLOOR)

        val gateLow = noiseFloor * 1.15f
        val gateHigh = noiseFloor * 2.2f
        val speechWeight = when {
            rms <= gateLow -> 0f
            rms >= gateHigh -> 1f
            else -> (rms - gateLow) / (gateHigh - gateLow)
        }
        val rawDesired = if (rms > 1e-6f) (TARGET_RMS / rms).coerceIn(MIN_GAIN, MAX_GAIN) else DEFAULT_IDLE_GAIN
        val targetGain = DEFAULT_IDLE_GAIN + (rawDesired - DEFAULT_IDLE_GAIN) * speechWeight
        val smoothing = if (targetGain < gain) ATTACK_ALPHA else RELEASE_ALPHA
        val prevGain = gain
        gain = prevGain + (targetGain - prevGain) * smoothing

        // Stage 3 + 4: Smoothly interpolate gain across the chunk and soft-limit peaks.
        val step = (gain - prevGain) / n
        var g = prevGain
        for (i in 0 until n) {
            g += step
            val y = softLimit(filtered[i] * g)
            val pcm = (y * 32767f).toInt().coerceIn(-32768, 32767)
            samples[i] = pcm.toShort()
        }
    }

    companion object {
        private const val HP_ALPHA = 0.958f          // ~110 Hz @ 16 kHz
        private const val SHELF_POLE = 0.55f
        private const val SHELF_AMOUNT = 0.45f       // ~+4.5 dB presence lift
        private const val INITIAL_NOISE_FLOOR = 0.0012f // ~-58 dBFS
        private const val MIN_NOISE_FLOOR = 0.00025f    // ~-72 dBFS
        private const val MAX_NOISE_FLOOR = 0.006f      // ~-44 dBFS
        private const val TARGET_RMS = 0.16f            // ~-16 dBFS
        private const val MIN_GAIN = 1.0f
        private const val DEFAULT_IDLE_GAIN = 1.5f
        private const val MAX_GAIN = 16.0f              // +24 dB
        private const val ATTACK_ALPHA = 0.45f
        private const val RELEASE_ALPHA = 0.22f
        private const val LIMIT_KNEE = 0.72f

        internal fun softLimit(x: Float): Float {
            val ax = kotlin.math.abs(x)
            if (ax <= LIMIT_KNEE) return x
            val head = 1f - LIMIT_KNEE
            val compressed = LIMIT_KNEE + head * tanh(((ax - LIMIT_KNEE) / head).toDouble()).toFloat()
            return if (x >= 0f) compressed else -compressed
        }
    }
}

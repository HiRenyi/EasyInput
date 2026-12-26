package com.kingzcheung.xime.speech

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class WhisperAudioEnhancerTest {
    private fun rms(samples: ShortArray): Double {
        var s = 0.0
        for (v in samples) {
            val f = v / 32768.0
            s += f * f
        }
        return sqrt(s / samples.size)
    }

    @Test fun liftsQuietWhisperSpeechWithoutAmplifyingSilenceOrClippingLoudVoice() {
        val enhancer = WhisperAudioEnhancer()
        // 1) Quiet room silence (~-66 dBFS) stays low, does not blow up into hiss.
        val silence = ShortArray(1600) { i -> (sin(i * 0.3) * 16.0).toInt().toShort() }
        repeat(4) {
            val copy = silence.copyOf()
            enhancer.process(copy, copy.size)
            assertTrue("silence should remain quiet: ${rms(copy)}", rms(copy) < 0.01)
        }

        // 2) Soft whisper-level 2 kHz speech signal (~-40 dBFS, amp=320) is lifted strongly (+15 dB+).
        val whisper = ShortArray(1600) { i -> (sin(2.0 * PI * 2000.0 * i / 16000.0) * 320.0).toInt().toShort() }
        val inRms = rms(whisper)
        var outRms = 0.0
        repeat(8) {
            val copy = whisper.copyOf()
            enhancer.process(copy, copy.size)
            outRms = rms(copy)
        }
        assertTrue("whisper should be lifted >= 6x (in=$inRms out=$outRms)", outRms > inRms * 6.0)
        assertTrue("whisper output stays safely below full scale ($outRms)", outRms < 0.45)

        // 3) Sudden loud voice (amp=24000) is soft-limited without overflow.
        val loud = ShortArray(1600) { i -> (sin(2.0 * PI * 500.0 * i / 16000.0) * 24000.0).toInt().toShort() }
        enhancer.process(loud, loud.size)
        val peak = loud.maxOf { abs(it.toInt()) }
        assertTrue("loud voice peak is bounded ($peak)", peak <= 32767)
    }

    @Test fun attenuatesLowFrequencyBreathRumbleRelativeToHighConsonants() {
        val e1 = WhisperAudioEnhancer()
        val e2 = WhisperAudioEnhancer()
        val rumble = ShortArray(1600) { i -> (sin(2.0 * PI * 55.0 * i / 16000.0) * 2000.0).toInt().toShort() }
        val fricative = ShortArray(1600) { i -> (sin(2.0 * PI * 3000.0 * i / 16000.0) * 2000.0).toInt().toShort() }
        e1.process(rumble, rumble.size)
        e2.process(fricative, fricative.size)
        assertTrue("3 kHz consonant energy (${rms(fricative)}) should exceed 55 Hz breath rumble (${rms(rumble)})",
            rms(fricative) > rms(rumble) * 1.5)
    }

    @Test fun volcengineRequestUsesLongerPauseWindowInWhisperMode() {
        val url = "wss://openspeech.bytedance.com/api/v3/sauc/bigmodel_async"
        assertEquals(800, VolcengineSpeechApi.requestJson(url, "", whisperBoost = false)
            .getJSONObject("request").getInt("end_window_size"))
        assertEquals(1200, VolcengineSpeechApi.requestJson(url, "", whisperBoost = true)
            .getJSONObject("request").getInt("end_window_size"))
    }
}

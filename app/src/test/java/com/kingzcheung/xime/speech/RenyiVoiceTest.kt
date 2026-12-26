package com.kingzcheung.xime.speech

import org.junit.Assert.*
import org.junit.Test

class RenyiVoiceTest {
    @Test fun protectedCredentialBoundOnlyToOfficialStreamingPreset() {
        val c = OnlineSpeechApi.Config(RenyiVoiceVault.URL, "", VolcengineSpeechApi.DEFAULT_STREAM_RESOURCE)
        assertTrue(RenyiVoiceVault.accepts(c))
        assertTrue(VolcengineSpeechApi.isLive(c.baseUrl))
        assertFalse(RenyiVoiceVault.accepts(c.copy(baseUrl = c.baseUrl.replace(".com/", ".com.invalid/"))))
        assertFalse(RenyiVoiceVault.accepts(c.copy(baseUrl = c.baseUrl + "?x=1")))
        assertFalse(RenyiVoiceVault.accepts(c.copy(bodyTemplate = "{}")))
        assertFalse(RenyiVoiceVault.accepts(c.copy(appId = "other")))
        assertFalse(RenyiVoiceVault.accepts(c.copy(apiKey = "manual")))
    }
}

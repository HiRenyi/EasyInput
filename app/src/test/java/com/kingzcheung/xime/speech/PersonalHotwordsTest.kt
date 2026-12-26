package com.kingzcheung.xime.speech

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PersonalHotwordsTest {
    private val live = "wss://openspeech.bytedance.com/api/v3/sauc/bigmodel_async"

    @Test fun keepsOrderEscapesJsonAndDropsCodesAndDuplicates() {
        val raw = "  双拼\tshuang pin\t100\r\n双拼\nA\\\"B\n\n"
        val request = VolcengineSpeechApi.requestJson(live, raw).getJSONObject("request")
        val items = JSONObject(request.getJSONObject("corpus").getString("context")).getJSONArray("hotwords")
        assertEquals(2, items.length())
        assertEquals("双拼", items.getJSONObject(0).getString("word"))
        assertEquals("A\\\"B", items.getJSONObject(1).getString("word"))
        assertTrue(request.getBoolean("enable_nonstream"))
    }

    @Test fun editableDefaultsSupportMixedTechnicalDictation() {
        val request = VolcengineSpeechApi.requestJson(live, PersonalHotwords.INITIAL_TERMS)
        assertFalse(request.getJSONObject("audio").has("language"))
        val words = JSONObject(request.getJSONObject("request").getJSONObject("corpus")
            .getString("context")).getJSONArray("hotwords")
        assertEquals(listOf("WireGuard", "key", "SSH"), (0 until words.length()).map { words.getJSONObject(it).getString("word") })
        assertFalse(VolcengineSpeechApi.requestJson(live, "").getJSONObject("request").has("corpus"))
    }

    @Test fun privateByDefault() {
        assertFalse(VolcengineSpeechApi.requestJson(live).getJSONObject("request").has("corpus"))
        for (url in listOf(null, live.replace("wss:", "ws:"), live.replace(".com/", ".com.example/"),
            live.replace(".com/", ".com:9443/"), live.replace("_async", "_nostream"))) {
            assertFalse(VolcengineSpeechApi.requestJson(url, "双拼").getJSONObject("request").has("corpus"))
        }
    }

    @Test fun sameFileForDictionaryAndSpeech() {
        val raw = java.io.File("../docs/个人词库示例.txt").readText()
        val entries = mutableListOf<String>()
        com.kingzcheung.xime.settings.TxtCellDictionary.read({ raw.byteInputStream() }) { entries.add(it.word) }
        assertEquals(6, entries.size)
        assertEquals(entries, PersonalHotwords.words(raw))
    }

    @Test fun capsUniqueTerms() {
        assertEquals(5000, PersonalHotwords.words((0..5001).joinToString("\n")).size)
    }
}

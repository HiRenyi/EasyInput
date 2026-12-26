package com.kingzcheung.xime.speech

import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

/** Only explicitly entered terms, never the IME learning history. */
internal object PersonalHotwords {
    // A user can edit or clear the initial list in the online speech settings.
    const val INITIAL_TERMS = "WireGuard\nkey\nSSH"

    fun allowed(url: String?): Boolean = runCatching {
        val u = URI(url ?: return false)
        u.scheme.equals("wss", true) && u.host.equals(VolcengineSpeechApi.HOST, true) &&
            u.userInfo == null && (u.port == -1 || u.port == 443) &&
            u.rawPath?.trimEnd('/') in setOf("/api/v3/sauc/bigmodel_async", "/api/v3/sauc/bigmodel")
    }.getOrDefault(false)

    fun words(raw: String): List<String> = raw.lineSequence()
        .map { it.substringBefore('\t').trim().removePrefix("\uFEFF").trim() }
        .filter { it.isNotEmpty() && !it.startsWith("# ") }
        .distinct().take(5000).toList()

    fun corpus(raw: String): JSONObject? {
        val items = JSONArray()
        words(raw).forEach { items.put(JSONObject().put("word", it)) }
        if (items.length() == 0) return null
        val encoded = JSONObject().put("hotwords", items).toString()
        return JSONObject().put("context", encoded)
    }
}

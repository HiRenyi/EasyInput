package com.kingzcheung.xime.service

import android.content.Context
import com.kingzcheung.xime.rime.RimeCandidate
import com.kingzcheung.xime.rime.merged14Groups
import com.kingzcheung.xime.settings.CustomKeyboardLayouts
import com.kingzcheung.xime.settings.DoublePinyinScheme
import com.kingzcheung.xime.settings.DoublePinyinSchemes
import com.kingzcheung.xime.settings.InputLanguage
import com.kingzcheung.xime.settings.InputLayout
import com.kingzcheung.xime.settings.InputMode
import com.kingzcheung.xime.settings.InputProfile
import com.kingzcheung.xime.settings.InputScheme
import com.kingzcheung.xime.settings.PortableUserDb
import com.kingzcheung.xime.settings.SchemaManager
import com.kingzcheung.xime.webdav.WordSync
import java.io.File

/**
 * 14 键 / 合并键 / 26 键双拼个人词库单步纠错（漏键、相邻两键打反、多按一键）。
 *
 * 思路：双拼两键一字，漏按一个字母时（如智能 ABC 双拼打「金发奖」`jcfajt` 漏掉 `a` 变成 `jcfjt`），
 * 整段编码奇偶错位导致常规引擎无法解码；借助用户同步和积累的个人词库（数千条带精确拼音和词频的词），
 * 按当前激活的双拼方案 + 合并键映射预建按长度分桶的索引，在按键线程以 <0.2ms 匹配编辑距离=1 的个人词，
 * 以「纠错」候选插入第 2 位（不抢占第 1 位），点按直接上屏并清空残缺编码。
 */
internal object PersonalDictCorrector {
    private const val CACHE_FILE = "renyi_personal_words_cache.tsv"
    private const val MAX_CACHE_ENTRIES = 20000
    private const val MAX_SUGGESTIONS = 2

    internal data class RawEntry(val pinyin: String, val word: String, val count: Int)
    internal data class IndexedEntry(val code: String, val word: String, val count: Int)

    private class CompiledIndex(
        val schemaKey: String,
        val fileMtime: Long,
        val fileSize: Long,
        val repMap: Map<Char, Char>,
        val byLength: Map<Int, List<IndexedEntry>>,
    )

    @Volatile
    private var compiled: CompiledIndex? = null
    private val cacheLock = Any()

    /** 从 WordSync 合并后的完整中文词表（key = "jin fa jiang \t金发奖"）更新本地纠错缓存。 */
    fun saveFromWordSync(context: Context, entries: Map<String, Int>) {
        if (entries.isEmpty()) return
        val parsed = ArrayList<RawEntry>(entries.size)
        for ((key, cnt) in entries) {
            val tab = key.indexOf('\t')
            if (tab <= 0 || cnt <= 0) continue
            val py = key.substring(0, tab).trim()
            val word = key.substring(tab + 1).trim()
            if (word.length in 2..6 && py.isNotEmpty()) parsed.add(RawEntry(py, word, cnt))
        }
        mergeCacheFile(SchemaManager.getRimeDir(context), parsed)
    }

    /** 从 PortableUserDb（云端恢复/导出/合并）提取 cyime 中文词表并更新纠错缓存。 */
    fun mergeFromPortableDbs(context: Context, records: List<PortableUserDb>) {
        val cyime = records.firstOrNull { it.name == "cyime" } ?: return
        val words = runCatching { WordSync.words(cyime) }.getOrNull() ?: return
        saveFromWordSync(context, words)
    }

    internal fun mergeCacheFile(rimeDir: File, incoming: List<RawEntry>) {
        if (incoming.isEmpty()) return
        synchronized(cacheLock) {
            val file = File(rimeDir, CACHE_FILE)
            val merged = LinkedHashMap<Pair<String, String>, Int>()
            if (file.isFile) {
                for (e in readCache(file)) {
                    val k = e.pinyin to e.word
                    merged[k] = maxOf(merged[k] ?: 0, e.count)
                }
            }
            for (e in incoming) {
                if (e.word.length !in 2..6 || e.pinyin.isBlank() || e.count <= 0) continue
                val k = e.pinyin to e.word
                merged[k] = maxOf(merged[k] ?: 0, e.count)
            }
            val top = merged.entries
                .sortedWith(compareByDescending<Map.Entry<Pair<String, String>, Int>> { it.value }.thenBy { it.key.first })
                .take(MAX_CACHE_ENTRIES)
            runCatching {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, "$CACHE_FILE.tmp")
                tmp.bufferedWriter(Charsets.UTF_8).use { w ->
                    for ((k, cnt) in top) {
                        w.write(k.first)
                        w.append('\t')
                        w.write(k.second)
                        w.append('\t')
                        w.write(cnt.toString())
                        w.append('\n')
                    }
                }
                if (!tmp.renameTo(file)) {
                    file.delete()
                    tmp.renameTo(file)
                }
                compiled = null
            }
        }
    }

    private fun readCache(file: File): List<RawEntry> {
        if (!file.isFile) return emptyList()
        return runCatching {
            file.useLines(Charsets.UTF_8) { lines ->
                lines.mapNotNull { line ->
                    val parts = line.split('\t')
                    if (parts.size < 3) return@mapNotNull null
                    val py = parts[0].trim()
                    val word = parts[1].trim()
                    val cnt = parts[2].trim().toIntOrNull() ?: return@mapNotNull null
                    if (word.length in 2..6 && py.isNotEmpty() && cnt > 0) RawEntry(py, word, cnt) else null
                }.toList()
            }
        }.getOrDefault(emptyList())
    }

    /** 为指定双拼方案与合并键组构建长度分桶索引（纯函数，便于单元测试）。 */
    internal fun buildIndex(
        entries: List<RawEntry>,
        scheme: DoublePinyinScheme,
        mergedGroups: List<String>,
    ): Pair<Map<Char, Char>, Map<Int, List<IndexedEntry>>> {
        val repMap = buildRepMap(mergedGroups)
        val buckets = HashMap<Int, MutableList<IndexedEntry>>()
        val seen = HashSet<Pair<String, String>>()
        for (e in entries) {
            val code = encodePhrase(e.pinyin, scheme, repMap) ?: continue
            if (code.length !in 4..12) continue
            if (!seen.add(code to e.word)) continue
            buckets.getOrPut(code.length) { ArrayList() }.add(IndexedEntry(code, e.word, e.count))
        }
        for (list in buckets.values) {
            list.sortByDescending { it.count }
        }
        return repMap to buckets
    }

    internal fun buildRepMap(mergedGroups: List<String>): Map<Char, Char> {
        val map = HashMap<Char, Char>()
        for (g in mergedGroups) {
            val clean = g.lowercase()
            if (clean.isEmpty()) continue
            val rep = clean[0]
            for (ch in clean) map[ch] = rep
        }
        return map
    }

    internal fun encodePhrase(pinyin: String, scheme: DoublePinyinScheme, repMap: Map<Char, Char>): String? {
        val syllables = pinyin.trim().split(' ').filter { it.isNotEmpty() }
        if (syllables.size !in 2..6) return null
        val out = StringBuilder(syllables.size * 2)
        for (syl in syllables) {
            val dp = scheme.code(syl.lowercase()) ?: return null
            for (ch in dp) {
                val c = ch.lowercaseChar()
                out.append(repMap[c] ?: c)
            }
        }
        return out.toString()
    }

    /**
     * 在按键处理线程查询个人词库单步纠错候选（漏一键、打反相邻两键、多按一键）。
     * 仅在中文双拼键盘首页触发，返回至多 2 个未在现有候选中的高置信个人词。
     */
    fun suggestForInput(
        context: Context,
        profile: InputProfile,
        schemaId: String,
        inputText: String,
        preedit: String,
        existingCandidates: List<RimeCandidate>,
        firstPage: Boolean,
    ): List<RimeCandidate> {
        if (!firstPage || inputText.length !in 3..14) return emptyList()
        if (preedit.any { it.code >= 0x4E00 }) return emptyList()
        if (profile.language != InputLanguage.CHINESE ||
            profile.scheme != InputScheme.DOUBLE_PINYIN ||
            profile.mode != InputMode.KEYBOARD ||
            profile.layout.kind == com.kingzcheung.xime.settings.LayoutKind.T9) return emptyList()
        if (!inputText.all { it in 'a'..'z' || it in 'A'..'Z' || it == ';' }) return emptyList()

        val index = ensureCompiled(context, profile, schemaId) ?: return emptyList()
        if (index.byLength.isEmpty()) return emptyList()
        val normalized = normalizeInput(inputText, index.repMap)
        val existingSet = existingCandidates.mapTo(HashSet(existingCandidates.size)) { it.text }
        return lookup(normalized, index.byLength, existingSet)
    }

    internal fun normalizeInput(inputText: String, repMap: Map<Char, Char>): String {
        val out = StringBuilder(inputText.length)
        for (ch in inputText) {
            val c = ch.lowercaseChar()
            out.append(repMap[c] ?: c)
        }
        return out.toString()
    }

    /** 核心纯函数查询：按漏键 / 邻键打反 / 多键分别匹配对应长度分桶，零额外分配。 */
    internal fun lookup(
        normalizedInput: String,
        byLength: Map<Int, List<IndexedEntry>>,
        existingWords: Set<String>,
    ): List<RimeCandidate> {
        val len = normalizedInput.length
        if (len !in 3..14) return emptyList()
        data class Hit(val word: String, val score: Double)
        val hits = ArrayList<Hit>(8)

        // 1) 漏按 1 个字母（双拼最常见：如 3 字词 6 键只按了 5 键 jcfjt -> 金发奖）
        if (len >= 5 || len == 3) {
            val bucket = byLength[len + 1]
            if (bucket != null) {
                val minCount = if (len == 3) 5 else 1
                val oddBonus = if (len % 2 == 1) 200.0 else 0.0
                for (entry in bucket) {
                    if (entry.count < minCount || entry.word in existingWords) continue
                    if (isOneDeletionSubsequence(normalizedInput, entry.code)) {
                        hits.add(Hit(entry.word, 1000.0 + oddBonus + entry.count * 2.0))
                        if (hits.size >= 16) break
                    }
                }
            }
        }

        // 2) 相邻两键打反（如 jcafjt -> jcfajt 金发奖）
        if (len >= 6 && len % 2 == 0) {
            val bucket = byLength[len]
            if (bucket != null) {
                for (entry in bucket) {
                    if (entry.word in existingWords) continue
                    if (isOneAdjacentSwap(normalizedInput, entry.code)) {
                        hits.add(Hit(entry.word, 900.0 + entry.count * 2.0))
                        if (hits.size >= 24) break
                    }
                }
            }
        }

        // 3) 多按 1 个字母（连触/误碰，如 jcfaajt -> jcfajt 金发奖）
        if (len >= 7 && len % 2 == 1) {
            val bucket = byLength[len - 1]
            if (bucket != null) {
                for (entry in bucket) {
                    if (entry.word in existingWords) continue
                    if (isOneDeletionSubsequence(entry.code, normalizedInput)) {
                        hits.add(Hit(entry.word, 850.0 + entry.count * 2.0))
                        if (hits.size >= 32) break
                    }
                }
            }
        }

        if (hits.isEmpty()) return emptyList()
        hits.sortByDescending { it.score }
        val result = ArrayList<RimeCandidate>(MAX_SUGGESTIONS)
        val emitted = HashSet<String>()
        for (h in hits) {
            if (!emitted.add(h.word)) continue
            result.add(RimeCandidate(text = h.word, comment = "纠错"))
            if (result.size >= MAX_SUGGESTIONS) break
        }
        return result
    }

    /** 判断 [shorter] 是否正好由 [longer] 删除 1 个字符得到（要求 longer.length == shorter.length + 1）。 */
    internal fun isOneDeletionSubsequence(shorter: String, longer: String): Boolean {
        if (longer.length != shorter.length + 1) return false
        var i = 0
        var j = 0
        var skipped = false
        while (i < shorter.length && j < longer.length) {
            if (shorter[i] == longer[j]) {
                i++
                j++
            } else if (!skipped) {
                skipped = true
                j++
            } else {
                return false
            }
        }
        return i == shorter.length
    }

    /** 判断 [a] 和 [b] 是否仅相差一对相邻字符互换。 */
    internal fun isOneAdjacentSwap(a: String, b: String): Boolean {
        if (a.length != b.length || a.length < 2) return false
        var diff = -1
        for (i in a.indices) {
            if (a[i] != b[i]) {
                if (diff == -1) {
                    diff = i
                } else {
                    return i == diff + 1 && a[diff] == b[i] && a[i] == b[diff] &&
                        regionEqual(a, b, i + 1)
                }
            }
        }
        return false
    }

    private fun regionEqual(a: String, b: String, from: Int): Boolean {
        for (i in from until a.length) if (a[i] != b[i]) return false
        return true
    }

    internal fun resolveScheme(schemaId: String, context: Context? = null): DoublePinyinScheme? {
        DoublePinyinSchemes.find(schemaId)?.let { return it }
        val base = DoublePinyinSchemes.baseId(schemaId)
        val alias = when (base) {
            "double_pinyin_abc" -> DoublePinyinScheme.ZNABC
            "double_pinyin_mspy", "double_pinyin_sogou" -> DoublePinyinScheme.MICROSOFT
            "double_pinyin" -> DoublePinyinScheme.ZIRANMA
            "double_pinyin_pyjj" -> DoublePinyinScheme.JIAJIA
            else -> null
        }
        if (alias != null) return alias
        return context?.let { ctx ->
            runCatching { DoublePinyinSchemes.load(ctx).firstOrNull { it.id == base } }.getOrNull()
        }
    }

    private fun ensureCompiled(context: Context, profile: InputProfile, schemaId: String): CompiledIndex? {
        val rimeDir = SchemaManager.getRimeDir(context)
        val file = File(rimeDir, CACHE_FILE)
        val mtime = if (file.isFile) file.lastModified() else 0L
        val size = if (file.isFile) file.length() else 0L
        if (size == 0L) return null

        val groups = when {
            profile.layout == InputLayout.MERGED14 -> merged14Groups
            else -> CustomKeyboardLayouts.forSchema(schemaId)?.mergedGroups.orEmpty()
        }
        val key = "$schemaId|${groups.joinToString(",")}"
        val current = compiled
        if (current != null && current.schemaKey == key && current.fileMtime == mtime && current.fileSize == size) {
            return current
        }
        val scheme = resolveScheme(schemaId, context) ?: return null
        val entries = readCache(file)
        val (repMap, byLength) = buildIndex(entries, scheme, groups)
        val built = CompiledIndex(key, mtime, size, repMap, byLength)
        compiled = built
        return built
    }
}

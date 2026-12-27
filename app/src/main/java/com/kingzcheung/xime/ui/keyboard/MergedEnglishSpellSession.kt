package com.kingzcheung.xime.ui.keyboard

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kingzcheung.xime.settings.EnglishWordMemory
import com.kingzcheung.xime.settings.SchemaManager
import java.io.File

/**
 * 14 键逐字母拼选英文单词会话（EN 模式）：
 * - 用户在 14 键双拼/全拼下打完一串按键（如 `EEBTU` 拼 `renyi`，或 `TmUZ` 拼 `tmux`），
 *   可点展开页左栏（拼音选择同列）或候选栏左侧的「EN」进入逐字母拼选；
 * - 遇到合并键（如 `ER`）展示两个字母选项，单字母键（`l`、`m` 或侧滑精确字母）自动填入并跳过；
 * - 拼选过程中同步结合「已选字母 + 剩余 14 键按键」从个人词库与内置标准英语词库给出候选建议，
 *   已有词可直接一键上屏，新词拼完后点击候选词（或按空格/回车）即刻上屏并永久写入 `cyime_en_memory.txt`。
 */
data class MergedEnglishSpellSession(
    val tokens: List<String>,
    val resolved: String = "",
    val cursor: Int = 0,
    val uppercase: Boolean = false,
    val groups: Map<String, List<Char>> = GROUP_CHOICES,
    val lowercaseMerged: Boolean = false,
) {
    val isComplete: Boolean get() = cursor >= tokens.size
    val remainingCount: Int get() = (tokens.size - cursor).coerceAtLeast(0)

    fun currentChoices(): List<Char>? {
        val tok = tokens.getOrNull(cursor) ?: return null
        val pair = groups[tok] ?: return null
        return if (uppercase) pair.map { it.uppercaseChar() } else pair
    }

    fun toggleUppercase(): MergedEnglishSpellSession = copy(uppercase = !uppercase)

    fun pickLetter(ch: Char): MergedEnglishSpellSession {
        if (cursor >= tokens.size) return this
        val next = copy(
            resolved = resolved + ch,
            cursor = cursor + 1,
            uppercase = false,
        )
        return next.autoAdvanceSingles()
    }

    fun appendKey(key: String): MergedEnglishSpellSession? {
        val token = normalizeVirtualKey(key, groups, lowercaseMerged) ?: return null
        val updated = copy(tokens = tokens + token)
        return updated.autoAdvanceSingles()
    }

    fun backspace(): MergedEnglishSpellSession? {
        if (tokens.isEmpty()) return null
        if (!isComplete && cursor == tokens.lastIndex && resolved.length == cursor && tokens.size > 1) {
            val trimmed = tokens.dropLast(1)
            return copy(tokens = trimmed, cursor = trimmed.size.coerceAtMost(resolved.length))
        }
        if (resolved.isNotEmpty() && cursor > 0) {
            val prevIdx = cursor - 1
            val prevToken = tokens.getOrNull(prevIdx)
            val newResolved = resolved.dropLast(1)
            return if (prevToken != null && prevToken in groups) {
                copy(resolved = newResolved, cursor = prevIdx, uppercase = false)
            } else {
                val nextTokens = tokens.toMutableList().apply { removeAt(prevIdx) }
                if (nextTokens.isEmpty()) null
                else copy(tokens = nextTokens, resolved = newResolved, cursor = prevIdx, uppercase = false)
            }
        }
        val nextTokens = tokens.toMutableList().apply { removeAt(cursor.coerceIn(0, lastIndex)) }
        if (nextTokens.isEmpty()) return null
        return copy(tokens = nextTokens, cursor = cursor.coerceAtMost(nextTokens.size), uppercase = false)
            .autoAdvanceSingles()
    }

    fun commitCandidates(): List<String> {
        if (!isComplete || resolved.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        out.add(resolved)
        if (resolved.any { it.isLetter() }) {
            out.add(resolved.replaceFirstChar { it.uppercaseChar() })
            if (resolved.length >= 2) out.add(resolved.uppercase())
        }
        return out.toList()
    }

    fun matchesRemainingTokens(lowerWord: String): Boolean {
        val prefix = resolved.lowercase()
        if (!lowerWord.startsWith(prefix)) return false
        val remaining = tokens.size - cursor
        if (lowerWord.length < prefix.length + remaining) return false
        for (i in 0 until remaining) {
            val tok = tokens[cursor + i]
            val ch = lowerWord[prefix.length + i]
            if (!tokenMatchesChar(tok, ch, groups)) return false
        }
        return true
    }

    private fun autoAdvanceSingles(): MergedEnglishSpellSession {
        var cur = cursor
        val sb = StringBuilder(resolved)
        var upper = uppercase
        while (cur < tokens.size) {
            val tok = tokens[cur]
            if (tok in groups) break
            val ch = tok.firstOrNull() ?: break
            sb.append(if (upper && ch.isLowerCase()) ch.uppercaseChar() else ch)
            upper = false
            cur++
        }
        return copy(resolved = sb.toString(), cursor = cur, uppercase = upper)
    }

    companion object {
        internal val GROUP_CHOICES: Map<String, List<Char>> = mapOf(
            "qw" to listOf('q', 'w'),
            "er" to listOf('e', 'r'),
            "ty" to listOf('t', 'y'),
            "ui" to listOf('u', 'i'),
            "op" to listOf('o', 'p'),
            "as" to listOf('a', 's'),
            "df" to listOf('d', 'f'),
            "gh" to listOf('g', 'h'),
            "jk" to listOf('j', 'k'),
            "zx" to listOf('z', 'x'),
            "cv" to listOf('c', 'v'),
            "bn" to listOf('b', 'n'),
        )

        private val RAW_TOKEN_TO_GROUP: Map<Char, String> = mapOf(
            'Q' to "qw",
            'E' to "er",
            'T' to "ty",
            'U' to "ui",
            'O' to "op",
            'A' to "as",
            'D' to "df",
            'G' to "gh",
            'J' to "jk",
            'Z' to "zx",
            'C' to "cv",
            'B' to "bn",
        )

        fun buildGroupMap(activeGroups: List<String>): Map<String, List<Char>> {
            if (activeGroups.isEmpty()) return GROUP_CHOICES
            val out = LinkedHashMap<String, List<Char>>(activeGroups.size)
            for (g in activeGroups) {
                val lower = g.lowercase()
                if (lower.length > 1 && lower.all { it in 'a'..'z' }) {
                    out[lower] = lower.toList()
                }
            }
            return out.ifEmpty { GROUP_CHOICES }
        }

        fun tokenMatchesChar(
            tok: String,
            lowerChar: Char,
            groups: Map<String, List<Char>> = GROUP_CHOICES,
        ): Boolean {
            val group = groups[tok]
            return if (group != null) lowerChar in group else tok.lowercase() == lowerChar.toString()
        }

        fun fromRawInput(
            rawInput: String,
            activeGroups: List<String> = emptyList(),
            lowercaseMerged: Boolean = false,
        ): MergedEnglishSpellSession {
            val groupMap = buildGroupMap(activeGroups)
            val byUpperFirst = HashMap<Char, String>(groupMap.size)
            val byLowerFirst = HashMap<Char, String>(groupMap.size)
            for (g in groupMap.keys) {
                val first = g.first()
                byLowerFirst[first] = g
                byUpperFirst[first.uppercaseChar()] = g
            }
            // 自建合并键布局（如 14 键加分号）的 Rime 编码用小写首字母代表合并键（例如 e=er, b=bn, t=ty, u=ui）；
            // 内置 14 键用大写首字母（E/B/T/U）代表合并键、小写代表侧滑精确字母。
            val allLower = rawInput.none { it in 'A'..'Z' }
            val expandLower = lowercaseMerged || allLower
            val tokens = ArrayList<String>(rawInput.length)
            for (ch in rawInput) {
                if (ch == '\'' || ch == ' ') continue
                val group = byUpperFirst[ch] ?: if (expandLower) byLowerFirst[ch] else null
                when {
                    group != null -> tokens.add(group)
                    ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' -> tokens.add(ch.toString())
                }
            }
            return MergedEnglishSpellSession(
                tokens = tokens,
                groups = groupMap,
                lowercaseMerged = expandLower,
            ).autoAdvanceSingles()
        }

        internal fun normalizeVirtualKey(
            key: String,
            groups: Map<String, List<Char>> = GROUP_CHOICES,
            lowercaseMerged: Boolean = false,
        ): String? {
            if (key.isEmpty()) return null
            val lower = key.lowercase()
            if (lower in groups) return lower
            if (key.length == 1) {
                val ch = key[0]
                if (lowercaseMerged && ch in 'a'..'z') {
                    groups.keys.firstOrNull { it.first() == ch }?.let { return it }
                }
                if (ch in 'A'..'Z') {
                    groups.keys.firstOrNull { it.first().uppercaseChar() == ch }?.let { return it }
                }
                if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9') {
                    return ch.toString()
                }
            }
            return null
        }
    }
}

/**
 * 14 键 EN 拼选实时词条建议索引：
 * 合并用户自学习英文词（`cyime_en_memory.txt`，热重载）+ 常用技术词 + 内置标准英语词表（`cyime_english.dict.yaml`），
 * 根据当前「已选定前缀 + 尚未逐一拆分的剩余 14 键」即时筛选建议词，命中即可一键上屏不必逐位点完。
 */
internal object MergedEnglishSuggestionIndex {
    data class WordEntry(val text: String, val lower: String, val weight: Int)

    private val BUILTIN_TERMS = listOf(
        "WireGuard", "OpenSSH", "Tailscale", "GitHub", "Docker", "Linux",
        "HTTPS", "HTTP", "SSH", "key", "VPN", "DNS", "TCP", "UDP", "API", "git",
    )

    @Volatile private var baseLoaded = false
    @Volatile private var baseWords: List<WordEntry> = emptyList()
    @Volatile private var userPath: String = ""
    @Volatile private var userMtime: Long = -1L
    @Volatile private var userSize: Long = -1L
    @Volatile private var userWords: List<WordEntry> = emptyList()

    fun ensureLoaded(context: Context) {
        val rimeDir = runCatching { SchemaManager.getRimeDir(context) }.getOrNull()
        if (!baseLoaded) {
            synchronized(this) {
                if (!baseLoaded) {
                    val map = LinkedHashMap<String, WordEntry>(12000)
                    BUILTIN_TERMS.forEach { term ->
                        val lower = term.lowercase()
                        map[lower] = WordEntry(term, lower, 100000)
                    }
                    val stream = rimeDir?.let { File(it, "cyime_english.dict.yaml").takeIf(File::isFile)?.inputStream() }
                        ?: runCatching { context.assets.open("rime_ice/cyime_english.dict.yaml") }.getOrNull()
                    if (stream != null) {
                        runCatching {
                            stream.bufferedReader().useLines { lines ->
                                var body = false
                                for (raw in lines) {
                                    val line = raw.trimEnd('\r')
                                    if (!body) {
                                        if (line == "...") body = true
                                        continue
                                    }
                                    if (line.isEmpty() || line.startsWith("#")) continue
                                    val tab = line.indexOf('\t')
                                    if (tab <= 0) continue
                                    val tab2 = line.indexOf('\t', tab + 1)
                                    val text = line.substring(0, tab)
                                    val code = if (tab2 > 0) line.substring(tab + 1, tab2) else line.substring(tab + 1)
                                    val lower = text.lowercase()
                                    if (text.length < 2 || text.length > 24 || lower != code) continue
                                    if (!text.all { it in 'a'..'z' || it in 'A'..'Z' }) continue
                                    val weight = if (tab2 > 0) line.substring(tab2 + 1).trim().toIntOrNull() ?: 1 else 1
                                    val prev = map[lower]
                                    if (prev == null || weight > prev.weight) {
                                        map[lower] = WordEntry(text, lower, weight)
                                    }
                                }
                            }
                        }
                    }
                    baseWords = map.values.sortedByDescending { it.weight }
                    baseLoaded = true
                }
            }
        }
        if (rimeDir != null) refreshUserWords(rimeDir)
    }

    internal fun refreshUserWords(rimeDir: File) {
        val file = File(rimeDir, EnglishWordMemory.FILE_NAME)
        val path = file.absolutePath
        if (!file.isFile) {
            if (userWords.isNotEmpty() || userPath != path) {
                userPath = path
                userMtime = -1L
                userSize = -1L
                userWords = emptyList()
            }
            return
        }
        val mtime = file.lastModified()
        val size = file.length()
        if (userPath == path && userMtime == mtime && userSize == size) return
        val loaded = runCatching {
            val seen = HashSet<String>()
            val out = ArrayList<WordEntry>()
            val lines = file.readLines()
            for (i in lines.lastIndex downTo 0) {
                val text = lines[i].trim()
                if (text.length < 2 || text.length > 40) continue
                val lower = text.lowercase()
                if (seen.add(lower)) {
                    out.add(WordEntry(text, lower, 200000 + i))
                }
            }
            out
        }.getOrDefault(emptyList())
        userPath = path
        userMtime = mtime
        userSize = size
        userWords = loaded
    }

    fun suggest(session: MergedEnglishSpellSession, limit: Int = 14): List<String> =
        suggestFrom(session, userWords, baseWords, limit)

    internal fun suggestFrom(
        session: MergedEnglishSpellSession,
        userEntries: List<WordEntry>,
        dictEntries: List<WordEntry>,
        limit: Int = 14,
    ): List<String> {
        if (session.tokens.isEmpty() && session.resolved.isEmpty()) return emptyList()
        val targetLen = session.tokens.size
        val resolvedLower = session.resolved.lowercase()
        val seen = LinkedHashSet<String>()
        val exact = ArrayList<Pair<String, Int>>()
        val comp = ArrayList<Pair<String, Int>>()

        fun consider(entry: WordEntry, baseBoost: Int) {
            if (!session.matchesRemainingTokens(entry.lower)) return
            val isExact = entry.lower.length == targetLen
            val score = baseBoost + entry.weight - if (!isExact) (entry.lower.length - targetLen) * 150 else 0
            if (isExact) exact.add(entry.text to score) else comp.add(entry.text to score)
        }

        userEntries.forEach { consider(it, 500000) }
        dictEntries.forEach { consider(it, 0) }

        exact.sortByDescending { it.second }
        comp.sortByDescending { it.second }

        val out = ArrayList<String>(limit)
        fun push(list: List<Pair<String, Int>>) {
            for ((word, _) in list) {
                if (out.size >= limit) break
                val lower = word.lowercase()
                if (lower == resolvedLower && session.isComplete) continue
                if (seen.add(lower)) out.add(word)
            }
        }
        push(exact)
        push(comp)
        return out
    }
}

@Composable
internal fun MergedEnglishSpellBar(
    session: MergedEnglishSpellSession,
    suggestions: List<String>,
    visuals: CandidateBarVisuals,
    onPickLetter: (Char) -> Unit,
    onToggleUppercase: () -> Unit,
    onCommitWord: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillBg = if (visuals.isDarkTheme) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val accentBg = visuals.accentColor.copy(alpha = if (visuals.isDarkTheme) 0.28f else 0.18f)
    val choices = session.currentChoices()
    val commitOptions = session.commitCandidates()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(pillBg)
                .clickable(onClick = onCancel)
                .testTag("en-spell-cancel"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "退出英文拼选",
                tint = visuals.textColor,
                modifier = Modifier.size(18.dp),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (choices != null) {
                val preview = buildString {
                    append(session.resolved)
                    append("_")
                    val after = (session.remainingCount - 1).coerceAtLeast(0)
                    if (after > 0) append("+$after")
                }
                Text(
                    text = preview,
                    color = visuals.selectedTextColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                choices.forEach { ch ->
                    Box(
                        modifier = Modifier
                            .widthIn(min = 44.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accentBg)
                            .border(1.dp, visuals.accentColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable { onPickLetter(ch) }
                            .padding(horizontal = 12.dp)
                            .testTag("en-spell-choice-$ch"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = ch.toString(),
                            color = visuals.selectedTextColor,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
                if (session.resolved.length >= 2) {
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(pillBg)
                            .clickable { onCommitWord(session.resolved) }
                            .padding(horizontal = 10.dp)
                            .testTag("en-spell-commit-partial"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${session.resolved} ✓",
                            color = visuals.textColor,
                            fontSize = 13.sp,
                            maxLines = 1,
                        )
                    }
                }
                suggestions.take(4).forEach { word ->
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(pillBg)
                            .clickable { onCommitWord(word) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = word,
                            color = visuals.textColor,
                            fontSize = 14.sp,
                            maxLines = 1,
                        )
                    }
                }
            } else if (commitOptions.isNotEmpty()) {
                commitOptions.forEachIndexed { idx, word ->
                    val primary = idx == 0
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (primary) accentBg else pillBg)
                            .then(
                                if (primary) Modifier.border(
                                    1.dp,
                                    visuals.accentColor.copy(alpha = 0.5f),
                                    RoundedCornerShape(10.dp),
                                ) else Modifier
                            )
                            .clickable { onCommitWord(word) }
                            .padding(horizontal = 12.dp)
                            .testTag(if (primary) "en-spell-commit-primary" else "en-spell-commit-$idx"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (primary) "$word ✓" else word,
                            color = if (primary) visuals.selectedTextColor else visuals.textColor,
                            fontSize = 15.sp,
                            fontWeight = if (primary) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
                suggestions.take(4).forEach { word ->
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(pillBg)
                            .clickable { onCommitWord(word) }
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = word,
                            color = visuals.textColor,
                            fontSize = 14.sp,
                            maxLines = 1,
                        )
                    }
                }
            } else {
                Text(
                    text = "EN · 点击下方 14 键拼词",
                    color = visuals.textColor.copy(alpha = 0.72f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (session.uppercase) accentBg else pillBg)
                .clickable(onClick = onToggleUppercase)
                .padding(horizontal = 10.dp)
                .testTag("en-spell-case"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (session.uppercase) "AA" else "Aa",
                color = if (session.uppercase) visuals.selectedTextColor else visuals.textColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

package com.kingzcheung.xime.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

/**
 * 14 键逐字母拼选英文单词会话（EN 模式）：
 * - 用户在 14 键双拼/全拼下打完一串按键（如 `TmUZ`），若词库里没有该词（如 Linux 命令 `tmux`/`rsync`/`systemctl`），
 *   点候选栏的「EN」进入逐字母拼选；
 * - 遇到合并键（如 `TY`）展示 `[ t ] [ y ]` 两个按钮，单字母键（`l`、`m` 或侧滑精确字母）自动填入并跳过；
 * - 也可以在 EN 模式下继续点 14 键追加字母或退格修改；
 * - 拼完后点击候选词（或按空格/回车）直接上屏，并永久写入 `cyime_en_memory.txt`，下次打 14 键自动弹出与联想补全。
 */
internal data class MergedEnglishSpellSession(
    val tokens: List<String>,
    val resolved: String = "",
    val cursor: Int = 0,
    val uppercase: Boolean = false,
) {
    val isComplete: Boolean get() = cursor >= tokens.size
    val remainingCount: Int get() = (tokens.size - cursor).coerceAtLeast(0)

    fun currentChoices(): List<Char>? {
        val tok = tokens.getOrNull(cursor) ?: return null
        val pair = GROUP_CHOICES[tok] ?: return null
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
        val token = normalizeVirtualKey(key) ?: return null
        val updated = copy(tokens = tokens + token)
        return updated.autoAdvanceSingles()
    }

    /**
     * 退格：
     * - 若当前正停在某个未选定的合并键（cursor < tokens.size 且未到末尾）：
     *   若已解析部分不为空，先撤销上一个已选字母（若是单字母则直接删除该 token，若是合并键则退回重选）；
     *   若尚未选任何字母（resolved 为空），则删掉当前未选定的 token。
     * - 若已全部解析完（isComplete）：撤销最后一个字母（单字母删掉，合并键退回重选）。
     * - 当 tokens 为空时返回 null（退出 EN 模式）。
     */
    fun backspace(): MergedEnglishSpellSession? {
        if (tokens.isEmpty()) return null
        // 停在末尾刚追加的未选定合并键上（如拼完 tmux 后误触了 QW）：直接删掉这个未选定 token
        if (!isComplete && cursor == tokens.lastIndex && resolved.length == cursor && tokens.size > 1) {
            val trimmed = tokens.dropLast(1)
            return copy(tokens = trimmed, cursor = trimmed.size.coerceAtMost(resolved.length))
        }
        if (resolved.isNotEmpty() && cursor > 0) {
            val prevIdx = cursor - 1
            val prevToken = tokens.getOrNull(prevIdx)
            val newResolved = resolved.dropLast(1)
            return if (prevToken != null && prevToken in GROUP_CHOICES) {
                copy(resolved = newResolved, cursor = prevIdx, uppercase = false)
            } else {
                val nextTokens = tokens.toMutableList().apply { removeAt(prevIdx) }
                if (nextTokens.isEmpty()) null
                else copy(tokens = nextTokens, resolved = newResolved, cursor = prevIdx, uppercase = false)
            }
        }
        // resolved 为空且还有未选定 token：删掉当前 token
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

    private fun autoAdvanceSingles(): MergedEnglishSpellSession {
        var cur = cursor
        val sb = StringBuilder(resolved)
        var upper = uppercase
        while (cur < tokens.size) {
            val tok = tokens[cur]
            if (tok in GROUP_CHOICES) break
            val ch = tok.firstOrNull() ?: break
            sb.append(if (upper && ch.isLowerCase()) ch.uppercaseChar() else ch)
            upper = false
            cur++
        }
        return copy(resolved = sb.toString(), cursor = cur, uppercase = upper)
    }

    companion object {
        private val GROUP_CHOICES: Map<String, List<Char>> = mapOf(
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

        fun fromRawInput(rawInput: String): MergedEnglishSpellSession {
            val tokens = ArrayList<String>(rawInput.length)
            for (ch in rawInput) {
                if (ch == '\'' || ch == ' ') continue
                val group = RAW_TOKEN_TO_GROUP[ch]
                when {
                    group != null -> tokens.add(group)
                    ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' -> tokens.add(ch.toString())
                }
            }
            return MergedEnglishSpellSession(tokens = tokens).autoAdvanceSingles()
        }

        internal fun normalizeVirtualKey(key: String): String? {
            if (key.isEmpty()) return null
            val lower = key.lowercase()
            if (lower in GROUP_CHOICES) return lower
            if (key.length == 1) {
                val ch = key[0]
                if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9') {
                    return ch.toString()
                }
            }
            return null
        }
    }
}

@Composable
internal fun MergedEnglishSpellBar(
    session: MergedEnglishSpellSession,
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
        // 左侧退出按钮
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

        // 中间区域：未选完时展示「已拼前缀 + 两个大字母按钮」，选完时展示「词 ✓ / 首大写 / 全大写」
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
                            .widthIn(min = 48.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accentBg)
                            .border(1.dp, visuals.accentColor.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .clickable { onPickLetter(ch) }
                            .padding(horizontal = 14.dp)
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

        // 右侧 Aa 大小写切换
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

package com.kingzcheung.xime.service

import android.content.Context
import com.kingzcheung.xime.settings.SettingsPreferences

/**
 * Titan 2 符号候选栏语言/半全角模式：
 * - [MIXED]（默认 · 混）：最常用英文半角符号（`# ~ / - >`）与高频中文标点混排在第一页，其余常用中英符号依次接续；
 * - [ASCII]（英）：纯英文半角符号（Linux 命令/代码优先）；
 * - [CHINESE]（中）：纯中文全角标点符号。
 * 在符号候选栏弹出时，轻按 Shift（或点击左侧模式标签）可循环切换：混 → 英 → 中 → 混。
 */
internal enum class TitanSymbolMode(val badge: String) {
    MIXED("混"),
    ASCII("英"),
    CHINESE("中");

    fun next(): TitanSymbolMode = when (this) {
        MIXED -> ASCII
        ASCII -> CHINESE
        CHINESE -> MIXED
    }
}

/**
 * Titan 2 符号使用频次持久化（存在 SharedPreferences，跨重启保留，无痕模式下不写入）：
 * 每次选中符号计数 +1；打开符号栏或切换模式时按使用频次稳定降序重排，常用符号自动靠前。
 */
internal object TitanSymbolUsageStore {
    private const val PREF_KEY = "renyi_titan_symbol_usage_v1"

    fun parse(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, Int>()
        raw.lineSequence().forEach { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) return@forEach
            val sym = line.substring(0, tab)
            val count = line.substring(tab + 1).toIntOrNull() ?: return@forEach
            if (sym.isNotEmpty() && count > 0) out[sym] = count
        }
        return out
    }

    fun serialize(counts: Map<String, Int>): String =
        counts.entries
            .filter { it.key.isNotEmpty() && it.value > 0 }
            .sortedByDescending { it.value }
            .take(128)
            .joinToString("\n") { "${it.key}\t${it.value}" }

    fun load(context: Context): Map<String, Int> =
        parse(SettingsPreferences.getPrefsPublic(context).getString(PREF_KEY, null))

    fun record(context: Context, symbol: String) {
        if (symbol.isEmpty() || com.kingzcheung.xime.settings.IncognitoState.active) return
        val prefs = SettingsPreferences.getPrefsPublic(context)
        val counts = parse(prefs.getString(PREF_KEY, null)).toMutableMap()
        counts[symbol] = (counts[symbol] ?: 0) + 1
        prefs.edit().putString(PREF_KEY, serialize(counts)).apply()
    }
}

/**
 * Titan 2 固定候选栏单行符号选择器：
 * 复用原有 48dp 常驻候选栏（不改变输入框高度），默认高亮第 1 个符号，
 * 支持数字键 1–9 直接选、空格/回车选高亮项、Tab / Shift+Tab / u / i / 方向键翻页、
 * 轻按 Shift 切换「混 / 英 / 中」、Fn / SYM / Esc / 退格关闭，并按个人使用频次自动排序。
 */
internal data class TitanSymbolPickerState(
    val active: Boolean = false,
    val page: Int = 0,
    val highlightIndex: Int = 0,
    val mode: TitanSymbolMode = TitanSymbolMode.MIXED,
    val usageCounts: Map<String, Int> = emptyMap(),
) {
    val pages: List<List<String>>
        get() = buildPages(mode, usageCounts)

    val pageCount: Int get() = pages.size
    val pageItems: List<String> get() = if (active) pages.getOrElse(page) { emptyList() } else emptyList()
    val hasPrevPage: Boolean get() = active && page > 0
    val hasNextPage: Boolean get() = active && page < pageCount - 1
    val highlightedSymbol: String? get() = pageItems.getOrNull(highlightIndex)

    fun open(ascii: Boolean, usageCounts: Map<String, Int> = this.usageCounts): TitanSymbolPickerState =
        TitanSymbolPickerState(
            active = true,
            page = 0,
            highlightIndex = 0,
            mode = if (ascii) TitanSymbolMode.ASCII else TitanSymbolMode.MIXED,
            usageCounts = usageCounts,
        )

    fun close(): TitanSymbolPickerState = TitanSymbolPickerState(usageCounts = usageCounts)

    fun toggle(ascii: Boolean, usageCounts: Map<String, Int> = this.usageCounts): TitanSymbolPickerState =
        if (active) close() else open(ascii, usageCounts)

    fun cycleMode(usageCounts: Map<String, Int> = this.usageCounts): TitanSymbolPickerState =
        if (!active) this else copy(
            mode = mode.next(),
            page = 0,
            highlightIndex = 0,
            usageCounts = usageCounts,
        )

    fun pageBy(delta: Int, wrap: Boolean = false): TitanSymbolPickerState {
        if (!active || delta == 0 || pageCount <= 0) return this
        val next = if (wrap) Math.floorMod(page + delta, pageCount) else (page + delta).coerceIn(0, pageCount - 1)
        return if (next == page) this else copy(page = next, highlightIndex = 0)
    }

    fun moveHighlight(delta: Int): TitanSymbolPickerState {
        if (!active || delta == 0) return this
        val items = pageItems
        if (items.isEmpty()) return this
        val nextIndex = highlightIndex + delta
        return when {
            nextIndex in items.indices -> copy(highlightIndex = nextIndex)
            nextIndex >= items.size && hasNextPage -> copy(page = page + 1, highlightIndex = 0)
            nextIndex < 0 && hasPrevPage -> {
                val prevPage = page - 1
                copy(page = prevPage, highlightIndex = (pages[prevPage].size - 1).coerceAtLeast(0))
            }
            else -> this
        }
    }

    fun pickIndex(index: Int): Pair<String?, TitanSymbolPickerState> {
        val sym = pageItems.getOrNull(index) ?: return null to this
        return sym to close()
    }

    fun pickDigit(digit: Int): Pair<String?, TitanSymbolPickerState> =
        if (digit in 1..PAGE_SIZE) pickIndex(digit - 1) else null to this

    fun pickHighlighted(): Pair<String?, TitanSymbolPickerState> = pickIndex(highlightIndex)

    companion object {
        const val PAGE_SIZE = 9

        /** 默认混排池：按 Kevin 指定的第一页顺序 `1:， 2:。 3:- 4:~ 5:/ 6:\ 7:* 8:> 9:！`，`#` 放第二页，后续自动按使用频次重排。 */
        val MIXED_SYMBOLS: List<String> = listOf(
            // Page 1: 1 ， 2 。 3 - 4 ~ 5 / 6 \ 7 * 8 > 9 ！
            "，", "。", "-", "~", "/", "\\", "*", ">", "！",
            // Page 2: Linux/代码高频半角符号与中文问号
            "？", "#", "_", "|", "<", "=", "+", "$", "@",
            // Page 3: 括号、引号与常见半角标点
            "(", ")", "[", "]", "{", "}", ":", ";", "`",
            // Page 4: 其余常用半角符号
            "\"", "'", ",", ".", "?", "!", "%", "&", "^",
            // Page 5: 中文标点与括号
            "、", "：", "；", "“", "”", "（", "）", "「", "」",
            // Page 6: 书名号与特殊符号
            "《", "》", "【", "】", "——", "…", "·", "～", "￥",
            "°", "±", "×", "÷",
        )

        /** 纯英文半角符号池（Linux 命令与代码优先）。 */
        val ASCII_SYMBOLS: List<String> = listOf(
            "-", "~", "/", "\\", "*", ">", "_", "|", "#",
            "<", ".", ",", ":", ";", "=", "+", "@", "$",
            "(", ")", "[", "]", "{", "}", "\"", "'", "`",
            "?", "!", "%", "&", "^",
        )

        /** 纯中文全角符号池。 */
        val CHINESE_SYMBOLS: List<String> = listOf(
            "，", "。", "？", "！", "、", "：", "；", "“", "”",
            "（", "）", "「", "」", "《", "》", "【", "】", "——",
            "…", "·", "～", "￥", "『", "』", "°", "±", "×", "÷",
        )

        fun buildPages(mode: TitanSymbolMode, usageCounts: Map<String, Int>): List<List<String>> {
            val base = when (mode) {
                TitanSymbolMode.MIXED -> MIXED_SYMBOLS
                TitanSymbolMode.ASCII -> ASCII_SYMBOLS
                TitanSymbolMode.CHINESE -> CHINESE_SYMBOLS
            }
            val ordered = if (usageCounts.isEmpty()) base
            else base.withIndex()
                .sortedWith(compareByDescending<IndexedValue<String>> { usageCounts[it.value] ?: 0 }.thenBy { it.index })
                .map { it.value }
            return ordered.chunked(PAGE_SIZE)
        }
    }
}

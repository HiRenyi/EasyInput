package com.kingzcheung.xime.service

/**
 * Titan 2 固定候选栏单行符号选择器：
 * 复用原有 48dp 常驻候选栏（不改变输入框高度），默认高亮第 1 个符号，
 * 支持数字键 1–9 直接选、空格/回车选高亮项、方向键/翻页键/触控箭头翻页、Fn/SYM/Esc/退格关闭。
 */
internal data class TitanSymbolPickerState(
    val active: Boolean = false,
    val page: Int = 0,
    val highlightIndex: Int = 0,
    val ascii: Boolean = false,
) {
    val pages: List<List<String>>
        get() = if (ascii) ASCII_PAGES else CHINESE_PAGES

    val pageCount: Int get() = pages.size
    val pageItems: List<String> get() = if (active) pages.getOrElse(page) { emptyList() } else emptyList()
    val hasPrevPage: Boolean get() = active && page > 0
    val hasNextPage: Boolean get() = active && page < pageCount - 1
    val highlightedSymbol: String? get() = pageItems.getOrNull(highlightIndex)

    fun open(ascii: Boolean): TitanSymbolPickerState =
        TitanSymbolPickerState(active = true, page = 0, highlightIndex = 0, ascii = ascii)

    fun close(): TitanSymbolPickerState = TitanSymbolPickerState()

    fun toggle(ascii: Boolean): TitanSymbolPickerState = if (active) close() else open(ascii)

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

        val CHINESE_PAGES: List<List<String>> = listOf(
            listOf("，", "。", "？", "！", "、", "：", "；", "“", "”"),
            listOf("（", "）", "「", "」", "《", "》", "【", "】", "——"),
            listOf("…", "·", "～", "￥", "@", "#", "%", "&", "*"),
            listOf("-", "_", "+", "=", "/", "\\", "|", "~", "^"),
            listOf("(", ")", "[", "]", "{", "}", "<", ">", "'"),
            listOf("\"", "`", "$", "€", "£", "°", "±", "×", "÷"),
        )

        val ASCII_PAGES: List<List<String>> = listOf(
            listOf(",", ".", "?", "!", ":", ";", "\"", "'", "-"),
            listOf("_", "/", "\\", "(", ")", "[", "]", "{", "}"),
            listOf("@", "#", "$", "%", "^", "&", "*", "+", "="),
            listOf("<", ">", "|", "~", "`", "，", "。", "「", "」"),
            listOf("（", "）", "《", "》", "【", "】", "、", "：", "；"),
            listOf("“", "”", "——", "…", "·", "￥", "°", "×", "÷"),
        )
    }
}

package com.kingzcheung.xime.settings

import com.kingzcheung.xime.keyboard.GestureAction

/**
 * 合并键布局（14/17/18 键、自建的双字母布局）共用的角标规则，按键的读顺序排（用户 10-30：各布局要统一）：
 * 前 10 个键上方 1-0、下方 + @ # / % - _ * （ ）；其余的键上方依次是 、：！？…，下方依次是 ……～《》…。
 * 14 键正好是 [FourteenKeySymbols] 那张表。印什么上屏什么，空串表示这一格没有符号。
 */
internal object MergedKeySymbols {
    private val digitUp = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "0")
    // Kevin 定制顺序（1-0 下方直接放高频中英混输符号，半角符号在中文双拼下原样半角上屏）：
    // 1:， 2:。 3:- 4:~ 5:/ 6:\ 7:* 8:> 9:！ 0:？
    private val digitDown = listOf("，", "。", "-", "~", "/", "\\", "*", ">", "！", "？")
    // 第三排起（14 键 zx/cv/bn/m 上方依次为 " @ # %，下方依次为 _ 【 】 ……）；其余供 17/18 键及自建多键布局使用。
    private val restUp = listOf("\"", "@", "#", "%", "、", "：", "；", "·", "¥", "——", "「", "」", "『", "』", "$", "€")
    private val restDown = listOf("_", "【", "】", "……", "（", "）", "&", "=", "《", "》", "[", "]", "'", "+", "|", "`")

    const val SEMICOLON_KEY = ";"
    const val SEMICOLON_UP = ":"
    const val SEMICOLON_DOWN = "|"

    private fun table(keys: List<String>, digits: List<String>, rest: List<String>, semicolon: String): Map<String, String> {
        var letterIndex = 0
        return buildMap(keys.size) {
            for (key in keys) {
                if (key == SEMICOLON_KEY) {
                    put(key, semicolon)
                } else {
                    val value = if (letterIndex < digits.size) digits[letterIndex] else rest.getOrElse(letterIndex - digits.size) { "" }
                    put(key, value)
                    letterIndex++
                }
            }
        }
    }
    fun up(keys: List<String>): Map<String, String> = table(keys, digitUp, restUp, SEMICOLON_UP)
    fun down(keys: List<String>): Map<String, String> = table(keys, digitDown, restDown, SEMICOLON_DOWN)

    /** 键 id 原样返回；Shift 或分体拆开的单个字母返回它所在的合并键（w → qw）；不是字母键的原样返回。 */
    fun ownerOf(keys: List<String>, key: String): String =
        if (key in keys) key else keys.firstOrNull { key.length == 1 && key in it } ?: key

    /** 设置页的修改 > xime.custom.yaml 里给这个键写的 swipe_up/swipe_down > 预设。不是这个布局的字母键原样返回。 */
    fun apply(keys: List<String>, key: String, original: KeyGestureConfig?, overrides: Map<String, String>): KeyGestureConfig? {
        if (key !in keys) return original
        fun gesture(direction: String, preset: String, configured: GestureDef?): GestureDef {
            val override = overrides["$direction.$key"]
            if (override == null && configured != null) return configured
            val value = override ?: preset
            return GestureDef(label = value, value = value,
                display = if (direction == "up") original?.swipeUp?.display ?: DisplayMode.BOTH else DisplayMode.BOTH,
                action = if (value.isEmpty()) GestureAction.NONE else GestureAction.COMMIT)
        }
        return (original ?: KeyGestureConfig()).copy(
            swipeUp = gesture("up", up(keys).getValue(key), original?.swipeUp),
            swipeDown = gesture("down", down(keys).getValue(key), original?.swipeDown))
    }
}

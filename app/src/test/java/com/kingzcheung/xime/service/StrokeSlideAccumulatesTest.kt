package com.kingzcheung.xime.service

import com.kingzcheung.xime.rime.AuxCodeSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 12-18 他：「按键与手势」里只开了键上划笔画（没开任何辅助码开关），打拼音后划一笔能筛，再划就「停了没反应」。
 * 原因：每个键进来先 prepareDirect，辅助码开关全关时把会话清掉，第二笔变成新的一笔，永远只剩最后一笔。
 * 这里照 [AuxCodeController.handle] 的顺序走：每笔进来先问要不要清，再加这一笔。
 * （RimeEngine 一加载就要 native 库，控制器整个跑不起来，只能这样测它的判断。）
 */
class StrokeSlideAccumulatesTest {

    /** 辅助码开关全关、布局能用笔画（26 键 / 14 键 / 九键拼音都是）时，连着划 [strokes]。 */
    private fun drawWithAuxOff(input: String, strokes: String, layoutAllowsStrokes: Boolean = true): AuxCodeSession {
        val session = AuxCodeSession()
        for (stroke in strokes) {
            if (AuxCodeController.dropsWhenAuxOff(session, open = false, padOpen = false, layoutAllowsStrokes)) session.reset()
            session.drawStroke(input, stroke)
        }
        return session
    }

    @Test
    fun `slid strokes add up when no aux code switch is on`() {
        val session = drawWithAuxOff("shi", "HSP")
        assertEquals("^\tHSP", session.spec { it })
    }

    @Test
    fun `changing pinyin clears previous first character strokes`() {
        val session = AuxCodeSession()
        session.drawStroke("shi", 'H')
        // 按键进入前先保留，输入变化后才清掉这组条件。
        assertFalse(AuxCodeController.dropsWhenAuxOff(session, open = false, padOpen = false, strokeFilterAvailable = true))
        session.prune("shijian")
        session.drawStroke("shijian", 'S')
        assertEquals("^\tS", session.spec { it })
    }

    @Test
    fun `aux pad or shape codes left over after the switches go off are still cleared`() {
        val open = AuxCodeSession().apply { toggle("shi"); add('H') }
        assertTrue(AuxCodeController.dropsWhenAuxOff(open, open = true, padOpen = true, strokeFilterAvailable = true))
        val shape = AuxCodeSession().apply { toggle("shi"); add('l'); close() }
        assertTrue(AuxCodeController.dropsWhenAuxOff(shape, open = false, padOpen = false, strokeFilterAvailable = true))
        val tone = AuxCodeSession().apply { toggle("shi"); add('4'); close() }
        assertTrue(AuxCodeController.dropsWhenAuxOff(tone, open = false, padOpen = false, strokeFilterAvailable = true))
    }

    @Test
    fun `strokes go when the layout cannot filter by strokes`() {
        // 英文、不支持辅助码的布局：照旧清掉。
        assertEquals("^\tP", drawWithAuxOff("shi", "HSP", layoutAllowsStrokes = false).spec { it })
    }
}

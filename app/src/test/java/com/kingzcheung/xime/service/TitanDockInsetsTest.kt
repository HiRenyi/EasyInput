package com.kingzcheung.xime.service

import org.junit.Assert.assertEquals
import org.junit.Test

class TitanDockInsetsTest {
    @Test fun firstFrameWithGestureAndThreeButtonNavigation() {
        for (nav in listOf(0, 24, 48, 144)) {
            assertEquals(1600 - nav - 312, titanDockTopPx(1600, nav, 3f, true, true, null, null, null))
        }
    }

    @Test fun persistentCandidateBarKeepsFixedTopWithoutPreeditBounce() {
        fun top(card: Int?, label: Int?) = titanDockTopPx(1800, 144, 3f, true, true, 1476, card, label)
        assertEquals(1476 - 150, top(null, null))
        assertEquals(1326, top(1326, null))
        assertEquals(1326, top(1326, 1220))
        assertEquals(1476 - 150, top(null, 1390))
        assertEquals(1326, top(1326, 700))
    }

    @Test fun floatingCandidatesDoNotResizeAndHiddenRowsLeaveNoGap() {
        assertEquals(1260, titanDockTopPx(1500, 60, 3f, true, false, 1260, 420, 350))
        assertEquals(1500, titanDockTopPx(1500, 60, 3f, false, false, 1260, 420, 350))
        assertEquals(1200, titanDockTopPx(1500, 60, 3f, false, true, null, 1300, 1200))
        assertEquals(0, titanDockTopPx(50, 48, 3f, true, true, null, null, null))
        assertEquals(880 - 60 - 312, titanDockTopPx(880, 60, 3f, true, true, 1260, 1200, 1180))
    }
}

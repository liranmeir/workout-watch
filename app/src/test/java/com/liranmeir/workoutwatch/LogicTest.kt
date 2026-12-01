package com.liranmeir.workoutwatch

import org.junit.Assert.assertEquals
import org.junit.Test

class LogicTest {
    @Test fun clock() {
        assertEquals("0:00", fmtClock(0))
        assertEquals("1:05", fmtClock(65))
        assertEquals("0:00", fmtClock(-3))
    }

    @Test fun weightFormatting() {
        assertEquals("45", fmtWeight(45.0))
        assertEquals("47.5", fmtWeight(47.5))
        assertEquals("–", fmtWeight(null))
    }

    @Test fun weightBumps() {
        assertEquals(50.0, bumpWeight(47.5, true), 0.0)
        assertEquals(45.0, bumpWeight(47.5, false), 0.0)
        assertEquals(11.0, bumpWeight(10.0, true), 0.0)
        assertEquals(9.0, bumpWeight(10.0, false), 0.0)
        // crossing 20 going down uses the light step
        assertEquals(19.0, bumpWeight(20.0, false), 0.0)
        assertEquals(0.0, bumpWeight(0.5, false), 0.0)
        assertEquals(1.0, bumpWeight(null, true), 0.0)
    }

    @Test fun nextUndoneSkipsDoneAndWrapsToSkipped() {
        val done = listOf(true, false, true, false)
        assertEquals(3, nextUndone(done, 2))
        assertEquals(1, nextUndone(listOf(true, false, true, true), 2))
        assertEquals(-1, nextUndone(listOf(true, true), 0))
        assertEquals(0, nextUndone(listOf(false, true), 1))
    }

    @Test fun subtitles() {
        assertEquals("סט 2/3 · 8–10", stepSubtitle(2, 3, "8–10", false))
        assertEquals("סט 1/2", stepSubtitle(1, 2, " ", false))
        assertEquals("×10", stepSubtitle(1, 1, "×10", true))
    }
}

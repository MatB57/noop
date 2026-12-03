package com.noop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrendsSleepWeekTest {
    @Test
    fun seriesCoversSevenConsecutiveDaysOldestToNewest() {
        val perf = mapOf("2026-02-28" to 80.0, "2026-03-02" to 91.0)
        val s = weeklySleepPerfSeries("2026-03-02", perf)
        assertEquals(
            listOf("2026-02-24", "2026-02-25", "2026-02-26", "2026-02-27", "2026-02-28", "2026-03-01", "2026-03-02"),
            s.map { it.first },
        )
        assertEquals(80.0, s[4].second!!, 0.0)
        assertEquals(91.0, s[6].second!!, 0.0)
    }

    @Test
    fun missingNightIsAGapNotInterpolated() {
        val gap = weeklySleepPerfSeries("2026-03-02", mapOf("2026-03-02" to 90.0, "2026-02-28" to 60.0))
        assertNull(gap[5].second)
        assertNull(gap[0].second)
    }

    @Test
    fun invalidValuesAndAnchorAreRejected() {
        val perf = mapOf(
            "2026-03-02" to 101.0,
            "2026-03-01" to -1.0,
            "2026-02-28" to Double.NaN,
            "2026-02-27" to Double.POSITIVE_INFINITY,
            "2026-02-26" to 0.0,
            "2026-02-25" to 100.0,
        )
        val s = weeklySleepPerfSeries("2026-03-02", perf).map { it.second }
        assertEquals(listOf(null, 100.0, 0.0, null, null, null, null), s)
        assertEquals(emptyList<Pair<String, Double?>>(), weeklySleepPerfSeries("not-a-date", perf))
    }
}

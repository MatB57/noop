package com.noop.ui

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeriodChartTest {
    private val end = LocalDate.of(2026, 12, 25)
    private fun back(n: Int) = end.minusDays(n.toLong())

    @Test
    fun calendarDaysKeepsGapsAndOrder() {
        val days = calendarDays(mapOf(end to 3.0, back(2) to 1.0, back(9) to 9.0), end, 3)
        assertEquals(listOf(back(2), back(1), end), days.map { it.day })
        assertEquals(listOf(1.0, null, 3.0), days.map { it.value })
    }

    @Test
    fun usualRangeReadsOnlyTheThirtyDaysBeforeTheWindow() {
        val prior = (1..10).associate { back(it) to if (it % 2 == 0) 60.0 else 40.0 }
        val range = usualRange(prior + (end to 500.0) + (back(31) to 500.0), end)!!
        assertEquals(40.0, range.start, 1e-9)
        assertEquals(60.0, range.endInclusive, 1e-9)
        assertNull(usualRange(prior - back(1), end))
    }

    @Test
    fun percentVsPreviousComparesEqualWindowsAndNeedsBothSides() {
        val now = (0..6).associate { back(it) to 110.0 }
        assertEquals(10, percentVsPrevious(now + (7..13).associate { back(it) to 100.0 }, end, 7))
        assertNull(percentVsPrevious(now + (7..8).associate { back(it) to 100.0 }, end, 7))
    }

    @Test
    fun hoursLabelCarriesRoundedMinutes() {
        assertEquals("7:48", hoursLabel(7.8))
        assertEquals("8:00", hoursLabel(7.9999))
        assertEquals("0:03", hoursLabel(0.05))
    }
}

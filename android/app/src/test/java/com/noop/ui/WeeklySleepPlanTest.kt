package com.noop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeeklySleepPlanTest {
    @Test
    fun emptyWeekdaySetMeansEveryDayAndUsesDefaultWake() {
        assertEquals(7 * 60, effectiveSleepPlanWakeMinutes(2, 7 * 60, emptySet(), emptyMap()))
        assertEquals(7 * 60, effectiveSleepPlanWakeMinutes(1, 7 * 60, emptySet(), emptyMap()))
    }

    @Test
    fun disabledDayHasNoPlannedWakeAndEnabledOverrideWins() {
        val weekdays = setOf(2, 3, 4, 5, 6)
        val overrides = mapOf(3 to 8 * 60 + 15)

        assertNull(effectiveSleepPlanWakeMinutes(1, 7 * 60, weekdays, overrides))
        assertEquals(8 * 60 + 15, effectiveSleepPlanWakeMinutes(3, 7 * 60, weekdays, overrides))
        assertEquals(7 * 60, effectiveSleepPlanWakeMinutes(4, 7 * 60, weekdays, overrides))
    }

    @Test
    fun improvedGoalAddsOneHourToTimeInBedAndWrapsAcrossMidnight() {
        assertEquals(23 * 60, suggestedSleepBedtimeMinutes(7 * 60, 8 * 60.0, false))
        assertEquals(22 * 60, suggestedSleepBedtimeMinutes(7 * 60, 8 * 60.0, true))
        assertEquals(23 * 60, suggestedSleepBedtimeMinutes(6 * 60, 7 * 60.0, false))
    }

    @Test
    fun missingOrInvalidNeedDoesNotInventBedtime() {
        assertNull(suggestedSleepBedtimeMinutes(7 * 60, null, false))
        assertNull(suggestedSleepBedtimeMinutes(7 * 60, 0.0, true))
        assertNull(suggestedSleepBedtimeMinutes(7 * 60, Double.NaN, false))
    }
}

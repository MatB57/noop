package com.noop.ui

import com.noop.data.DailyMetric
import com.noop.data.SleepSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #736 (Android twin of SleepOnsetStubTests.swift): the Sleep tab must not draw the night's hypnogram /
 * bedtime from a spurious BRIEF, sleepless pre-onset awake stub that the gap-bridge folded into the
 * main-night group. [isPreOnsetAwakeStub] is the rule that lets [selectNight] skip such a leading stub so
 * the hero's totals exclude it. A genuine first sleep fragment of a biphasic night still contributes
 * to the night. (#555)
 */
class SleepOnsetStubTest {

    private fun block(startTs: Long, endTs: Long, stagesJSON: String?): SleepSession =
        SleepSession(deviceId = "dev", startTs = startTs, endTs = endTs, stagesJSON = stagesJSON)

    /** A brief, all-awake leading block (15 min, 0 asleep) IS a spurious pre-onset stub. */
    @Test
    fun briefAllAwakeIsStub() {
        val b = block(0, 15 * 60, """{"awake":15,"light":0,"deep":0,"rem":0}""")
        assertTrue(isPreOnsetAwakeStub(b))
    }

    /** A short block that already holds real sleep (12 min span, 8 asleep) is NOT a stub. */
    @Test
    fun shortButAsleepIsNotStub() {
        val b = block(0, 12 * 60, """{"awake":4,"light":8,"deep":0,"rem":0}""")
        assertFalse(isPreOnsetAwakeStub(b))
    }

    /** THE #736 SHAPE: a LONG all-awake pre-sleep block (the reporter's 21:41-00:27, ~2h45m, 0 asleep) IS a
     *  stub. A multi-hour lie-in before sleep is not part of the night, so it drops off the displayed bedtime. */
    @Test
    fun longAllAwakePreSleepBlockIsStub() {
        val b = block(0, 165 * 60, """{"awake":165,"light":0,"deep":0,"rem":0}""")
        assertTrue(isPreOnsetAwakeStub(b))
    }

    /** A truly absurd all-day awake block (beyond the cap) is NOT silently swallowed. */
    @Test
    fun beyondCapIsNotStub() {
        val b = block(0, 300 * 60, """{"awake":300,"light":0,"deep":0,"rem":0}""")
        assertFalse(isPreOnsetAwakeStub(b))
    }

    /** A block with no parseable stages but within the cap still reads as a (sleepless) stub. */
    @Test
    fun shortWithNoStagesIsStub() {
        val b = block(0, 10 * 60, null)
        assertTrue(isPreOnsetAwakeStub(b))
    }

    /**
     * A pre-sleep awake stub followed by two sleep blocks. Both sleep blocks contribute to the stage
     * totals, and their gap counts as awake time. The duration-based chart cannot draw that gap.
     */
    @Test
    fun selectNightDropsLeadingStubButKeepsBiphasicNight() {
        // Stub: 21:41-21:55 (14 min), all awake.
        val stubStart = 1_780_000_000L
        val stubEnd = stubStart + 14 * 60
        val stub = block(stubStart, stubEnd,
            """[{"start":$stubStart,"end":$stubEnd,"stage":"wake"}]""")
        // Sleep fragment A ~46 min after the stub (gap < gapBridgeMaxMin so all three bridge), 3h.
        val aStart = stubStart + 60 * 60
        val aEnd = aStart + 3 * 3600
        val fragA = block(aStart, aEnd,
            """[
                {"start":$aStart,"end":${aStart + 3600},"stage":"light"},
                {"start":${aStart + 3600},"end":$aEnd,"stage":"deep"}
            ]""")
        // A brief wake, then sleep fragment B, 4h (the main block and edit anchor).
        val bStart = aEnd + 20 * 60
        val bEnd = bStart + 4 * 3600
        val fragB = block(bStart, bEnd,
            """[
                {"start":$bStart,"end":${bStart + 2 * 3600},"stage":"light"},
                {"start":${bStart + 2 * 3600},"end":$bEnd,"stage":"rem"}
            ]""")
        val navDays = listOf(listOf(stub, fragA, fragB))

        val hero = selectNight(
            navDays, emptyList(), 0,
            motionByStart = mapOf(aStart to listOf(0.1), bStart to listOf(0.2)),
        )!!
        assertEquals(aStart, hero.sleepWindow.onsetTs)
        assertEquals(bEnd, hero.sleepWindow.wakeTs)
        assertEquals(440.0, hero.sleepWindow.inBedMin, 0.001)
        assertNull(hero.groupSegments)
        assertNull(hero.realSegments)
        assertTrue(hero.groupMotion.isEmpty())
        assertEquals(StageMins(awake = 20.0, light = 180.0, deep = 120.0, rem = 120.0), hero.groupStages)
        assertTrue(hero.napBlocks.none { it.startTs == stubStart })

        val days = listOf(
            DailyMetric(deviceId = "dev", day = hero.dayKey, lightMin = 120.0, efficiency = 0.8),
            DailyMetric(deviceId = "dev", day = "2027-01-01", lightMin = 100.0, efficiency = 95.0),
        )
        val model = buildSleepModel(days, hero.session, heroNight = hero)!!
        assertNull(model.realSegments)
        val stages = Stages(awake = 20.0, light = 180.0, deep = 120.0, rem = 120.0)
        assertEquals(stages, model.stages)
        assertEquals(420.0, model.stages.asleep, 0.001)
        assertEquals("80%", model.efficiencyText)
        assertEquals(95.0, model.efficiency.latest!!, 0.0)
        assertEquals(stages, heroDisplay(null, hero)?.stages)
    }

    /** A genuine single-block night is unchanged: the session is that block. */
    @Test
    fun singleBlockNightUnchanged() {
        val start = 1_780_000_000L
        val end = start + 7 * 3600
        val one = block(start, end,
            """[
                {"start":$start,"end":${start + 3 * 3600},"stage":"light"},
                {"start":${start + 3 * 3600},"end":$end,"stage":"deep"}
            ]""")
        val hero = selectNight(listOf(listOf(one)), emptyList(), 0, habitualMidsleepSec = null)!!
        assertEquals(start, hero.session.effectiveStartTs)
        assertEquals(HeroSleepWindow(start, end), hero.sleepWindow)
        assertNull(hero.groupStages)
        assertEquals(listOf("light" to 180f, "deep" to 240f), hero.realSegments)
    }
}

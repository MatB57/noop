package com.noop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noop.analytics.WeeklyDigestEngine
import com.noop.data.DailyMetric
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

// MARK: - Trends
//
// The longitudinal view, ported from Strand/Screens/TrendsView.swift onto the locked
// Android component system so every surface, height and gap matches: one
// SegmentedPillControl for the range (W / M / 3M / 6M / 1Y / ALL), a hero Recovery
// ChartCard, and a uniform set of HRV / Resting HR / Day-strain ChartCards (all
// Metrics.chartHeight tall), followed by a recovery history strip.
//
// Windows are taken relative to the phone's actual local day, with the macOS auto-expand
// rule: if the selected window holds zero points for a metric, the smallest larger range
// that does is used and the card caption notes the widening.
//
// Data: full history is loaded once via repo.days("my-whoop"); until it arrives the
// reactive recentDays flow backs the charts, so the screen is never empty when data exists.
//
// Difference from macOS: the macOS Trends footer carries a YearHeatStrip calendar
// (a bespoke 53-week heat grid) that has no Android foundation equivalent. Rather than
// fake it, the "Recovery history" card renders the real per-day recovery series as a
// bar strip over the same window, with a short note pointing at the macOS calendar view.

@Composable
fun TrendsScreen(vm: AppViewModel, onOpenSleep: () -> Unit = {}, onClose: (() -> Unit)? = null) {
    // Reactive cache (oldest → newest) as the immediate backing.
    val reactiveDays by vm.recentDays.collectAsStateWithLifecycle()

    // Full history loaded once for the long (1Y / ALL) ranges; falls back to the flow
    // until it lands so the screen is populated on first frame when any data exists.
    var fullHistory by remember { mutableStateOf<List<DailyMetric>?>(null) }
    LaunchedEffect(Unit) {
        // Merged: imported WHOOP days win; on-device computed days gap-fill the trends. Reads the registry's
        // ACTIVE strap id so daysMerged resolves the active-id ∪ canonical "my-whoop" union (SPINE / #814) ,
        // a re-added strap's data and the canonical import both surface; a single-WHOOP install is unchanged.
        fullHistory = vm.repo.daysMerged(vm.activeStrapId)
    }
    val days = fullHistory ?: reactiveDays

    // Effort display scale (#268) , routes the Effort small-multiple's numbers + unit. Display-only.
    val effortScale = UnitPrefs.effortScale(LocalContext.current)

    // Day-cycle sky backdrop (#698). Default ON. When off, Trends drops the liquid sky and the scaffold
    // paints the plain dark surface canvas instead. SharedPreferences isn't reactive, so this is read once
    // into local state (mirrors Today's showDayCycleBackground gate).
    val trendsCtx = LocalContext.current
    val showDayCycleBackground = remember { NoopPrefs.showDayCycleBackground(trendsCtx) }

    // Persisted across recomposition / rotation / process-restore (stored by enum name; unknown -> Week).
    var range by rememberSaveable(
        stateSaver = androidx.compose.runtime.saveable.Saver<TrendsRange, String>(
            save = { it.name },
            restore = { n -> TrendsRange.entries.firstOrNull { it.name == n } ?: TrendsRange.Week },
        ),
    ) { mutableStateOf(TrendsRange.Week) }

    // #710 , browse previous weeks in the Week-in-review digest. 0 = the week containing today; each step
    // back is one Mon–Sun week earlier, clamped so it never runs past the earliest day we hold. The Trends
    // RANGE control above scopes the long charts; this only moves the weekly digest at the top.
    var weekOffset by remember { mutableStateOf(0) }
    // Re-clamp the offset whenever the loaded history changes (e.g. an import lands more weeks), so a
    // stored offset can never point past the new earliest week. Mirrors the iOS minWeekOffset clamp.
    val minWeekOffset = remember(days) { minWeekOffset(days) }
    LaunchedEffect(minWeekOffset) { weekOffset = weekOffset.coerceIn(minWeekOffset, 0) }

    // Every metric keyed by calendar day. The cards cut their own window, so gaps stay gaps.
    val recovery = remember(days) { dailyPoints(days) { it.recovery } }
    val hrv = remember(days) { dailyPoints(days) { it.avgHrv } }
    val rhr = remember(days) { dailyPoints(days) { it.restingHr?.toDouble() } }
    val strain = remember(days) { dailyPoints(days) { it.strain } }
    val slept = remember(days) { dailyPoints(days) { d -> d.totalSleepMin?.takeIf { it > 0.0 }?.let { it / 60.0 } } }

    // The period every graph shows: 0 ends today, 1 is the period before it, and so on.
    var periodBack by remember(range) { mutableStateOf(0) }
    val today = remember { LocalDate.now() }
    val firstDay = remember(days) { days.firstOrNull()?.let { runCatching { LocalDate.parse(it.day) }.getOrNull() } ?: today }
    val count = range.days ?: (java.time.temporal.ChronoUnit.DAYS.between(firstDay, today).toInt() + 1).coerceAtLeast(7)
    val end = today.minusDays(periodBack.toLong() * count)
    val previousLabel = when (range) {
        TrendsRange.Week -> tr("vs previous week")
        TrendsRange.Month -> tr("vs previous month")
        TrendsRange.All -> null
        else -> tr("vs previous period")
    }

    // Rest = the sleep_performance COMPOSITE (0–100) , the SAME metric the Today Rest score/tile and the
    // Sleep Rest-detail plot (#614 follow-up), NOT raw efficiency, which is a different number under the
    // same "Rest" label and made the Trends Rest graph disagree with the Today Rest score (#732).
    // sleep_performance is a metricSeries (imported-wins resolved), not a DailyMetric column, so fetch the
    // resolved series and key it by day for the existing windowing/widening below. Mirrors the source
    // TodayScreen's restScore reads, so the two screens now plot the same number.
    var sleepPerfByDay by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    LaunchedEffect(days, vm.activeStrapId) {
        sleepPerfByDay = runCatching {
            vm.repo.resolvedSeries("sleep_performance", "my-whoop", "0000-00-00", "9999-99-99", vm.activeStrapId)
                .values.associate { it.first to it.second }
        }.getOrDefault(emptyMap())
    }
    val rest = remember(sleepPerfByDay) {
        sleepPerfByDay.mapNotNull { (d, v) ->
            runCatching { LocalDate.parse(d) }.getOrNull()?.takeIf { v.isFinite() && v in 0.0..100.0 }?.let { it to v }
        }.toMap()
    }

    LazyScreenScaffold(
        title = tr("Trends"),
        leading = onClose?.let { close ->
            {
                IconButton(onClick = close) {
                    Icon(Icons.Filled.Close, contentDescription = tr("Close"), tint = Palette.textPrimary)
                }
            }
        },
        // LIQUID SKY BACKDROP (the pilot pattern — LiquidScreenSky.kt): the time-of-day liquid sky settles
        // into the theme canvas behind the header + top rows, full-bleed via the scaffold's topBackground
        // plumbing. Static (LiquidSkyStatic, inside the helper) — never an animated sky behind a scrolling
        // list. Gated on the same day-cycle pref as Today; when off, the scaffold paints the flat canvas.
        topBackground = if (showDayCycleBackground) { { LiquidScreenSky() } } else null,
    ) {
        if (days.isEmpty()) {
            item { EmptyTrends() }
            return@LazyScreenScaffold
        }

        // The main card list ripples in once on appear (Reduce-Motion safe), mirroring the iOS
        // staggeredAppear sequence , each top-level section is one staggered child.

        // --- Range control, then the exact dates on screen ---
        item {
            Column(
                modifier = Modifier.staggeredAppear(index = 0),
                verticalArrangement = Arrangement.spacedBy(Metrics.space8),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SegmentedPillControl(
                    items = TrendsRange.entries.toList(),
                    selection = range,
                    // "M" stays as is: the table maps that key to Monday's initial.
                    label = { if (it == TrendsRange.Month) it.label else tr(it.label) },
                    onSelect = { range = it },
                )
                PeriodStepper(
                    start = end.minusDays((count - 1).toLong()),
                    end = end,
                    canGoBack = range != TrendsRange.All && end.minusDays(count.toLong()) >= firstDay,
                    canGoForward = periodBack > 0,
                    onStep = { periodBack = (periodBack + it).coerceAtLeast(0) },
                )
            }
        }

        item {
            PeriodTrendCard(
                title = tr("Charge"), points = recovery, end = end, count = count, previousLabel = previousLabel,
                style = PeriodStyle.Bars, color = Palette.textSecondary, colorFor = { Palette.recoveryColor(it) },
                format = { "${it.roundToInt()}%" }, fixedMax = 100.0, higherIsBetter = true,
            )
        }
        item {
            PeriodTrendCard(
                // Values stay on the stored 0-100 scale; only the printed numbers follow the unit toggle. (#268)
                title = tr("Effort"), points = strain, end = end, count = count, previousLabel = previousLabel,
                style = PeriodStyle.Bars, color = Palette.effortColor, fixedMax = 100.0,
                format = {
                    val v = UnitFormatter.effortValue(it, effortScale)
                    if (effortScale == EffortScale.WHOOP) String.format(Locale.getDefault(), "%.1f", v) else "${v.roundToInt()}"
                },
            )
        }
        item {
            PeriodTrendCard(
                title = tr("Sleep Performance"), points = rest, end = end, count = count, previousLabel = previousLabel,
                style = PeriodStyle.Bars, color = Palette.restColor, format = { "${it.roundToInt()}%" },
                fixedMax = 100.0, higherIsBetter = true, onOpen = onOpenSleep,
            )
        }
        item {
            PeriodTrendCard(
                title = tr("Hours asleep"), points = slept, end = end, count = count, previousLabel = previousLabel,
                style = PeriodStyle.Bars, color = Palette.restColor, format = ::hoursLabel, onOpen = onOpenSleep,
            )
        }
        item {
            PeriodTrendCard(
                title = tr("Heart rate variability"), points = hrv, end = end, count = count, previousLabel = previousLabel,
                style = PeriodStyle.Line, color = Palette.vitalLine, unit = "ms", format = { "${it.roundToInt()}" },
                higherIsBetter = true, showUsual = true,
            )
        }
        item {
            PeriodTrendCard(
                title = tr("Resting heart rate"), points = rhr, end = end, count = count, previousLabel = previousLabel,
                style = PeriodStyle.Line, color = Palette.vitalLine, unit = "bpm", format = { "${it.roundToInt()}" },
                higherIsBetter = false, showUsual = true,
            )
        }

        // --- Week-in-review digest (#208) with prev/next week browsing (#710). Past weeks render in the
        // same format; the chevrons stay visible on an empty PAST week so the user can step on. ---
        item {
            Column(modifier = Modifier.staggeredAppear(index = 1)) {
                WeeklyDigestNav(
                    days = days,
                    weekOffset = weekOffset,
                    minWeekOffset = minWeekOffset,
                    onStep = { delta -> weekOffset = (weekOffset + delta).coerceIn(minWeekOffset, 0) },
                )
            }
        }

        // --- Export trends report (#436) , the shareable offline PDF exporter. Mirrors the iOS
        // TrendsView.exportReportRow footer; the same composable Settings hosts, so both surfaces
        // offer it. Routed through NoopButton like every other CTA (no gold). ---
        item {
            Column(modifier = Modifier.staggeredAppear(index = 7)) {
                TrendsReportExportSection(vm)
            }
        }
    }
}

// MARK: - Week-in-review digest with prev/next week browsing (#710)

/**
 * The most-negative weekOffset allowed: the number of whole Mon–Sun weeks between the earliest day we
 * hold and this week. Beyond it there's no data to digest, so the back chevron disables. 0 when history
 * is empty or unparseable (so we stay on this week). `days` is oldest → newest. Mirrors iOS minWeekOffset.
 */
private fun minWeekOffset(days: List<DailyMetric>): Int {
    val earliest = days.firstOrNull()?.day ?: return 0
    val earliestMon = WeeklyDigestEngine.mondayOfWeek(earliest) ?: return 0
    val thisMon = WeeklyDigestEngine.mondayOfWeek(logicalDayKeyNow()) ?: return 0
    var off = 0
    var mon = thisMon
    // Walk weeks back until we pass the earliest week. Hard cap ~10 years so a bad date can't spin.
    while (mon > earliestMon && off > -520) {
        mon = WeeklyDigestEngine.addDays(mon, -7)
        off -= 1
    }
    return off
}

/**
 * The Week-in-review digest for the selected week, with prev/next chevrons in its header. The digest for
 * the offset week is built straight from the shared [buildWeeklyDigest] (the same builder
 * WeeklyDigestCard uses) so past weeks render in the identical format. The whole block self-hides only
 * when the WHOLE history is empty; an empty PAST week still shows the chevrons so the user can step on.
 * Mirrors iOS TrendsView.weeklyDigestNav.
 */
@Composable
private fun WeeklyDigestNav(
    days: List<DailyMetric>,
    weekOffset: Int,
    minWeekOffset: Int,
    onStep: (Int) -> Unit,
) {
    if (days.isEmpty()) return
    // Anchor day for this offset = today shifted back by weekOffset whole weeks; the engine snaps it to
    // that week's Monday. Memoised so the (cheap but non-trivial) digest rebuild only runs on a real change.
    val anchorDay = remember(weekOffset) {
        WeeklyDigestEngine.addDays(logicalDayKeyNow(), weekOffset * 7)
    }
    // #268/#463: past weeks quote Effort on the user's display scale too, same as the live card.
    val factor = effortDisplayFactor(UnitPrefs.effortScale(LocalContext.current))
    val digest = remember(days, anchorDay, factor) {
        buildWeeklyDigest(days, anchorDay, effortDisplayFactor = factor)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WeekNavBar(weekOffset = weekOffset, minWeekOffset = minWeekOffset, onStep = onStep)
        if (digest.isEmpty) {
            DataPendingNote(
                title = tr("No readings this week"),
                body = tr("Step to another week with the arrows above to see its review."),
            )
        } else {
            NoopCard { WeeklyDigestContent(digest = digest, compact = true) }
        }
    }
}

/**
 * Prev/next week stepper. Back is clamped at the earliest week we hold; forward at this week (no future
 * weeks). Flat accent chevrons, mirroring the iOS FullDayChart day stepper (#597).
 */
@Composable
private fun WeekNavBar(weekOffset: Int, minWeekOffset: Int, onStep: (Int) -> Unit) {
    val atOldest = weekOffset <= minWeekOffset
    val atNewest = weekOffset >= 0
    val label = when {
        weekOffset == 0 -> tr("This week")
        weekOffset == -1 -> tr("Last week")
        else -> "${-weekOffset} ${tr("weeks ago")}"
    }
    // liquidPress on the two week-step chevrons (the screen's tappable controls): each settles inward on
    // press, wired to the SAME interactionSource the IconButton uses for its own ripple, matching the pilot.
    val prevInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Metrics.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { onStep(-1) },
            enabled = !atOldest,
            interactionSource = prevInteraction,
            modifier = Modifier.liquidPress(prevInteraction),
        ) {
            Icon(
                Icons.Filled.ChevronLeft,
                contentDescription = tr("Previous week"),
                tint = if (atOldest) Palette.textTertiary.copy(alpha = 0.35f) else Palette.textSecondary,
            )
        }
        Spacer(Modifier.weight(1f))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(label, style = NoopType.headline, color = Palette.textPrimary)
        }
        Spacer(Modifier.weight(1f))
        IconButton(
            onClick = { onStep(1) },
            enabled = !atNewest,
            interactionSource = nextInteraction,
            modifier = Modifier.liquidPress(nextInteraction),
        ) {
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = tr("Next week"),
                tint = if (atNewest) Palette.textTertiary.copy(alpha = 0.35f) else Palette.textSecondary,
            )
        }
    }
}

// MARK: - Sleep summary

/** Latest night's resolved sleep facts; every field nullable, nothing defaulted. */
internal data class SleepSummary(val day: String, val perf: Double?, val sleepMin: Double?, val needMin: Double?)

/** Newest day holding a sleep-performance score or a sleep duration; null when neither exists anywhere. */
internal fun latestSleepSummary(
    days: List<DailyMetric>,
    perfByDay: Map<String, Double>,
    needByDay: Map<String, Double>,
): SleepSummary? {
    val d = days.lastOrNull { perfByDay[it.day] != null || (it.totalSleepMin ?: 0.0) > 0.0 } ?: return null
    val sleep = d.totalSleepMin?.takeIf { it > 0.0 }
    return SleepSummary(d.day, perfByDay[d.day], sleep, needByDay[d.day]?.takeIf { it > 0.0 && sleep != null })
}

/**
 * Seven consecutive calendar days ending at [anchorDay] (`yyyy-MM-dd`), oldest → newest, each paired with its
 * Sleep Performance %. A day with no value, a non-finite value or a value outside 0..100 is `null` (never
 * interpolated or clamped). An unparseable anchor yields an empty list.
 */
internal fun weeklySleepPerfSeries(
    anchorDay: String,
    perfByDay: Map<String, Double>,
): List<Pair<String, Double?>> {
    val anchor = runCatching { LocalDate.parse(anchorDay) }.getOrNull() ?: return emptyList()
    return (6L downTo 0L).map { back ->
        val key = anchor.minusDays(back).toString()
        key to perfByDay[key]?.takeIf { it.isFinite() && it in 0.0..100.0 }
    }
}

internal fun formatHm(min: Double): String {
    val t = min.roundToInt().coerceAtLeast(0)
    return "${t / 60}h ${"%02d".format(Locale.US, t % 60)}"
}

// MARK: - Range control model (ported from TrendsView.Range)

/** W(7) / M(30) / 3M(90) / 6M(180) / 1Y(365) / ALL. */
private enum class TrendsRange(val days: Int?, val label: String, val longName: String) {
    Week(7, "W", "week"),
    Month(30, "M", "month"),
    Quarter(90, "3M", "3 months"),
    Half(180, "6M", "6 months"),
    Year(365, "1Y", "year"),
    All(null, "ALL", "all history");

    /** "Trailing 90 days" / "All history" , the card/range subtitle. */
    val subtitle: String get() = days?.let { "${tr("Trailing")} $it ${tr("days")}" } ?: tr("All history")

    /** This range plus every LARGER range, ascending , the auto-expand search order. */
    val widening: List<TrendsRange>
        get() = entries.dropWhile { it != this }
}

/** Pins the first, middle and last axis labels under the points they name. */
internal fun axisLabelAlign(index: Int): TextAlign = when (index) {
    0 -> TextAlign.Start
    1 -> TextAlign.Center
    else -> TextAlign.End
}

/** A metric keyed by calendar day; rows with an unreadable day are skipped. */
private fun dailyPoints(days: List<DailyMetric>, value: (DailyMetric) -> Double?): Map<LocalDate, Double> =
    days.mapNotNull { d ->
        val v = value(d)?.takeIf { it.isFinite() } ?: return@mapNotNull null
        runCatching { LocalDate.parse(d.day) }.getOrNull()?.let { it to v }
    }.toMap()

/** The dates on screen, with arrows to the period before and after. */
@Composable
private fun PeriodStepper(start: LocalDate, end: LocalDate, canGoBack: Boolean, canGoForward: Boolean, onStep: (Int) -> Unit) {
    val short = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    val long = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        IconButton(onClick = { onStep(1) }, enabled = canGoBack) {
            Icon(
                Icons.Filled.ChevronLeft, contentDescription = tr("Previous period"),
                tint = if (canGoBack) Palette.textPrimary else Palette.textTertiary.copy(alpha = 0.35f),
            )
        }
        Text(
            "${start.format(if (start.year == end.year) short else long)} – ${end.format(long)}".uppercase(Locale.getDefault()),
            style = NoopType.cardTitle, color = Palette.textPrimary,
        )
        IconButton(onClick = { onStep(-1) }, enabled = canGoForward) {
            Icon(
                Icons.Filled.ChevronRight, contentDescription = tr("Next period"),
                tint = if (canGoForward) Palette.textPrimary else Palette.textTertiary.copy(alpha = 0.35f),
            )
        }
    }
}

// MARK: - Shared bits

/**
 * A glowing dot pinned to a LineChart's latest sample , the Bevel "now" end-cap (a soft halo + bright
 * core + white centre), matching Today's OverviewHRChart. Drawn as a sibling overlay so the shared
 * LineChart stays untouched; it reproduces that chart's point geometry exactly (strokePx 2.5, top/
 * bottom pad strokePx+4, finite-value min/max) so the cap sits on the curve's final point.
 */
@Composable
private fun GlowEndCap(values: List<Double>, tipColor: Color) {
    val clean = remember(values) { values.filter { it.isFinite() } }
    if (clean.size < 2) return
    Canvas(modifier = Modifier.fillMaxSize()) {
        val strokePx = 2.5f
        val topPad = strokePx + 4f
        val bottomPad = strokePx + 4f
        val minV = clean.min()
        val maxV = clean.max()
        val span = (maxV - minV).takeIf { it > 0.0 } ?: 1.0
        val usableH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val x = size.width  // the latest point sits at the right edge
        val norm = ((clean.last() - minV) / span).toFloat().coerceIn(0f, 1f)
        val y = topPad + (1f - norm) * usableH
        val center = Offset(x, y)
        drawCircle(color = tipColor.copy(alpha = 0.30f), radius = 9f, center = center)
        drawCircle(color = tipColor.copy(alpha = 0.65f), radius = 5.5f, center = center)
        drawCircle(color = Palette.tipCore, radius = 2.4f, center = center)
    }
}

/** Inset well shown when a window has too few points to plot, mirroring sparsePlaceholder. */
@Composable
private fun SparsePlaceholder(height: Dp = Metrics.chartHeight) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(Metrics.cornerSm))
            .background(Palette.surfaceInset),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            tr("Not enough data for this window."),
            style = NoopType.subhead,
            color = Palette.textTertiary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EmptyTrends() {
    DataPendingNote(
        title = tr("Trends need history to draw"),
        body = tr("Trends need history to draw. Import your WHOOP export in Data Sources ") +
            tr("to see weeks, months and years instantly."),
    )
}

// MARK: - Small numeric helpers

private const val EM_DASH = "—"

private fun List<Double>.averageOrNull(): Double? =
    if (isEmpty()) null else sum() / size

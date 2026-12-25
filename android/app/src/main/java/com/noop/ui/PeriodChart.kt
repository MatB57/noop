package com.noop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

// MARK: - Period charts: one graph language for a week, a month and longer spans
//
//   up to 10 days   every day has its slot, its value printed on the mark, and today's column lit
//   up to 100 days  a line or thin bars over a value axis, with the usual range as a quiet band
//   longer          monthly averages with their change, over a faint daily trace
//
// Days without a reading stay empty. Nothing is interpolated across a gap.

/** One calendar day of a metric; null means no reading. */
internal data class DayValue(val day: LocalDate, val value: Double?)

internal enum class PeriodStyle { Bars, Line }

/** The [count] calendar days ending on [end], oldest first, with gaps kept as null. */
internal fun calendarDays(points: Map<LocalDate, Double>, end: LocalDate, count: Int): List<DayValue> =
    (count - 1 downTo 0).map { back -> end.minusDays(back.toLong()).let { DayValue(it, points[it]) } }

/** Mean plus or minus one standard deviation over the 30 days before [windowStart]; null under 10 readings. */
internal fun usualRange(points: Map<LocalDate, Double>, windowStart: LocalDate): ClosedFloatingPointRange<Double>? {
    val prior = (1L..30L).mapNotNull { points[windowStart.minusDays(it)] }
    if (prior.size < 10) return null
    val mean = prior.average()
    val sd = sqrt(prior.sumOf { (it - mean) * (it - mean) } / prior.size)
    return (mean - sd)..(mean + sd)
}

/** Percent change of the window mean against the equal window before it; null when either side is too thin. */
internal fun percentVsPrevious(points: Map<LocalDate, Double>, end: LocalDate, count: Int): Int? {
    val now = calendarDays(points, end, count).mapNotNull { it.value }
    val before = calendarDays(points, end.minusDays(count.toLong()), count).mapNotNull { it.value }
    val need = max(3, count / 3)
    if (now.size < need || before.size < need) return null
    val base = before.average()
    if (abs(base) < 1e-9) return null
    return ((now.average() - base) / base * 100.0).roundToInt()
}

/** "7:48" for 7.8 hours, the compact form used on chart marks. */
internal fun hoursLabel(hours: Double): String {
    val minutes = (hours * 60.0).roundToInt()
    return "${minutes / 60}:${String.format(Locale.US, "%02d", minutes % 60)}"
}

/** Diagonal hatch for the unfilled part of a proportion track. */
internal fun Modifier.hatchedTrack(): Modifier = this
    .background(Palette.surfaceInset.copy(alpha = 0.45f))
    .drawBehind {
        val step = 5.dp.toPx()
        var x = -size.height
        while (x < size.width) {
            drawLine(
                Palette.textPrimary.copy(alpha = 0.10f), Offset(x, size.height), Offset(x + size.height, 0f),
                strokeWidth = 1.5.dp.toPx(),
            )
            x += step
        }
    }

private fun DrawScope.text(
    measurer: TextMeasurer,
    value: String,
    style: TextStyle,
    centerX: Float,
    top: Float,
    alignStart: Boolean = false,
) {
    val layout = measurer.measure(value, style, maxLines = 1, softWrap = false)
    val x = if (alignStart) centerX else (centerX - layout.size.width / 2f)
        .coerceIn(0f, max(0f, size.width - layout.size.width))
    drawText(layout, topLeft = Offset(x, top))
}

private val dayName: DateTimeFormatter get() = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())
private val monthName: DateTimeFormatter get() = DateTimeFormatter.ofPattern("MMM", Locale.getDefault())

private fun DrawScope.dayLabels(measurer: TextMeasurer, day: LocalDate, x: Float, top: Float, lit: Boolean, first: DateTimeFormatter) {
    val c = if (lit) Palette.textPrimary else Palette.textTertiary
    text(measurer, first.format(day), NoopType.caption.copy(color = c, fontWeight = FontWeight.Medium), x, top)
    text(measurer, "${day.dayOfMonth}", NoopType.caption.copy(color = c, fontWeight = FontWeight.Bold), x, top + 16.dp.toPx())
}

private fun DrawScope.litColumn(x: Float, slot: Float) {
    val w = minOf(slot * 0.74f, 36.dp.toPx())
    drawRoundRect(
        Palette.textPrimary.copy(alpha = 0.10f), Offset(x - w / 2f, 0f), Size(w, size.height),
        CornerRadius(5.dp.toPx()),
    )
}

private fun DrawScope.gridLine(y: Float, left: Float = 0f) =
    drawLine(Palette.textPrimary.copy(alpha = 0.07f), Offset(left, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())

/** An open ring: the mark for one real reading on a line. */
private fun DrawScope.ring(center: Offset, color: Color) {
    drawCircle(Palette.surfaceBase, radius = 4.5.dp.toPx(), center = center)
    drawCircle(color, radius = 4.5.dp.toPx(), center = center, style = Stroke(2.5.dp.toPx()))
}

/** Draws each unbroken run of readings as its own line, with a soft fill down to [floor]. */
private fun DrawScope.runs(points: List<Offset?>, color: Color, floor: Float?, width: Float) {
    val run = mutableListOf<Offset>()
    fun flush() {
        if (run.size > 1) {
            val line = Path().apply { run.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
            if (floor != null) {
                val area = Path().apply {
                    addPath(line); lineTo(run.last().x, floor); lineTo(run.first().x, floor); close()
                }
                drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.16f), Color.Transparent), run.minOf { it.y }, floor))
            }
            drawPath(line, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        run.clear()
    }
    points.forEach { p -> if (p == null) flush() else run.add(p) }
    flush()
}

@Composable
internal fun PeriodChart(
    days: List<DayValue>,
    style: PeriodStyle,
    color: Color,
    description: String,
    format: (Double) -> String,
    modifier: Modifier = Modifier,
    colorFor: (Double) -> Color = { color },
    usual: ClosedFloatingPointRange<Double>? = null,
    fixedMax: Double? = null,
    higherIsBetter: Boolean? = null,
    chartHeight: Dp = 224.dp,
) {
    val values = days.mapNotNull { it.value }
    if (values.isEmpty()) {
        Box(modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
            Text(tr("No readings in this period."), style = NoopType.subhead, color = Palette.textTertiary)
        }
        return
    }
    val measurer = rememberTextMeasurer()
    var picked by remember(days) { mutableStateOf<Int?>(null) }
    val gutter = if (days.size <= 10) 0.dp else 34.dp
    val summary = "$description. ${tr("Average")} ${format(values.average())}, ${tr("Min")} ${format(values.min())}, ${tr("Max")} ${format(values.max())}"
    val pickable = if (days.size > 100) Modifier else Modifier
        .pointerInput(days) {
            detectTapGestures { p -> picked = slotAt(p.x, gutter.toPx(), size.width, days.size) }
        }
        .pointerInput(days) {
            detectHorizontalDragGestures { change, _ -> picked = slotAt(change.position.x, gutter.toPx(), size.width, days.size) }
        }
    Canvas(modifier.fillMaxWidth().height(chartHeight).then(pickable).semantics { contentDescription = summary }) {
        when {
            days.size <= 10 -> weekGraph(measurer, days, style, color, colorFor, format, fixedMax, picked ?: days.lastIndex)
            days.size <= 100 -> monthGraph(measurer, days, style, color, colorFor, format, usual, fixedMax, picked, gutter.toPx())
            else -> averagesGraph(measurer, days, color, format, fixedMax, higherIsBetter, gutter.toPx())
        }
    }
}

private fun slotAt(x: Float, left: Float, width: Int, count: Int): Int =
    ((x - left) / ((width - left) / count)).toInt().coerceIn(0, count - 1)

private fun DrawScope.weekGraph(
    measurer: TextMeasurer, days: List<DayValue>, style: PeriodStyle, color: Color,
    colorFor: (Double) -> Color, format: (Double) -> String, fixedMax: Double?, lit: Int,
) {
    val slot = size.width / days.size
    val top = 28.dp.toPx()
    val bottom = size.height - 48.dp.toPx()
    val values = days.mapNotNull { it.value }
    val span = max(values.max() - values.min(), abs(values.average()) * 0.12).coerceAtLeast(1e-6)
    val lo = if (style == PeriodStyle.Bars) 0.0 else values.min() - span * 0.9
    val hi = when {
        style == PeriodStyle.Bars -> (fixedMax ?: (values.max() * 1.1)).coerceAtLeast(1e-6)
        else -> values.max() + span * 0.45
    }
    fun y(v: Double) = bottom - ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f) * (bottom - top)
    litColumn(slot * lit + slot / 2f, slot)
    for (i in 0..4) gridLine(top + (bottom - top) * i / 4f)

    val number = NoopType.number(13f, FontWeight.Bold)
    val centers = days.mapIndexed { i, d -> d.value?.let { Offset(slot * i + slot / 2f, y(it)) } }
    if (style == PeriodStyle.Bars) {
        val w = minOf(slot * 0.36f, 18.dp.toPx())
        days.forEachIndexed { i, d ->
            val v = d.value ?: return@forEachIndexed
            val c = centers[i]!!
            val h = max(bottom - c.y, 2.dp.toPx())
            drawRoundRect(colorFor(v), Offset(c.x - w / 2f, bottom - h), Size(w, h), CornerRadius(2.dp.toPx()))
        }
    } else {
        runs(centers, color, bottom, 2.dp.toPx())
        centers.forEachIndexed { i, c -> if (c != null) ring(c, colorFor(days[i].value!!)) }
    }
    val lift = if (style == PeriodStyle.Bars) 20.dp.toPx() else 26.dp.toPx()
    days.forEachIndexed { i, d ->
        centers[i]?.let { c -> text(measurer, format(d.value!!), number.copy(color = colorFor(d.value)), c.x, max(0f, c.y - lift)) }
        dayLabels(measurer, d.day, slot * i + slot / 2f, bottom + 10.dp.toPx(), i == lit, dayName)
    }
}

private fun DrawScope.monthGraph(
    measurer: TextMeasurer, days: List<DayValue>, style: PeriodStyle, color: Color,
    colorFor: (Double) -> Color, format: (Double) -> String, usual: ClosedFloatingPointRange<Double>?,
    fixedMax: Double?, picked: Int?, left: Float,
) {
    val slot = (size.width - left) / days.size
    val top = 28.dp.toPx()
    val bottom = size.height - 48.dp.toPx()
    val values = days.mapNotNull { it.value }
    val seenMin = minOf(values.min(), usual?.start ?: values.min())
    val seenMax = maxOf(values.max(), usual?.endInclusive ?: values.max())
    val span = max(seenMax - seenMin, abs(values.average()) * 0.1).coerceAtLeast(1e-6)
    val lo = if (style == PeriodStyle.Bars) 0.0 else seenMin - span * 0.3
    val hi = if (style == PeriodStyle.Bars) (fixedMax ?: (values.max() * 1.1)).coerceAtLeast(1e-6) else seenMax + span * 0.2
    fun y(v: Double) = bottom - ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f) * (bottom - top)

    val axis = NoopType.caption.copy(color = Palette.textTertiary, fontWeight = FontWeight.Medium)
    for (i in 0..3) {
        val v = lo + (hi - lo) * i / 3.0
        gridLine(y(v), left)
        text(measurer, format(v).trimEnd('%'), axis, 0f, y(v) - 8.dp.toPx(), alignStart = true)
    }
    if (usual != null) {
        drawRoundRect(
            Palette.textPrimary.copy(alpha = 0.11f), Offset(left, y(usual.endInclusive)),
            Size(size.width - left, y(usual.start) - y(usual.endInclusive)), CornerRadius(4.dp.toPx()),
        )
    }
    val centers = days.mapIndexed { i, d -> d.value?.let { Offset(left + slot * i + slot / 2f, y(it)) } }
    val focus = picked?.takeIf { centers[it] != null } ?: centers.indexOfLast { it != null }
    if (style == PeriodStyle.Bars) {
        val w = max(slot * 0.58f, 1.5.dp.toPx())
        days.forEachIndexed { i, d ->
            val v = d.value ?: return@forEachIndexed
            val h = max(bottom - centers[i]!!.y, 2.dp.toPx())
            drawRoundRect(
                colorFor(v).copy(alpha = if (picked == null || i == focus) 1f else 0.4f),
                Offset(centers[i]!!.x - w / 2f, bottom - h), Size(w, h), CornerRadius(minOf(w / 3f, 2.dp.toPx())),
            )
        }
    } else {
        runs(centers, color, bottom, 2.dp.toPx())
    }
    centers.getOrNull(focus)?.let { c ->
        val v = days[focus].value!!
        if (picked != null) {
            drawLine(
                Palette.textSecondary, Offset(c.x, top), Offset(c.x, bottom), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
        }
        if (style == PeriodStyle.Line) ring(c, color)
        val label = if (picked != null) {
            "${format(v)} · ${days[focus].day.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))}"
        } else {
            format(v)
        }
        // An unpicked bar keeps no label: it would sit on its taller neighbours.
        if (style == PeriodStyle.Bars && picked == null) return@let
        val labelTop = if (picked != null) 0f else max(0f, c.y - 26.dp.toPx())
        text(measurer, label, NoopType.number(13f, FontWeight.Bold).copy(color = colorFor(v)), c.x, labelTop)
    }
    val step = if (days.size <= 31) 7 else ceil(days.size / 5.0).toInt()
    var i = days.lastIndex
    while (i >= 0) {
        dayLabels(measurer, days[i].day, left + slot * i + slot / 2f, bottom + 10.dp.toPx(), i == days.lastIndex, monthName)
        i -= step
    }
}

private fun DrawScope.averagesGraph(
    measurer: TextMeasurer, days: List<DayValue>, color: Color, format: (Double) -> String,
    fixedMax: Double?, higherIsBetter: Boolean?, left: Float,
) {
    val slot = (size.width - left) / days.size
    val top = 28.dp.toPx()
    val bottom = size.height - 34.dp.toPx()
    val values = days.mapNotNull { it.value }
    val span = max(values.max() - values.min(), abs(values.average()) * 0.1).coerceAtLeast(1e-6)
    val lo = if (fixedMax != null) 0.0 else values.min() - span * 0.15
    val hi = fixedMax ?: (values.max() + span * 0.15)
    fun y(v: Double) = bottom - ((v - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f) * (bottom - top)
    val axis = NoopType.caption.copy(color = Palette.textTertiary, fontWeight = FontWeight.Medium)
    for (i in 0..3) {
        val v = lo + (hi - lo) * i / 3.0
        gridLine(y(v), left)
        text(measurer, format(v).trimEnd('%'), axis, 0f, y(v) - 8.dp.toPx(), alignStart = true)
    }
    runs(days.mapIndexed { i, d -> d.value?.let { Offset(left + slot * i + slot / 2f, y(it)) } }, color.copy(alpha = 0.22f), null, 1.5.dp.toPx())

    // Calendar months, merged so that at most seven averages ever share the width.
    val months = days.indices.groupBy { YearMonth.from(days[it].day) }.toSortedMap().values.toList()
    val merge = max(1, ceil(months.size / 7.0).toInt())
    var previous: Double? = null
    months.chunked(merge).forEach { group ->
        val indices = group.flatten()
        val x0 = left + slot * indices.first()
        val x1 = left + slot * (indices.last() + 1)
        val center = (x0 + x1) / 2f
        val label = days[indices.first()].day.format(
            DateTimeFormatter.ofPattern(if (merge > 1) "MMM yy" else "MMM", Locale.getDefault()),
        )
        if (x1 - x0 > 22.dp.toPx()) text(measurer, label, axis, center, bottom + 10.dp.toPx())
        val read = indices.filter { days[it].value != null }
        if (read.size < 3) return@forEach
        val present = read.mapNotNull { days[it].value }
        // The segment covers the days it averages, never the empty part of the month.
        val from = left + slot * read.first()
        val to = left + slot * (read.last() + 1)
        val mean = present.average()
        val change = previous?.takeIf { abs(it) > 1e-9 }?.let { ((mean - it) / it * 100.0).roundToInt() }
        val tone = when {
            change == null || change == 0 || higherIsBetter == null -> Palette.textPrimary
            (change > 0) == higherIsBetter -> Palette.statusPositive
            else -> Palette.statusWarning
        }
        val lineY = y(mean)
        drawLine(tone, Offset(from + 2.dp.toPx(), lineY), Offset(max(to - 2.dp.toPx(), from + 3.dp.toPx()), lineY), 2.5.dp.toPx(), StrokeCap.Round)
        if (x1 - x0 > 22.dp.toPx()) {
            text(measurer, format(mean), NoopType.number(13f, FontWeight.Bold).copy(color = Palette.textPrimary), center, lineY - 22.dp.toPx())
            if (change != null && change != 0) {
                text(measurer, "${if (change > 0) "+" else "−"}${abs(change)}%", NoopType.number(12f, FontWeight.Bold).copy(color = tone), center, lineY + 6.dp.toPx())
            }
        }
        previous = mean
    }
}

/** One line of a [DualWeekChart]. */
internal data class DualSeries(
    val days: List<DayValue>,
    val line: Color,
    val markFor: (Double) -> Color,
    val format: (Double) -> String,
)

/** Two metrics on the same seven days. The higher reading is labelled above, the lower one below. */
@Composable
internal fun DualWeekChart(
    first: DualSeries,
    second: DualSeries,
    domain: ClosedFloatingPointRange<Double>,
    description: String,
    leftAxis: List<Pair<String, Color>> = emptyList(),
    rightAxis: List<Pair<String, Color>> = emptyList(),
    chartHeight: Dp = 236.dp,
) {
    val measurer = rememberTextMeasurer()
    var picked by remember(first.days) { mutableStateOf<Int?>(null) }
    val count = first.days.size
    val side = if (leftAxis.isEmpty()) 0.dp else 30.dp
    Canvas(
        Modifier.fillMaxWidth().height(chartHeight).semantics { contentDescription = description }
            .pointerInput(first.days) {
                detectTapGestures { p ->
                    val inner = size.width - side.toPx() * 2.2f
                    picked = ((p.x - side.toPx()) / (inner / count)).toInt().coerceIn(0, count - 1)
                }
            },
    ) {
        val left = side.toPx()
        val right = if (rightAxis.isEmpty()) 0f else side.toPx() * 1.2f
        val slot = (size.width - left - right) / count
        val top = 26.dp.toPx()
        val bottom = size.height - 62.dp.toPx()
        fun y(v: Double) = bottom - ((v - domain.start) / (domain.endInclusive - domain.start)).toFloat().coerceIn(0f, 1f) * (bottom - top)
        fun x(i: Int) = left + slot * i + slot / 2f
        litColumn(x(picked ?: (count - 1)), slot)
        for (i in 0..3) {
            val gy = bottom - (bottom - top) * i / 3f
            drawLine(Palette.textPrimary.copy(alpha = 0.07f), Offset(left, gy), Offset(size.width - right, gy), 1.dp.toPx())
            val axis = NoopType.number(11f, FontWeight.Bold)
            leftAxis.getOrNull(i)?.let { (t, c) -> text(measurer, t, axis.copy(color = c), 0f, gy - 8.dp.toPx(), alignStart = true) }
            rightAxis.getOrNull(i)?.let { (t, c) ->
                text(measurer, t, axis.copy(color = c), size.width - right / 2f + 2.dp.toPx(), gy - 8.dp.toPx())
            }
        }
        listOf(first, second).forEach { s ->
            val pts = s.days.mapIndexed { i, d -> d.value?.let { Offset(x(i), y(it)) } }
            runs(pts, s.line, null, 2.dp.toPx())
            pts.forEachIndexed { i, p -> if (p != null) ring(p, s.markFor(s.days[i].value!!)) }
        }
        for (i in 0 until count) {
            val a = first.days[i].value
            val b = second.days[i].value
            val number = NoopType.number(12.5f, FontWeight.Bold)
            fun mark(v: Double, s: DualSeries, above: Boolean) = text(
                measurer, s.format(v), number.copy(color = s.markFor(v)), x(i),
                y(v) + if (above) -25.dp.toPx() else 9.dp.toPx(),
            )
            if (a != null) mark(a, first, above = b == null || a >= b)
            if (b != null) mark(b, second, above = a != null && b > a)
            dayLabels(measurer, first.days[i].day, x(i), bottom + 24.dp.toPx(), i == (picked ?: (count - 1)), dayName)
        }
    }
}

// MARK: - Trend card

/** The uppercase, tracked title every chart card opens with. */
@Composable
internal fun ChartTitle(title: String, onOpen: Boolean = false, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title.uppercase(Locale.getDefault()), style = NoopType.cardTitle, color = Palette.textPrimary, modifier = Modifier.weight(1f))
        if (onOpen) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                tint = Palette.textSecondary, modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** Average, change against the previous period, one plain sentence, then the graph. */
@Composable
internal fun PeriodTrendCard(
    title: String,
    points: Map<LocalDate, Double>,
    end: LocalDate,
    count: Int,
    previousLabel: String?,
    style: PeriodStyle,
    color: Color,
    format: (Double) -> String,
    unit: String = "",
    colorFor: (Double) -> Color = { color },
    fixedMax: Double? = null,
    higherIsBetter: Boolean? = null,
    showUsual: Boolean = false,
    onOpen: (() -> Unit)? = null,
) {
    val days = remember(points, end, count) { calendarDays(points, end, count) }
    val usual = remember(points, end, count, showUsual) {
        if (showUsual && count <= 100) usualRange(points, end.minusDays((count - 1).toLong())) else null
    }
    val change = remember(points, end, count) { percentVsPrevious(points, end, count) }
    val average = days.mapNotNull { it.value }.takeIf { it.isNotEmpty() }?.average()
    NoopCard {
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space14)) {
            Box(if (onOpen != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpen) else Modifier) {
                ChartTitle(title, onOpen = onOpen != null)
            }
            if (average != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Metrics.space12)) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
                        Text(format(average), style = NoopType.number(34f, FontWeight.Bold), color = Palette.textPrimary)
                        Text(
                            listOf(unit, tr("on average")).filter { it.isNotBlank() }.joinToString(" "),
                            style = NoopType.subhead, color = Palette.textSecondary,
                            modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                        )
                    }
                    if (change != null && previousLabel != null) ChangeBadge(change, previousLabel, higherIsBetter)
                }
            }
            if (usual != null && average != null) {
                val key = when {
                    average < usual.start -> "Your average is below your usual range (%1 to %2)."
                    average > usual.endInclusive -> "Your average is above your usual range (%1 to %2)."
                    else -> "Your average is inside your usual range (%1 to %2)."
                }
                Text(
                    tr(key).replace("%1", format(usual.start)).replace("%2", format(usual.endInclusive)),
                    style = NoopType.body, color = Palette.textPrimary,
                )
            }
            PeriodChart(
                days = days, style = style, color = color, description = title, format = format, colorFor = colorFor,
                usual = usual.takeIf { count > 10 }, fixedMax = fixedMax, higherIsBetter = higherIsBetter,
            )
        }
    }
}

@Composable
private fun ChangeBadge(change: Int, previousLabel: String, higherIsBetter: Boolean?) {
    val tone = when {
        change == 0 || higherIsBetter == null -> Palette.textSecondary
        (change > 0) == higherIsBetter -> Palette.statusPositive
        else -> Palette.statusWarning
    }
    Column(horizontalAlignment = Alignment.End) {
        Text(
            when {
                change > 0 -> "▲ $change%"
                change < 0 -> "▼ ${-change}%"
                else -> "= 0%"
            },
            style = NoopType.number(13f, FontWeight.Bold), color = tone,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(tone.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        )
        Text(previousLabel, style = NoopType.footnote, color = Palette.textTertiary, modifier = Modifier.padding(top = 3.dp))
    }
}

/** Effort and Charge on the same week, each on its own axis. */
@Composable
internal fun EffortRecoveryCard(
    recovery: Map<LocalDate, Double>,
    effort: Map<LocalDate, Double>,
    end: LocalDate,
    effortScale: EffortScale,
    onOpen: (() -> Unit)? = null,
) {
    val rec = remember(recovery, end) { calendarDays(recovery, end, 7) }
    val eff = remember(effort, end) { calendarDays(effort, end, 7) }
    if (rec.count { it.value != null } + eff.count { it.value != null } < 3) return
    val whoopScale = effortScale == EffortScale.WHOOP
    NoopCard {
        Column(verticalArrangement = Arrangement.spacedBy(Metrics.space14)) {
            Box(if (onOpen != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpen) else Modifier) {
                ChartTitle(tr("Effort and Charge"), onOpen = onOpen != null)
            }
            DualWeekChart(
                first = DualSeries(rec, Palette.textTertiary, { Palette.recoveryColor(it) }, { "${it.roundToInt()}%" }),
                second = DualSeries(
                    eff, Palette.effortColor.copy(alpha = 0.7f), { Palette.effortColor },
                    {
                        val v = UnitFormatter.effortValue(it, effortScale)
                        if (whoopScale) String.format(Locale.getDefault(), "%.1f", v) else "${v.roundToInt()}"
                    },
                ),
                domain = 0.0..100.0,
                description = tr("Effort and Charge over the last 7 days"),
                leftAxis = (if (whoopScale) listOf("0", "7", "14", "21") else listOf("0", "33", "66", "100")).map { it to Palette.effortColor },
                rightAxis = listOf(0, 33, 66, 100).map { "$it%" to Palette.recoveryColor(it.toDouble()) },
            )
        }
    }
}

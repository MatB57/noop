package com.noop.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.Role
import com.noop.alarm.SmartAlarmStore
import com.noop.ble.PuffinExperiment
import com.noop.data.DailyMetric
import java.text.DateFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Advisory bedtime plan based on the existing wake target and the best available sleep-need value.
 * Previewing or changing the goal never edits an alarm time. The existing strap alarm toggle is exposed
 * here; the full alarm screen remains the owner of wake times, phone fallback and weekly scheduling.
 */
@Composable
internal fun TonightPlanCard(vm: AppViewModel, onManageWake: () -> Unit) {
    val days by vm.recentDays.collectAsStateWithLifecycle()
    val wakeMinutes by vm.phoneAlarmTargetMinutes.collectAsStateWithLifecycle()
    val phoneAlarmEnabled by vm.phoneAlarmEnabled.collectAsStateWithLifecycle()
    val phoneAlarmWindowMinutes by vm.phoneAlarmWindowMinutes.collectAsStateWithLifecycle()
    val strapAlarmEnabled by vm.smartAlarmEnabled.collectAsStateWithLifecycle()
    val strapAlarmMinutes by vm.smartAlarmMinutes.collectAsStateWithLifecycle()
    val strapWeekdays by vm.smartAlarmWeekdays.collectAsStateWithLifecycle()
    val strapOverrides by vm.smartAlarmDayOverrides.collectAsStateWithLifecycle()
    val wakeBuzzEnabled by vm.buzzWhoop4Enabled.collectAsStateWithLifecycle()
    val liveState by vm.live.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val experiment = remember(context) { PuffinExperiment.from(context) }
    val experimentalOn = experiment.isEnabled
    var importedNeedMinutes by remember { mutableStateOf<Double?>(null) }
    val improveSleep by vm.sleepPlanImproveSleep.collectAsStateWithLifecycle()

    LaunchedEffect(days, vm.activeStrapId) {
        importedNeedMinutes = runCatching {
            vm.repo.resolvedSeries(
                "sleep_need_min", "my-whoop", "0000-00-00", "9999-99-99", vm.activeStrapId,
            ).values.lastOrNull()?.second
        }.getOrNull()?.takeIf { it > 0.0 }
    }

    // Do not turn sleep duration into a precise sleep-need target. Without a recorded need value,
    // show the missing-data state and keep the wake plan editable.
    val needMinutes = importedNeedMinutes
    val planMinutes = needMinutes?.let { it + if (improveSleep) 60.0 else 0.0 }
    val (clock, canScheduleExact) = rememberSleepPlanClock(vm)
    val now = clock.toLocalDateTime()
    val wake = remember(now, strapAlarmEnabled, strapWeekdays, strapAlarmMinutes, strapOverrides, wakeMinutes) {
        nextSleepPlanWake(now, strapAlarmEnabled, strapWeekdays, strapAlarmMinutes, strapOverrides, wakeMinutes)
    }
    val scheduledWake = wake.minutes
    val wakeDateTime = wake.date.atStartOfDay().plusMinutes(scheduledWake.toLong())
    val nowMs = clock.toInstant().toEpochMilli()
    val strapCanArm = strapAlarmEnabled && !(liveState.whoop5Detected && !experimentalOn)
    val smartEpoch = if (strapCanArm) {
        nextSmartAlarmEpochSec(strapAlarmMinutes, strapWeekdays, nowMs, dayOverrides = strapOverrides)
    } else null
    val buzzEpoch = if (wakeBuzzEnabled && !(liveState.whoop5Detected && !experimentalOn)) nextDailyEpochSec(wakeMinutes, nowMs) else null
    val strapSlot = earliestStrapAlarmEpochSec(smartEpoch, buzzEpoch)?.let {
        Instant.ofEpochSecond(it).atZone(clock.zone)
    }
    val phoneAlarmStore = remember(context, phoneAlarmWindowMinutes) { SmartAlarmStore.from(context) }
    val phoneDeadlineMs = phoneAlarmStore.scheduledDeadlineMs
    val phoneStartMs = phoneAlarmStore.scheduledWindowStartMs
    val phoneWindowAvailable = phoneAlarmEnabled && canScheduleExact &&
        phoneDeadlineMs > nowMs && phoneStartMs in 1L..phoneDeadlineMs
    val phoneWindowInProgress = phoneWindowAvailable && phoneStartMs <= nowMs
    val phoneWakeStart = if (phoneWindowAvailable) Instant.ofEpochMilli(phoneStartMs).atZone(clock.zone) else null
    val phoneWakeDeadline = if (phoneWindowAvailable) Instant.ofEpochMilli(phoneDeadlineMs).atZone(clock.zone) else null
    val phoneTargetWake = if (phoneAlarmEnabled && canScheduleExact) {
        nextDailyEpochSec(wakeMinutes, nowMs)?.let { Instant.ofEpochSecond(it).atZone(clock.zone) }
    } else null
    val phoneAlarmWake = when {
        phoneWindowInProgress -> now.atZone(clock.zone)
        else -> phoneWakeStart ?: phoneTargetWake
    }
    val usePhoneWake = phoneAlarmWake != null && (phoneWindowInProgress || strapSlot == null || phoneAlarmWake.isBefore(strapSlot))
    val bedtimeWake = (if (usePhoneWake) phoneAlarmWake else strapSlot) ?: wakeDateTime.atZone(clock.zone)
    val suggestedBedtime = planMinutes?.let { bedtimeWake.minusMinutes(it.roundToInt().toLong()).toLocalDateTime() }
    var personalBedtime by key(wake, improveSleep) {
        rememberSaveable { mutableStateOf<Int?>(null) }
    }
    val shownBedtime = personalBedtime?.let {
        val wakeDay = bedtimeWake.toLocalDate()
        val picked = wakeDay.atTime(it / 60, it % 60)
        if (picked.toLocalTime().isAfter(bedtimeWake.toLocalTime())) picked.minusDays(1) else picked
    } ?: suggestedBedtime
    val locale = Locale.getDefault()
    val dateFormat = DateTimeFormatter.ofPattern("EEE d MMM", locale)
    val wakeWeekday = wake.date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
    fun formatOccurrence(time: ZonedDateTime): String =
        "${formatClock(time.hour * 60 + time.minute)} · ${time.format(dateFormat)}"
    val bedtimeLabel = when {
        personalBedtime != null && shownBedtime?.isBefore(now) == true -> "Personal bedtime has passed"
        personalBedtime != null -> "Personal bedtime"
        shownBedtime?.isBefore(now) == true -> "Suggested bedtime has passed"
        else -> "Suggested bedtime"
    }
    val buzzUsesPhoneTarget = tr("Wake buzz uses the daily phone target even when the phone alarm is off.")
    val strapConnectionStatus = when {
        liveState.whoop5Detected && !experimentalOn ->
            tr("On 5/MG, NOOP only sends the bracelet alarm command with Experimental mode enabled.")
        liveState.connected && !liveState.bonded ->
            tr("Bracelet connected. NOOP attempts to send the time when pairing completes.")
        liveState.connected ->
            tr("Bracelet connected. NOOP attempts to send the selected time over Bluetooth.")
        else -> tr("Bracelet offline. NOOP attempts to send the time when the bracelet reconnects and pairs.")
    }
    val strapCommandStatus = "$strapConnectionStatus ${tr("NOOP cannot confirm that the bracelet is armed.")}"

    NoopCard(tint = Palette.restColor) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionHeader(tr("Tonight's plan"))
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Palette.surfaceInset.copy(alpha = 0.45f)).padding(4.dp).selectableGroup(),
            ) {
                TonightGoalChip(
                    title = tr("Reach my need"), selected = !improveSleep,
                    modifier = Modifier.weight(1f), onClick = { vm.setSleepPlanImproveSleep(false) },
                )
                TonightGoalChip(
                    title = tr("Improve sleep\n+60 min in bed"),
                    selected = improveSleep,
                    modifier = Modifier.weight(1f), onClick = { vm.setSleepPlanImproveSleep(true) },
                )
            }
            if (improveSleep) ImproveSleepExplanation()
            val editBedtimeLabel = tr("Edit bedtime for this plan")
            val editWakeLabel = tr(when {
                wake.usesStrap -> "Edit bracelet wake time"
                phoneAlarmEnabled -> "Edit phone wake time"
                else -> "Edit wake target"
            })
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                if (shownBedtime != null) {
                    TonightTime(
                        label = tr(bedtimeLabel),
                        time = formatClock(shownBedtime.hour * 60 + shownBedtime.minute),
                        date = shownBedtime.format(dateFormat),
                        editLabel = editBedtimeLabel,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    ) {
                        TimePickerDialog(context, { _, h, m ->
                            if (vm.currentSleepPlanWake() == wake && vm.sleepPlanImproveSleep.value == improveSleep) {
                                personalBedtime = h * 60 + m
                            } else {
                                showSleepPlanChanged(context)
                            }
                        }, shownBedtime.hour, shownBedtime.minute, true).apply {
                            setTitle(editBedtimeLabel)
                            setMessage(tr("This personal time applies only to this plan. NOOP does not schedule a bedtime alarm."))
                        }.show()
                    }
                }
                TonightTime(
                    label = tr("Plan wake target"),
                    time = formatClock(scheduledWake),
                    date = wake.date.format(dateFormat),
                    editLabel = editWakeLabel,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    TimePickerDialog(context, { _, h, m ->
                        val picked = h * 60 + m
                        when {
                            vm.currentSleepPlanWake() != wake -> showSleepPlanChanged(context)
                            wake.usesStrap -> vm.setSmartAlarmDayOverride(wake.dayOfWeek, picked)
                            else -> vm.setPhoneAlarmTargetMinutes(picked)
                        }
                    }, scheduledWake / 60, scheduledWake % 60, true).apply {
                        setTitle(editWakeLabel)
                        if (wake.usesStrap) {
                            val overrideMessage = String.format(
                                locale, tr("This saves an override for every %1\$s, not only this occurrence."), wakeWeekday,
                            )
                            setMessage("$overrideMessage\n\n$strapCommandStatus")
                        } else {
                            val phoneStatus = tr(when {
                                !phoneAlarmEnabled -> "The phone alarm is off and stays off."
                                !vm.canScheduleExactAlarms() -> "The phone alarm is enabled, but Android has not granted permission to schedule exact alarms."
                                else -> "The phone alarm is enabled. NOOP uses this target to reschedule it."
                            })
                            setMessage(buildString {
                                append(tr("This saves the phone’s daily wake target."))
                                append(" ")
                                append(phoneStatus)
                                if (wakeBuzzEnabled) {
                                    append("\n\n")
                                    append(buzzUsesPhoneTarget)
                                    append(" ")
                                    append(strapCommandStatus)
                                }
                            })
                        }
                    }.show()
                }
            }
            val bedtimeBasis = if (suggestedBedtime != null && personalBedtime == null) tr(when {
                    phoneWindowInProgress -> "The phone alarm window is active. It could wake you at any point before its deadline; bedtime uses now as a conservative boundary."
                    usePhoneWake && phoneWakeStart != null -> "Suggested bedtime uses the start of the phone alarm window."
                    usePhoneWake -> "Suggested bedtime uses the enabled phone alarm target."
                    strapSlot != null -> "Suggested bedtime uses the earliest bracelet alarm target."
                    else -> "Suggested bedtime uses the plan wake target."
                }) else null
            val needBasis = when {
                importedNeedMinutes != null -> tr("Based on your recorded sleep need. This is a suggestion, not a guarantee.")
                else -> tr("Sleep need unavailable. Import a recorded sleep need to see a bedtime suggestion.")
            }
            Text(
                listOfNotNull(bedtimeBasis, needBasis).joinToString(" "),
                style = NoopType.caption,
                color = Palette.textTertiary,
            )
            HorizontalDivider(color = Palette.hairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .toggleable(value = strapAlarmEnabled, role = Role.Switch, onValueChange = vm::setSmartAlarmEnabled),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tr("Bracelet wake schedule"), style = NoopType.body, color = Palette.textPrimary)
                    Text(
                        if (strapAlarmEnabled) String.format(locale, tr("Default wake time: %1\$s"), formatClock(strapAlarmMinutes))
                        else tr("Bracelet wake schedule is off"),
                        style = NoopType.caption,
                        color = Palette.textTertiary,
                    )
                }
                Switch(
                    checked = strapAlarmEnabled,
                    onCheckedChange = null,
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            if (strapSlot != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        String.format(
                            locale, tr("Bracelet alarm target: %1\$s · %2\$s"),
                            formatClock(strapSlot.hour * 60 + strapSlot.minute), strapSlot.format(dateFormat),
                        ),
                        style = NoopType.body, color = Palette.textPrimary,
                    )
                    if (strapSlot.toLocalDateTime() != wakeDateTime) {
                        Text(tr("The bracelet target differs from the plan’s wake target."), style = NoopType.footnote, color = Palette.textTertiary)
                    }
                    if (phoneAlarmEnabled && canScheduleExact && phoneTargetWake != null) {
                        Text(
                            String.format(locale, tr("Enabled phone alarm target: %1\$s · %2\$s"),
                                formatClock(phoneTargetWake.hour * 60 + phoneTargetWake.minute), phoneTargetWake.format(dateFormat)),
                            style = NoopType.footnote, color = Palette.textTertiary,
                        )
                    }
                    if (wakeBuzzEnabled) {
                        Text(buzzUsesPhoneTarget, style = NoopType.footnote, color = Palette.textTertiary)
                    }
                    if (smartEpoch != null && buzzEpoch != null) {
                        Text(tr("The bracelet uses one alarm slot. NOOP selects the earlier of the schedule and the wake buzz."), style = NoopType.footnote, color = Palette.textTertiary)
                    }
                    Text(strapCommandStatus, style = NoopType.footnote, color = Palette.textTertiary)
                }
            }
            if ((strapAlarmEnabled || wakeBuzzEnabled) && (!phoneAlarmEnabled || !canScheduleExact)) {
                Text(tr("Keep a backup phone alarm."), style = NoopType.footnote, color = Palette.textTertiary)
            }
            HorizontalDivider(color = Palette.hairline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = tr("Set wake time and alarm"), onClick = onManageWake)
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tr("Set wake time and alarm"), style = NoopType.body, color = Palette.textPrimary)
                    Text(
                        String.format(locale, tr("Saved phone wake target: %1\$s"), formatClock(wakeMinutes)),
                        style = NoopType.caption,
                        color = Palette.textTertiary,
                    )
                    Text(
                        tr(if (phoneAlarmEnabled) "Phone alarm enabled" else "Phone alarm is off") +
                            " · " + tr(if (canScheduleExact) "Exact alarms allowed" else "Exact alarms blocked"),
                        style = NoopType.caption,
                        color = Palette.textTertiary,
                    )
                    if (phoneWakeStart != null && phoneWakeDeadline != null) {
                        Text(
                            String.format(
                                locale, tr("Saved phone alarm window: %1\$s to %2\$s"),
                                formatOccurrence(phoneWakeStart), formatOccurrence(phoneWakeDeadline),
                            ),
                            style = NoopType.caption,
                            color = Palette.textTertiary,
                        )
                    } else if (phoneAlarmEnabled && canScheduleExact) {
                        Text(tr("No upcoming phone alarm window is recorded."), style = NoopType.caption, color = Palette.textTertiary)
                    }
                }
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Palette.textTertiary,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (liveState.whoop5Detected && !experimentalOn && (strapAlarmEnabled || wakeBuzzEnabled)) {
                Text(
                    tr("Experimental mode is required for this strap alarm. It is saved but not armed on 5/MG."),
                    style = NoopType.footnote,
                    color = Palette.textTertiary,
                )
            }
        }
    }
}

/** Weekly advisory bedtimes derived from the existing strap wake schedule; bedtime is never armed. */
@Composable
internal fun WeeklySleepPlanCard(vm: AppViewModel) {
    val days by vm.recentDays.collectAsStateWithLifecycle()
    val improveSleep by vm.sleepPlanImproveSleep.collectAsStateWithLifecycle()
    val smartAlarm by vm.smartAlarmEnabled.collectAsStateWithLifecycle()
    val defaultWake by vm.smartAlarmMinutes.collectAsStateWithLifecycle()
    val weekdays by vm.smartAlarmWeekdays.collectAsStateWithLifecycle()
    val overrides by vm.smartAlarmDayOverrides.collectAsStateWithLifecycle()
    var importedNeedMinutes by remember { mutableStateOf<Double?>(null) }

    LaunchedEffect(days, vm.activeStrapId) {
        importedNeedMinutes = runCatching {
            vm.repo.resolvedSeries(
                "sleep_need_min", "my-whoop", "0000-00-00", "9999-99-99", vm.activeStrapId,
            ).values.lastOrNull()?.second
        }.getOrNull()?.takeIf { it > 0.0 }
    }

    val needMinutes = importedNeedMinutes
    val symbols = remember { DateFormatSymbols.getInstance(Locale.getDefault()).shortWeekdays }
    val weekOrder = listOf(
        Calendar.MONDAY, Calendar.TUESDAY, Calendar.WEDNESDAY, Calendar.THURSDAY,
        Calendar.FRIDAY, Calendar.SATURDAY, Calendar.SUNDAY,
    )

    NoopCard(padding = 20.dp, tint = Palette.restColor) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(tr("Weekly sleep plan"))
            Text(
                tr("This previews your saved strap schedule. Tonight's plan can use an earlier active phone or bracelet alarm. Bedtimes are suggestions only; NOOP does not schedule a bedtime alarm.") +
                    " " + tr("Adjust days and times in the card above."),
                style = NoopType.footnote,
                color = Palette.textTertiary,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Palette.surfaceInset.copy(alpha = 0.45f)).padding(4.dp).selectableGroup(),
            ) {
                TonightGoalChip(
                    title = tr("Reach my need"), selected = !improveSleep,
                    modifier = Modifier.weight(1f), onClick = { vm.setSleepPlanImproveSleep(false) },
                )
                TonightGoalChip(
                    title = tr("Improve sleep\n+60 min in bed"), selected = improveSleep,
                    modifier = Modifier.weight(1f), onClick = { vm.setSleepPlanImproveSleep(true) },
                )
            }
            if (improveSleep) ImproveSleepExplanation()
            weekOrder.forEach { dow ->
                val wake = effectiveSleepPlanWakeMinutes(dow, defaultWake, weekdays, overrides)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Palette.surfaceRaised)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        symbols.getOrNull(dow).orEmpty().ifBlank { dow.toString() }
                            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() },
                        style = NoopType.body,
                        color = if (wake == null) Palette.textTertiary else Palette.textPrimary,
                    )
                    val bedtime = wake?.let { suggestedSleepBedtimeMinutes(it, needMinutes, improveSleep) }
                    val times = when {
                        wake == null -> tr("Off")
                        bedtime == null -> "${tr("Bedtime unavailable")}  ·  ${formatClock(wake)}"
                        else -> "${formatClock(bedtime)}  →  ${formatClock(wake)}"
                    }
                    Text(
                        times,
                        style = NoopType.metricInline,
                        color = if (wake == null) Palette.textTertiary else Palette.textPrimary,
                        textAlign = TextAlign.End,
                    )
                }
            }
            Text(
                when {
                    !smartAlarm -> tr("The bracelet wake schedule is off. This is a preview of the saved schedule. Tonight’s plan uses the phone wake target.")
                    importedNeedMinutes != null -> tr("Bedtime and wake time. Based on recorded sleep need.")
                    else -> tr("Wake times are shown, but bedtime is unavailable without a recorded sleep need.")
                },
                style = NoopType.caption,
                color = Palette.textTertiary,
            )
        }
    }
}

@Composable
private fun ImproveSleepExplanation() {
    Text(
        tr("Adds 60 min in bed; it does not guarantee 60 min more sleep."),
        style = NoopType.footnote,
        color = Palette.textTertiary,
    )
}

@Composable
private fun TonightGoalChip(title: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Palette.hairlineStrong else Color.Transparent)
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            title,
            Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            style = NoopType.caption,
            color = if (selected) Palette.textPrimary else Palette.textSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
        )
    }
}

/** An editable time: the pencil and the filled control say it can be changed, without a separate link. */
@Composable
private fun TonightTime(
    label: String,
    time: String,
    date: String,
    editLabel: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Palette.surfaceInset.copy(alpha = 0.45f))
            .clickable(role = Role.Button, onClickLabel = editLabel, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = NoopType.caption, color = Palette.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                time,
                style = NoopType.number(30f, FontWeight.Bold),
                color = Palette.textPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Filled.Edit, contentDescription = null, tint = Palette.accent, modifier = Modifier.size(18.dp))
        }
        Text(date, style = NoopType.caption, color = Palette.textTertiary)
    }
}

@Composable
private fun rememberSleepPlanClock(vm: AppViewModel): Pair<ZonedDateTime, Boolean> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    fun readClock() = currentSleepPlanClock() to vm.canScheduleExactAlarms()
    var now by remember(vm) { mutableStateOf(readClock()) }
    DisposableEffect(context, lifecycle, vm) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                now = readClock()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) now = readClock()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            context.unregisterReceiver(receiver)
        }
    }
    return now
}

private fun currentSleepPlanClock(): ZonedDateTime = ZonedDateTime.now().withSecond(0).withNano(0)

private data class SleepPlanWake(val date: LocalDate, val minutes: Int, val usesStrap: Boolean) {
    val dayOfWeek: Int get() = date.dayOfWeek.value % 7 + 1 // Calendar weekday numbering starts on Sunday.
}

private fun AppViewModel.currentSleepPlanWake(): SleepPlanWake = nextSleepPlanWake(
    currentSleepPlanClock().toLocalDateTime(),
    smartAlarmEnabled.value,
    smartAlarmWeekdays.value,
    smartAlarmMinutes.value,
    smartAlarmDayOverrides.value,
    phoneAlarmTargetMinutes.value,
)

private fun nextSleepPlanWake(
    now: LocalDateTime,
    strapEnabled: Boolean,
    weekdays: Set<Int>,
    strapMinutes: Int,
    overrides: Map<Int, Int>,
    phoneMinutes: Int,
): SleepPlanWake {
    val today = now.toLocalDate()
    val minuteNow = now.hour * 60 + now.minute
    for (offset in 0..7) {
        val date = today.plusDays(offset.toLong())
        val wake = if (strapEnabled) {
            val dow = date.dayOfWeek.value % 7 + 1
            effectiveSleepPlanWakeMinutes(dow, strapMinutes, weekdays, overrides) ?: continue
        } else phoneMinutes
        if (offset > 0 || wake > minuteNow) return SleepPlanWake(date, wake, strapEnabled)
    }
    val fallback = overrides[today.dayOfWeek.value % 7 + 1] ?: strapMinutes
    return SleepPlanWake(today, fallback, strapEnabled)
}

private fun showSleepPlanChanged(context: Context) {
    Toast.makeText(context, tr("The plan changed. Open the editor again to save your change."), Toast.LENGTH_SHORT).show()
}

/** Effective saved strap wake time for a calendar weekday. Empty weekday selection means every day. */
internal fun effectiveSleepPlanWakeMinutes(
    dayOfWeek: Int,
    defaultWakeMinutes: Int,
    enabledWeekdays: Set<Int>,
    overrides: Map<Int, Int>,
): Int? {
    if (dayOfWeek !in 1..7 || (enabledWeekdays.isNotEmpty() && dayOfWeek !in enabledWeekdays)) return null
    return (overrides[dayOfWeek] ?: defaultWakeMinutes).coerceIn(0, 24 * 60 - 1)
}

/** Suggested bedtime, wrapping over midnight. The improvement goal adds time in bed, not sleep need. */
internal fun suggestedSleepBedtimeMinutes(
    wakeMinutes: Int,
    needMinutes: Double?,
    improveSleep: Boolean,
): Int? {
    if (needMinutes == null || !needMinutes.isFinite() || needMinutes <= 0.0) return null
    val target = needMinutes + if (improveSleep) 60.0 else 0.0
    return Math.floorMod(wakeMinutes.coerceIn(0, 24 * 60 - 1) - target.roundToInt(), 24 * 60)
}

private fun formatClock(minutes: Int): String {
    val value = Math.floorMod(minutes, 24 * 60)
    return String.format(Locale.getDefault(), "%02d:%02d", value / 60, value % 60)
}

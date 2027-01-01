@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nashrulmalik.awqat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.alarm.AlarmController
import com.nashrulmalik.awqat.alarm.AlarmNotice
import com.nashrulmalik.awqat.alarm.Sounds
import com.nashrulmalik.awqat.alarm.nameRes
import com.nashrulmalik.awqat.core.AlarmTime
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.core.nextRing
import com.nashrulmalik.awqat.data.Settings
import java.time.DayOfWeek
import java.time.Instant
import java.time.temporal.WeekFields
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

@Composable
fun AlarmScreen(
    settings: Settings,
    now: Instant,
    update: ((Settings) -> Settings) -> Unit,
    edit: (PrayerAlarm) -> Unit,
) {
    val context = LocalContext.current
    val formats = rememberFormats()
    val schedule = remember(settings) { settings.schedule }
    val zone = settings.place.zone

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.alarm), Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.headlineSmallEmphasized,
        )
        if (settings.alarms.any { it.enabled }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { AlarmPermissionCards() }
        }

        var version by remember { mutableStateOf(0) }
        val snoozed = remember(now, settings, version) { AlarmController(context).snoozed }
        if (snoozed != null) {
            ActionCard(
                AlarmController.title(context, formats, snoozed.alarm) + " · " +
                    stringResource(R.string.alarm_snoozed, formats.time(snoozed.at.atZone(zone).toLocalTime())),
                stringResource(R.string.alarm_stop),
            ) {
                AlarmController(context).cancelSnooze()
                update { it } // reschedules
                version++
            }
        }

        if (settings.alarms.isEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = MaterialTheme.shapes.extraLarge) {
                Text(
                    stringResource(R.string.alarm_empty), Modifier.fillMaxWidth().padding(24.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            // In the order of the day.
            val rows = settings.alarms.map { it to schedule.nextRing(it, now) }
                .sortedBy { (_, at) -> at?.atZone(zone)?.toLocalTime() }
            val controller = remember { AlarmController(context) }
            val nearest = remember(now, settings, version) { controller.next(now) }
                ?.takeIf { it != snoozed && it.at > now && it.at <= now + AlarmNotice.AHEAD } // as long as its notification
            val change = { edit: () -> Unit ->
                edit()
                update { it } // reschedules
                version++
            }
            rows.forEachIndexed { index, (alarm, at) ->
                val skipped = remember(now, settings, version) { controller.skipped(alarm) }?.takeIf { alarm.enabled && it == at }
                val description = AlarmController.describe(context, formats, alarm)
                SegmentedListItem(
                    onClick = { edit(alarm) },
                    shapes = ListItemDefaults.segmentedShapes(index, rows.size), colors = rowColors(),
                    verticalAlignment = Alignment.CenterVertically,
                    overlineContent = {
                        Column {
                            if (alarm.label.isNotEmpty()) {
                                Text(
                                    alarm.label, style = MaterialTheme.typography.titleMediumEmphasized,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(description)
                        }
                    },
                    supportingContent = {
                        Column {
                            Text(formats.days(alarm.days, stringResource(R.string.alarm_every_day)))
                            if (skipped != null) {
                                val again = schedule.nextRing(alarm, skipped)?.let { formats.weekday(it.atZone(zone).toLocalDate()) }
                                Text(
                                    listOfNotNull(stringResource(R.string.alarm_skipped), again?.let { stringResource(R.string.alarm_next, it) })
                                        .joinToString(" · "),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                SmallButton(R.string.alarm_unskip) { change { controller.unskip(alarm) } }
                            } else if (nearest?.alarm == alarm) {
                                SmallButton(R.string.alarm_skip) { change { controller.skip(nearest) } }
                            }
                        }
                    },
                    trailingContent = {
                        Switch(
                            alarm.enabled,
                            { on -> update { s -> s.withAlarm(alarm.copy(enabled = on)) } },
                            Modifier.semantics { contentDescription = AlarmController.title(context, formats, alarm) },
                        )
                    },
                ) {
                    Text(
                        at?.let { formats.time(it.atZone(zone).toLocalTime()) }.orEmpty(),
                        fontWeight = FontWeight.Medium, style = MaterialTheme.typography.headlineMediumEmphasized,
                        color = if (alarm.enabled && skipped == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
        Button(
            {
                val id = (settings.alarms.maxOfOrNull { it.id } ?: 0) + 1
                edit(PrayerAlarm(id, AlarmTime.FAJR, -30))
            },
            Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(24.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.alarm_add), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SmallButton(text: Int, onClick: () -> Unit) = FilledTonalButton(
    onClick, Modifier.padding(top = 4.dp).heightIn(min = 40.dp), contentPadding = PaddingValues(horizontal = 16.dp),
) { Text(stringResource(text)) }

private fun Settings.withAlarm(alarm: PrayerAlarm) =
    copy(alarms = if (alarms.any { it.id == alarm.id }) alarms.map { if (it.id == alarm.id) alarm else it } else alarms + alarm)

/** Fills the screen. Nothing changes until the user saves. */
@Composable
fun AlarmEditor(
    settings: Settings,
    now: Instant,
    start: PrayerAlarm,
    update: ((Settings) -> Settings) -> Unit,
    close: () -> Unit,
) {
    val existing = settings.alarms.any { it.id == start.id }
    var alarm by rememberSaveable { mutableStateOf(start) }
    var choosingSound by rememberSaveable { mutableStateOf(false) }
    val fields = rememberSaveableStateHolder()
    BackHandler(onBack = close)
    if (choosingSound) {
        SoundScreen(alarm.sound, { alarm = alarm.copy(sound = it) }) { choosingSound = false }
        return
    }

    Column(Modifier.fillMaxSize().imePadding().page()) { // keeps the label in sight above the keyboard
        Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(close) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close)) }
            Text(
                stringResource(if (existing) R.string.alarm_edit else R.string.alarm_add),
                Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
            if (existing) {
                TextButton({
                    update { s -> s.copy(alarms = s.alarms.filter { it.id != start.id }) }
                    close()
                }) { Text(stringResource(R.string.alarm_delete), color = MaterialTheme.colorScheme.error) }
            }
        }
        // Keeps what is not part of the alarm, such as how far the page was scrolled.
        fields.SaveableStateProvider("fields") {
            AlarmFields(settings, now, alarm, Modifier.weight(1f), { choosingSound = true }) { alarm = it }
        }
        Button(
            {
                update { it.withAlarm(alarm.copy(enabled = true, label = alarm.label.trim())) }
                close()
            },
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.alarm_save), style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun AlarmFields(
    settings: Settings,
    now: Instant,
    alarm: PrayerAlarm,
    modifier: Modifier,
    chooseSound: () -> Unit,
    onChange: (PrayerAlarm) -> Unit,
) {
    val context = LocalContext.current
    val formats = rememberFormats()
    val schedule = remember(settings) { settings.schedule }
    val next = remember(alarm, schedule, now) { schedule.nextRing(alarm, now) }?.atZone(settings.place.zone)
    // Before, at or after. The length is kept apart, so that it comes back after a visit to "at".
    val side = alarm.offset.sign
    var minutes by rememberSaveable { mutableIntStateOf(if (side == 0) 30 else abs(alarm.offset)) }
    fun set(newSide: Int, length: Int = minutes) {
        minutes = length
        onChange(alarm.copy(offset = newSide * length))
    }

    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.extraLarge) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(AlarmController.describe(context, formats, alarm), style = MaterialTheme.typography.titleMedium)
                    next?.let {
                        Text(
                            stringResource(R.string.alarm_next, formats.weekday(it.toLocalDate())),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                next?.let { Text(formats.time(it.toLocalTime()), style = MaterialTheme.typography.displaySmallEmphasized, maxLines = 1) }
            }
        }
        // In the order of the sentence they make: before, Fajr, 30 minutes.
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            listOf(
                Triple(-1, R.string.alarm_side_before, ButtonGroupDefaults.connectedLeadingButtonShapes()),
                Triple(0, R.string.alarm_side_at, ButtonGroupDefaults.connectedMiddleButtonShapes()),
                Triple(1, R.string.alarm_side_after, ButtonGroupDefaults.connectedTrailingButtonShapes()),
            ).forEach { (value, text, shapes) ->
                ToggleButton(
                    side == value, { set(value) }, Modifier.weight(1f), shapes = shapes,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) { Text(stringResource(text), maxLines = 1) }
            }
        }
        val times = AlarmTime.entries.filter { it != AlarmTime.IMSAK || settings.hasImsak || alarm.time == it }
        // A line each for the morning, the rest of the day and the night, or more where the names are long.
        val (night, day) = times.partition { it == AlarmTime.NIGHT_MIDDLE || it == AlarmTime.NIGHT_LAST_THIRD }
        val (morning, later) = day.partition { it < AlarmTime.DHUHR }
        Column {
            for (group in listOf(morning, later, night)) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                group.forEach { time ->
                    // An offset meant for a prayer makes no sense here, where most want the time itself.
                    val toExact = time.prayer == null && alarm.time.prayer != null
                    ToggleButton(
                        alarm.time == time,
                        { onChange(alarm.copy(time = time, offset = if (toExact) 0 else alarm.offset)) },
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        val name = stringResource(time.nameRes())
                        val short = if (time == AlarmTime.NIGHT_LAST_THIRD) stringResource(R.string.night_last_third_short) else name
                        Text(short, if (short == name) Modifier else Modifier.clearAndSetSemantics { contentDescription = name })
                    }
                }
            }
        }
        if (side != 0) {
            val gap = stringResource(R.string.alarm_gap)
            // The slider moves in steps of five minutes, the buttons by one.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StepButton(R.drawable.ic_remove, R.string.decrease, minutes > 1) { set(side, minutes - 1) }
                Slider(
                    minutes.toFloat(), { set(side, ((it / 5).roundToInt() * 5).coerceAtLeast(1)) },
                    Modifier.weight(1f).semantics { contentDescription = gap },
                    valueRange = 1f..PrayerAlarm.MAX_OFFSET.toFloat(),
                )
                StepButton(R.drawable.ic_add, R.string.increase, minutes < PrayerAlarm.MAX_OFFSET) { set(side, minutes + 1) }
            }
        }
        // What the switch returns to when it is turned off.
        var someDays by rememberSaveable {
            mutableStateOf(if (alarm.days.size < 7) alarm.days else DayOfWeek.entries.take(5).toSet())
        }
        // Not derived from the days, or the buttons would vanish under the finger that picks the seventh.
        var everyDay by rememberSaveable { mutableStateOf(alarm.days.size == 7) }
        var naming by rememberSaveable { mutableStateOf(false) }
        val silent = alarm.sound == PrayerAlarm.SILENT
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            SwitchRow(R.drawable.ic_calendar, R.string.alarm_every_day, everyDay, 0) { on ->
                everyDay = on
                onChange(alarm.copy(days = if (on) DayOfWeek.entries.toSet() else someDays))
            }
            if (!everyDay) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = ListItemDefaults.segmentedShapes(1, 5).shape) {
                    Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                        DayPicker(alarm.days, formats) {
                            if (it.size < 7) someDays = it
                            onChange(alarm.copy(days = it))
                        }
                    }
                }
            }
            ValueRow(R.drawable.ic_label, R.string.alarm_label, alarm.label.ifEmpty { "–" }) { naming = true }
            ValueRow(
                R.drawable.ic_ringing, R.string.alarm_sound,
                remember(alarm.sound) { Sounds.title(context, alarm.sound) ?: Sounds.title(context, null) }.orEmpty(), chooseSound,
            )
            // Of sound and vibration one always stays.
            SwitchRow(R.drawable.ic_vibrate, R.string.mode_vibrate, alarm.vibrate || silent, 3, !silent) { onChange(alarm.copy(vibrate = it)) }
        }
        if (naming) LabelDialog(alarm.label, { naming = false }) { onChange(alarm.copy(label = it)) }
    }
}

@Composable
private fun ValueRow(icon: Int, name: Int, value: String, onClick: () -> Unit) = SegmentedListItem(
    onClick = onClick,
    shapes = ListItemDefaults.segmentedShapes(1, 4), colors = rowColors(),
    verticalAlignment = Alignment.CenterVertically, contentPadding = ROW,
    leadingContent = { Icon(painterResource(icon), null, Modifier.size(24.dp)) },
    trailingContent = {
        Text(
            value, Modifier.widthIn(max = 180.dp), textAlign = TextAlign.End, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
        )
    },
) { Text(stringResource(name)) }

@Composable
private fun SwitchRow(icon: Int, name: Int, on: Boolean, index: Int, enabled: Boolean = true, onChange: (Boolean) -> Unit) = SegmentedListItem(
    checked = on, onCheckedChange = onChange, enabled = enabled,
    // The switch alone tells whether it is on, so that the rows look like one group.
    shapes = ListItemDefaults.segmentedShapes(index, 4).let { it.copy(selectedShape = it.shape) },
    colors = MaterialTheme.colorScheme.surfaceContainer.let {
        ListItemDefaults.segmentedColors(containerColor = it, selectedContainerColor = it, disabledContainerColor = it)
    },
    verticalAlignment = Alignment.CenterVertically, contentPadding = ROW,
    leadingContent = { Icon(painterResource(icon), null, Modifier.size(24.dp)) },
    trailingContent = { Switch(on, null, enabled = enabled) },
) { Text(stringResource(name)) }

private val ROW = PaddingValues(horizontal = 16.dp, vertical = 7.dp)

@Composable
private fun DayPicker(days: Set<DayOfWeek>, formats: Formats, onChange: (Set<DayOfWeek>) -> Unit) {
    val first = WeekFields.of(formats.locale).firstDayOfWeek
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        for (i in 0L..6L) {
            val day = first.plus(i)
            val on = day in days
            ToggleButton(
                on,
                // An alarm without days would never ring, so the last one stays.
                { if (!on) onChange(days + day) else if (days.size > 1) onChange(days - day) },
                Modifier.weight(1f),
                contentPadding = PaddingValues(0.dp),
                shapes = when (i) {
                    0L -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    6L -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                val name = formats.dayName(day)
                Text(formats.narrowDay(day), Modifier.clearAndSetSemantics { contentDescription = name }, maxLines = 1)
            }
        }
    }
}

@Composable
private fun LabelDialog(label: String, close: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(label) }
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton({ onSave(text.trim()); close() }) { Text(stringResource(R.string.alarm_save)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.alarm_label)) },
        text = { LabelInput(text) { text = it } },
    )
}

/** Free text, with the most common purposes one tap away. Outside the dialog so that tests can type in it. */
@Composable
internal fun LabelInput(label: String, onChange: (String) -> Unit) {
    val focus = LocalFocusManager.current
    val name = stringResource(R.string.alarm_label)
    Column {
        OutlinedTextField(
            label, { onChange(it.take(PrayerAlarm.MAX_LABEL)) },
            Modifier.fillMaxWidth().semantics { contentDescription = name },
            singleLine = true, shape = MaterialTheme.shapes.large,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { focus.clearFocus() },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.alarm_label_suhoor, R.string.alarm_label_wake, R.string.alarm_label_night).forEach {
                val text = stringResource(it)
                FilterChip(label == text, { onChange(if (label == text) "" else text) }, { Text(text) })
            }
        }
    }
}


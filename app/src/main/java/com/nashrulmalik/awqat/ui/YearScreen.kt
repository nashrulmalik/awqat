@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.nashrulmalik.awqat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.YearSeries
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.nameIn
import com.nashrulmalik.awqat.silence.nameRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import kotlin.math.roundToInt

@Composable
fun YearScreen(
    settings: Settings,
    now: Instant,
    focus: Prayer?,
    setFocus: (Prayer?) -> Unit,
    update: ((Settings) -> Settings) -> Unit,
) {
    val formats = rememberFormats()
    val today = now.atZone(settings.place.zone).toLocalDate()
    val params = settings.params
    val series by produceState<YearSeries?>(null, params, today.year) {
        value = withContext(Dispatchers.Default) { YearSeries(today.year, params) }
    }

    val window = windowSize()
    var selected by rememberSaveable { mutableIntStateOf(today.dayOfYear - 1) }
    var inSummer by rememberSaveable(params) { mutableStateOf(params.isSummerTime(today)) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page(if (window.hasPanes) 1240.dp else 840.dp)
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.year_title), style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(
                settings.place.nameIn(formats.locale) + " · " + series?.let { it.year.toString() }.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        PrayerPicker(focus, setFocus)

        val data = series
        if (data == null) {
            Box(Modifier.fillMaxWidth().height(300.dp), Alignment.Center) { LoadingIndicator() }
            return@Column
        }
        val saved = focus?.let { settings.pins[it] }
        val savedSummer = focus?.let { settings.summerPins[it] } ?: saved
        // Where the clocks change, each season has a pin of its own.
        val seasons = data.clockChanges.isNotEmpty()
        var standard by rememberSaveable(focus, saved, savedSummer, params) {
            mutableIntStateOf(focus?.let { saved ?: data.suggest(it, if (seasons) false else null) } ?: 0)
        }
        var summer by rememberSaveable(focus, saved, savedSummer, params) {
            mutableIntStateOf(focus?.let { if (seasons) savedSummer ?: data.suggest(it, true) else standard } ?: 0)
        }
        val pins = remember(data, standard, summer, seasons) { data.pins(standard, if (seasons) summer else standard) }
        val panes = window.hasPanes && focus != null
        Panes(panes, {
            ChartCard(data, focus, pins.takeIf { focus != null }, selected, { selected = it }, formats)
            if (panes) MonthTable(data, formats)
        }, {
            if (focus != null) {
                val season = if (seasons) inSummer else null
                PinCard(
                    data, focus, pins, season, { inSummer = it }, standard, summer,
                    isSaved = saved == standard && (!seasons || savedSummer == summer),
                    hasSaved = saved != null,
                    setDraft = { if (season == true) summer = it else standard = it }, formats, update,
                )
            }
            if (!panes) MonthTable(data, formats)
        }, gap = 0.dp)
    }
}

@Composable
private fun PrayerPicker(focus: Prayer?, setFocus: (Prayer?) -> Unit) {
    val options = listOf(null) + Prayer.obligatory
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { i, p ->
            ToggleButton(
                checked = focus == p,
                onCheckedChange = { setFocus(p) },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { Text(stringResource(p?.nameRes() ?: R.string.filter_all)) }
        }
    }
}

@Composable
private fun ChartCard(data: YearSeries, focus: Prayer?, pins: IntArray?, selected: Int, select: (Int) -> Unit, formats: Formats) {
    val index = selected.coerceAtMost(data.size - 1)
    Surface(
        Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(Modifier.padding(16.dp)) {
            // The value under the reader's finger; with all prayers shown it doubles as the legend.
            if (focus != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formats.day(data.date(index)), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(
                        formats.time(data.starts(focus)[index]) + " – " + formats.time(data.ends(focus)[index]),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                }
            } else {
                Text(formats.day(data.date(index)), style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Prayer.entries.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(lineColor(p), CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(p.nameRes()) + " " + formats.shortTime(data.starts(p)[index]),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            val description = if (focus == null) {
                stringResource(R.string.year_title)
            } else {
                val starts = data.starts(focus)
                stringResource(
                    R.string.chart_desc, stringResource(focus.nameRes()),
                    formats.time(starts.min()), formats.time(starts.max()),
                )
            }
            YearChart(
                data, focus, pins, index, select, formats, description,
                Modifier.fillMaxWidth().height(chartHeight(all = focus == null)),
            )
            Text(
                stringResource(R.string.chart_hint),
                Modifier.fillMaxWidth().padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (data.clockChanges.isNotEmpty()) {
                Text(
                    stringResource(R.string.clock_change, formats.days(data.clockChanges)),
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (focus != null) {
                val starts = data.starts(focus)
                val first = starts.indices.minBy { starts[it] }
                val last = starts.indices.maxBy { starts[it] }
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Stat(R.string.earliest, formats.time(starts[first]), formats.day(data.date(first)), Modifier.weight(1f))
                    Stat(R.string.latest, formats.time(starts[last]), formats.day(data.date(last)), Modifier.weight(1f))
                    Stat(R.string.shift, formats.duration(starts[last] - starts[first]), "", Modifier.weight(1f))
                }
            }
        }
    }
}

/** On a large screen a part of its height. */
@Composable
private fun chartHeight(all: Boolean): Dp {
    val window = windowSize()
    return when {
        !window.isLarge -> if (all) 360.dp else 260.dp
        all -> (window.height * 0.55f).coerceIn(220.dp, 560.dp)
        else -> (window.height * 0.4f).coerceIn(200.dp, 440.dp)
    }
}

@Composable
private fun Stat(label: Int, value: String, note: String, modifier: Modifier) {
    Column(modifier) {
        Text(
            stringResource(label), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.titleMediumEmphasized)
        if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.bodySmall)
    }
}

/** Which of the two pins is being set, each with its time. */
@Composable
private fun SeasonPicker(summerTime: Boolean, pick: (Boolean) -> Unit, summer: String, standard: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        for (season in listOf(true, false)) {
            ToggleButton(
                checked = summerTime == season,
                onCheckedChange = { pick(season) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
                shapes = if (season) {
                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                } else {
                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                },
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(if (season) R.string.season_summer else R.string.season_standard),
                        textAlign = TextAlign.Center,
                    )
                    Text(if (season) summer else standard, style = MaterialTheme.typography.titleMediumEmphasized)
                }
            }
        }
    }
}

@Composable
private fun PinCard(
    data: YearSeries,
    prayer: Prayer,
    pins: IntArray,
    summerTime: Boolean?,
    setSummerTime: (Boolean) -> Unit,
    standard: Int,
    summer: Int,
    isSaved: Boolean,
    hasSaved: Boolean,
    setDraft: (Int) -> Unit,
    formats: Formats,
    update: ((Settings) -> Settings) -> Unit,
) {
    val draft = if (summerTime == true) summer else standard
    val suggested = remember(data, prayer, summerTime) { data.suggest(prayer, summerTime) }
    val result = remember(data, prayer, pins) { data.analyse(prayer, pins) }
    val starts = remember(data, prayer, summerTime) { data.starts(prayer, summerTime) }
    val low = minOf((starts.min() - 30).floorDiv(5) * 5, draft)
    val high = maxOf((starts.max() + 90).floorDiv(5) * 5, draft)

    Surface(
        Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_pin), null, Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(if (summerTime == null) R.string.pin_title else R.string.pin_title_seasons),
                    style = MaterialTheme.typography.titleLargeEmphasized)
            }
            Text(
                stringResource(R.string.pin_desc, stringResource(prayer.nameRes())),
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (summerTime != null) {
                SeasonPicker(summerTime, setSummerTime, formats.time(summer), formats.time(standard))
            }
            Text(
                formats.time(draft),
                Modifier.fillMaxWidth().padding(top = 8.dp),
                style = MaterialTheme.typography.displayMediumEmphasized,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepButton(R.drawable.ic_remove, R.string.decrease, draft > low) { setDraft(draft - 5) }
                Slider(
                    value = draft.toFloat(),
                    onValueChange = { setDraft((it / 5).roundToInt() * 5) },
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    valueRange = low.toFloat()..high.toFloat(),
                )
                StepButton(R.drawable.ic_add, R.string.increase, draft < high) { setDraft(draft + 5) }
            }
            if (draft != suggested) {
                FilledTonalButton({ setDraft(suggested) }, Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)) {
                    Text(stringResource(R.string.pin_suggested, formats.time(suggested)))
                }
            }

            Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val good = result.fitsAllYear
                Box(
                    Modifier.size(40.dp).background(
                        if (good) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        if (good) MaterialShapes.Sunny.toShape() else MaterialShapes.Square.toShape(),
                    ),
                    Alignment.Center,
                ) {
                    Icon(
                        painterResource(if (good) R.drawable.ic_check else R.drawable.ic_close), null, Modifier.size(22.dp),
                        if (good) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onError,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    if (good) {
                        stringResource(R.string.pin_fits_all)
                    } else {
                        stringResource(
                            R.string.pin_fits_some, formats.number(result.validDays), formats.number(result.totalDays),
                        )
                    },
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
            }
            val body = MaterialTheme.typography.bodyMedium
            if (result.daysBeforeStart > 0) {
                Text(stringResource(R.string.pin_before, formats.number(result.daysBeforeStart)), style = body)
            }
            if (result.daysAfterEnd > 0) {
                Text(stringResource(R.string.pin_after, formats.number(result.daysAfterEnd)), style = body)
            }
            if (result.validDays > 0) {
                Text(stringResource(R.string.pin_wait, formats.duration(result.longestWait)), style = body)
            }
            if (!result.fitsAllYear) Text(stringResource(R.string.pin_note), style = body)
            if (prayer == Prayer.DHUHR) Text(stringResource(R.string.pin_friday), style = body)

            FlowRow(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val save = {
                    update {
                        it.copy(
                            pins = it.pins + (prayer to standard),
                            summerPins = if (summerTime == null) it.summerPins else it.summerPins + (prayer to summer),
                        )
                    }
                }
                Button(save, enabled = !isSaved) {
                    val times = if (summerTime == null) formats.time(standard) else formats.time(summer) + " / " + formats.time(standard)
                    Text(
                        when {
                            isSaved -> stringResource(R.string.pinned_at, times)
                            summerTime == null -> stringResource(R.string.pin_save)
                            else -> stringResource(R.string.pin_save_both)
                        },
                    )
                }
                if (hasSaved) {
                    OutlinedButton({ update { it.copy(pins = it.pins - prayer, summerPins = it.summerPins - prayer) } }) {
                        Text(stringResource(R.string.pin_remove))
                    }
                }
            }
        }
    }
}

@Composable
fun StepButton(icon: Int, label: Int, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(onClick, enabled = enabled) { Icon(painterResource(icon), stringResource(label)) }
}

/** The chart's numbers as text, for screen readers and exact reading. */
@Composable
private fun MonthTable(data: YearSeries, formats: Formats) {
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(stringResource(R.string.monthly), style = MaterialTheme.typography.titleMediumEmphasized)
        Spacer(Modifier.height(8.dp))
        TableRow("", Prayer.obligatory.map { stringResource(it.nameRes()) }, header = true)
        for (month in 1..12) {
            val day = data.date(0).withMonth(month)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TableRow(
                formats.month(day),
                Prayer.obligatory.map { formats.shortTime(data.starts(it)[day.dayOfYear - 1]) },
                header = false,
            )
        }
    }
}

@Composable
private fun TableRow(first: String, cells: List<String>, header: Boolean) {
    val style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(first, Modifier.weight(1.6f), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        cells.forEach {
            Text(
                it, Modifier.weight(1f), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
            )
        }
    }
}

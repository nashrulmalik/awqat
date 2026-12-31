@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nashrulmalik.awqat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.imsak
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.nameIn
import com.nashrulmalik.awqat.silence.SilenceController
import com.nashrulmalik.awqat.silence.nameRes
import java.time.Duration
import java.time.Instant
import java.util.TimeZone

@Composable
fun TodayScreen(
    settings: Settings,
    now: Instant,
    update: ((Settings) -> Settings) -> Unit,
    openLocation: () -> Unit,
    openYear: (Prayer?) -> Unit,
) {
    val formats = rememberFormats()
    val schedule = remember(settings) { settings.schedule }
    val zone = settings.place.zone
    val date = now.atZone(zone).toLocalDate()
    val day = remember(schedule, date) { schedule.day(date) }
    val next = remember(settings, now) { schedule.countdown(now, settings.showDhuha) }

    val panes = windowSize().hasPanes
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page(if (panes) 1040.dp else 640.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.padding(horizontal = 4.dp)) {
            Row(
                Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = openLocation).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_location), null, Modifier.size(24.dp), MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(settings.place.nameIn(formats.locale), style = MaterialTheme.typography.headlineSmallEmphasized)
            }
            Text(
                formats.fullDate(date) + " · " + formats.hijri(date, settings.hijriShift),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (settings.placeIsGuess) {
            ActionCard(stringResource(R.string.location_guess), stringResource(R.string.location), onClick = openLocation)
        }
        if (settings.hasTravelled()) {
            ActionCard(
                stringResource(R.string.zone_changed), stringResource(R.string.location),
                dismiss = { update { it.copy(phoneZone = TimeZone.getDefault().id) } },
                onClick = openLocation,
            )
        }

        val total = Duration.between(next.from, next.until).toMinutes().coerceAtLeast(1)
        val passed = Duration.between(next.from, now).toMinutes()
        // Round up, so that "1 min" shows until the time has really started.
        val left = ((Duration.between(now, next.until).seconds + 59) / 60).toInt()
        val nextName = when {
            next.prayer == null -> R.string.dhuha
            schedule.isJumuah(next.prayer, next.day.date) -> R.string.jumuah
            else -> next.prayer.nameRes()
        }
        Panes(panes, {
            val sky = if (settings.sky) remember(schedule, now) { Sky.at(now, schedule) } else null
            val late = remember(schedule, now) { Sky.late(now, schedule) }
            val skyColors = sky?.colors(late)
            val content = skyColors?.content ?: MaterialTheme.colorScheme.onPrimaryContainer
            val accent = skyColors?.content ?: MaterialTheme.colorScheme.primary
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer, contentColor = content,
                shape = MaterialTheme.shapes.extraLargeIncreased,
            ) {
                val picture = if (sky == null) Modifier else Modifier.skyCard(sky, skyColors!!, remember(schedule, now) { sunHeight(now, schedule) }, late)
                Column(picture.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                            // What the sky shows is the present, not the prayer to come.
                            val justRisen = remember(schedule, now) { Sky.isJustRisen(now, schedule) }
                            val prayerNow = remember(schedule, now) { Sky.prayerNow(now, schedule, settings.showDhuha) }
                            val present = when {
                                justRisen -> stringResource(R.string.no_voluntary)
                                prayerNow != null -> stringResource(R.string.time_now, stringResource(prayerNow))
                                else -> null
                            }
                            if (present != null) Text(present, style = MaterialTheme.typography.titleMedium)
                            Column {
                                Text(
                                    stringResource(nextName), fontWeight = FontWeight.Medium,
                                    style = MaterialTheme.typography.headlineLargeEmphasized,
                                )
                                Text(
                                    formats.time(next.until.atZone(zone).toLocalTime()),
                                    style = MaterialTheme.typography.displayMediumEmphasized, maxLines = 1,
                                )
                            }
                        }
                        // The sky has a mosque of its own.
                        if (sky == null) {
                            Box(
                                Modifier.size(56.dp)
                                    .background(MaterialTheme.colorScheme.primary, MaterialShapes.Cookie9Sided.toShape()),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painterResource(R.drawable.ic_mosque), null, Modifier.size(28.dp),
                                    MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearWavyProgressIndicator(
                        progress = { passed.toFloat() / total },
                        modifier = Modifier.fillMaxWidth(),
                        color = accent, trackColor = content.copy(alpha = 0.16f),
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            // Sunrise is not a prayer that starts but the end of Fajr.
                            if (next.prayer == Prayer.SUNRISE) {
                                stringResource(R.string.countdown_to, stringResource(nextName))
                            } else {
                                stringResource(R.string.starts_in)
                            },
                            Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            formats.duration(left),
                            Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLargeEmphasized,
                        )
                    }
                }
            }

            SilenceStatus(now, zone, formats, update)
            if (settings.noticePrayers.isNotEmpty()) NoticePermissionCard()
            if (settings.autoSilent && settings.silentPrayers.isNotEmpty()) FullSilenceCard(settings)
            if (settings.homeToggles && settings.legend && (settings.notice || settings.autoSilent)) {
                ToggleLegend(settings.notice, settings.autoSilent) { update { it.copy(legend = false) } }
            }
        }, {
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                val imsak = settings.hasImsak && settings.isRamadan(date)
                val dhuha = day.dhuha.takeIf { settings.showDhuha }
                val rows = Prayer.entries.size + listOf(imsak, dhuha != null).count { it }
                var row = 0
                if (imsak) {
                    TimeRow(R.string.imsak, day.imsak(), row++, rows, false, settings, formats) { openYear(Prayer.FAJR) }
                }
                Prayer.entries.forEach { prayer ->
                    if (prayer == Prayer.DHUHR && dhuha != null) {
                        val isNext = next.prayer == null && next.day.date == date
                        TimeRow(R.string.dhuha, dhuha, row++, rows, isNext, settings, formats) { openYear(null) }
                    }
                    val isNext = prayer == next.prayer && next.day.date == date
                    val jumuah = schedule.isJumuah(prayer, date)
                    val name = stringResource(if (jumuah) R.string.jumuah else prayer.nameRes())
                    val pin = schedule.pin(prayer, date)
                    SegmentedListItem(
                        selected = isNext,
                        onClick = { openYear(prayer.takeIf { it != Prayer.SUNRISE }) },
                        shapes = ListItemDefaults.segmentedShapes(row++, rows), colors = rowColors(),
                        verticalAlignment = Alignment.CenterVertically,
                        supportingContent = if (pin != null && !jumuah) {
                            { Text(stringResource(R.string.pinned_at, formats.time(pin))) }
                        } else {
                            null
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!settings.homeToggles) TurnedOff(prayer, name, settings)
                                Text(
                                    formats.time(day.instant(prayer).atZone(zone).toLocalTime()),
                                    style = MaterialTheme.typography.titleLargeEmphasized.evenDigits,
                                )
                                Spacer(Modifier.width(4.dp))
                                if (settings.homeToggles && prayer != Prayer.SUNRISE) {
                                    PrayerToggles(prayer, name, settings, update)
                                } else {
                                    ToggleSpace(settings)
                                }
                            }
                        },
                    ) { Text(name, style = MaterialTheme.typography.titleMedium) }
                }
            }
        })
    }
}

/** A time that is not one of the five prayers, so it has no icons. */
@Composable
private fun TimeRow(
    name: Int,
    at: Instant,
    index: Int,
    count: Int,
    isNext: Boolean,
    settings: Settings,
    formats: Formats,
    onClick: () -> Unit,
) {
    SegmentedListItem(
        selected = isNext,
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count), colors = rowColors(),
        verticalAlignment = Alignment.CenterVertically,
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    formats.time(at.atZone(settings.place.zone).toLocalTime()),
                    style = MaterialTheme.typography.titleLargeEmphasized.evenDigits,
                )
                Spacer(Modifier.width(4.dp))
                ToggleSpace(settings)
            }
        },
    ) { Text(stringResource(name), style = MaterialTheme.typography.titleMedium) }
}

/** As large as the icons of the other rows, to keep the times in one column and the rows equally high. */
@Composable
private fun ToggleSpace(settings: Settings) {
    val icons = if (settings.homeToggles) listOf(settings.notice, settings.autoSilent).count { it } else 0
    if (icons > 0) Spacer(Modifier.size(48.dp * icons, 48.dp))
}

/** The notification and the silence of one prayer, as far as these are in use. */
@Composable
internal fun PrayerToggles(prayer: Prayer, name: String, settings: Settings, update: ((Settings) -> Settings) -> Unit) {
    if (settings.notice) {
        PrayerToggle(
            R.drawable.ic_bell, R.drawable.ic_bell_off, stringResource(R.string.notice) + " · " + name,
            prayer in settings.noticeChoice,
        ) { on -> update { it.copy(noticeChoice = if (on) it.noticeChoice + prayer else it.noticeChoice - prayer) } }
    }
    if (settings.autoSilent) {
        PrayerToggle(
            R.drawable.ic_dnd, R.drawable.ic_dnd_off, stringResource(R.string.silence_during, name),
            prayer in settings.silentPrayers,
        ) { on -> update { it.copy(silentPrayers = if (on) it.silentPrayers + prayer else it.silentPrayers - prayer) } }
    }
}

@Composable
private fun PrayerToggle(iconOn: Int, iconOff: Int, description: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        FilledIconToggleButton(on, onChange) { Icon(painterResource(if (on) iconOn else iconOff), description) }
    }
}

/** What is off for a prayer, so that this is not forgotten while its icons are in the settings. */
@Composable
private fun TurnedOff(prayer: Prayer, name: String, settings: Settings) {
    if (prayer == Prayer.SUNRISE) return
    listOfNotNull(
        (R.drawable.ic_bell_off to stringResource(R.string.notice) + " · " + name)
            .takeIf { settings.notice && prayer !in settings.noticeChoice },
        (R.drawable.ic_dnd_off to stringResource(R.string.silence_during, name))
            .takeIf { settings.autoSilent && prayer !in settings.silentPrayers },
    ).forEach { (icon, text) ->
        Icon(painterResource(icon), text, Modifier.size(18.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
    }
}

/** Says what the icons in the list are for, until the user closes it. */
@Composable
private fun ToggleLegend(notice: Boolean, silence: Boolean, close: () -> Unit) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.toggles_hint), style = MaterialTheme.typography.bodyMedium, color = color)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                listOfNotNull(
                    (R.drawable.ic_bell to R.string.notice).takeIf { notice },
                    (R.drawable.ic_dnd to R.string.auto_silent).takeIf { silence },
                ).forEach { (icon, text) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(icon), null, Modifier.size(18.dp), MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(text), style = MaterialTheme.typography.labelLarge, color = color)
                    }
                }
            }
        }
        IconButton(close) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close), tint = color) }
    }
}

/** Shown while the phone is silenced by the app. */
@Composable
private fun SilenceStatus(
    now: Instant,
    zone: java.time.ZoneId,
    formats: Formats,
    update: ((Settings) -> Settings) -> Unit,
) {
    val context = LocalContext.current
    var version by remember { mutableStateOf(0) }
    val until = remember(now, version) { SilenceController(context).activeUntil } ?: return
    ActionCard(
        stringResource(R.string.auto_silent) + " · " +
            stringResource(R.string.silenced_until, formats.time(until.atZone(zone).toLocalTime())),
        stringResource(R.string.restore_sound),
    ) {
        SilenceController(context).dismiss(Instant.now())
        update { it } // applies the dismissal
        version++
    }
}

@Composable
fun ActionCard(text: String, action: String, dismiss: (() -> Unit)? = null, onClick: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.largeIncreased,
    ) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, top = 16.dp, end = 12.dp, bottom = 4.dp)) {
            Text(text, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.align(Alignment.End)) {
                val color = MaterialTheme.colorScheme.onTertiaryContainer
                if (dismiss != null) TextButton(dismiss) { Text(stringResource(R.string.close), color = color) }
                TextButton(onClick) { Text(action, color = color) }
            }
        }
    }
}

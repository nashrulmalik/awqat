@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nashrulmalik.awqat.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailDefaults
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.unit.sp
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.alarm.AlarmController
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.PrayerAlarm
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.nightMode
import com.nashrulmalik.awqat.notice.PinNotice
import com.nashrulmalik.awqat.notice.PrayerNotice
import com.nashrulmalik.awqat.refresh
import kotlinx.coroutines.delay
import java.time.Instant

enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int, @param:DrawableRes val selected: Int) {
    TODAY(R.string.nav_today, R.drawable.ic_today, R.drawable.ic_today_fill),
    YEAR(R.string.nav_year, R.drawable.ic_chart, R.drawable.ic_chart_fill),
    ALARM(R.string.alarm, R.drawable.ic_alarm, R.drawable.ic_alarm_fill),
    QIBLA(R.string.qibla, R.drawable.ic_qibla, R.drawable.ic_qibla_fill),
    SETTINGS(R.string.nav_settings, R.drawable.ic_settings, R.drawable.ic_settings_fill),
}

@Composable
fun AwqatRoot(
    startTab: Tab = Tab.TODAY,
    startPrayer: Prayer? = Prayer.DHUHR,
    clock: () -> Instant = Instant::now,
) {
    val context = LocalContext.current
    val store = remember { SettingsStore.get(context) }
    val settings by store.flow.collectAsStateWithLifecycle()
    val now by rememberNow(clock)
    var tab by rememberSaveable { mutableStateOf(startTab) }
    var editing by rememberSaveable { mutableStateOf<PrayerAlarm?>(null) }
    var yearPrayer by rememberSaveable { mutableStateOf(startPrayer) }
    var locating by rememberSaveable { mutableStateOf(false) }
    val update: ((Settings) -> Settings) -> Unit = { change -> store.updateAndRefresh(context, change) }
    BackHandler(enabled = tab != Tab.TODAY) { tab = Tab.TODAY }
    val rail = windowSize().isLarge && editing == null
    val nightMode = remember(settings, now) { settings.nightMode(now) }
    LaunchedEffect(nightMode) { AppCompatDelegate.setDefaultNightMode(nightMode) }
    val phase = if (settings.sky) remember(settings, now) { Sky.at(now, settings.schedule) } else null
    SkyTheme(phase) {
        if (locating) LocationDialog({ locating = false }, update)
        val background = MaterialTheme.colorScheme.background
        val sky = phase?.colors(remember(settings, now) { Sky.late(now, settings.schedule) })
        Row(if (sky == null) Modifier else Modifier.skyPage(sky, background)) {
            val container = if (sky == null) background else Color.Transparent
            if (rail) NavigationAtSide(tab, container) { tab = it }
            // The rail has already stayed clear of the edge it lies at.
            val edge = if (rail) WindowInsets.safeDrawing.only(WindowInsetsSides.Start) else WindowInsets()
            Scaffold(
                Modifier.weight(1f).consumeWindowInsets(edge),
                containerColor = container, contentColor = MaterialTheme.colorScheme.onBackground,
                bottomBar = {
                    if (editing == null && !rail) ShortNavigationBar {
                        Tab.entries.forEach {
                            ShortNavigationBarItem(
                                selected = tab == it,
                                onClick = { tab = it },
                                icon = { Icon(painterResource(if (tab == it) it.selected else it.icon), null) },
                                label = { NavLabel(stringResource(it.label)) },
                            )
                        }
                    }
                },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                    editing?.let {
                        AlarmEditor(settings, now, it, update) { editing = null }
                        return@Box
                    }
                    when (tab) {
                        Tab.TODAY -> TodayScreen(
                            settings, now, update,
                            openLocation = { locating = true },
                            openYear = { yearPrayer = it; tab = Tab.YEAR },
                        )
                        Tab.YEAR -> YearScreen(settings, now, yearPrayer, { yearPrayer = it }, update)
                        Tab.ALARM -> AlarmScreen(settings, now, update) { editing = it }
                        Tab.QIBLA -> QiblaScreen(settings) { locating = true }
                        Tab.SETTINGS -> SettingsScreen(settings, now, update)
                    }
                }
            }
        }
    }
}

private fun SettingsStore.updateAndRefresh(context: Context, change: (Settings) -> Settings) {
    update(change)
    AlarmController(context).skipPast(Instant.now())
    PrayerNotice(context).skipPast(Instant.now())
    PinNotice(context).skipPast(Instant.now())
    refresh(context, foreground = true)
}

@Composable
fun rememberFormats(): Formats {
    val context = LocalContext.current
    return remember(LocalConfiguration.current) { Formats(context) }
}

/** The current time, refreshed at every full minute while the screen is visible. */
@Composable
fun rememberNow(clock: () -> Instant) = LocalLifecycleOwner.current.let { owner ->
    produceState(clock(), owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = clock()
                delay(60_000 - value.toEpochMilli() % 60_000)
            }
        }
    }
}

@Composable
private fun NavigationAtSide(tab: Tab, container: Color, open: (Tab) -> Unit) = WideNavigationRail(
    colors = WideNavigationRailDefaults.colors(containerColor = container), arrangement = Arrangement.Center, contentPadding = PaddingValues(),
) {
    Tab.entries.forEach {
        WideNavigationRailItem(
            selected = tab == it,
            onClick = { open(it) },
            icon = { Icon(painterResource(if (tab == it) it.selected else it.icon), null) },
            label = { NavLabel(stringResource(it.label)) },
            railExpanded = false,
        )
    }
}

/** One line even in long languages: five tabs leave little room on a narrow phone. */
@Composable
private fun NavLabel(text: String) = Text(
    text, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 12.sp, stepSize = 0.5.sp),
)

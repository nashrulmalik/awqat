@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nashrulmalik.awqat.ui

import android.Manifest
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
import android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT
import android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS
import android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
import android.provider.Settings.EXTRA_APP_PACKAGE
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.canScheduleExact
import com.nashrulmalik.awqat.core.Method
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.DeviceLocation
import com.nashrulmalik.awqat.data.Place
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SilentMode
import com.nashrulmalik.awqat.data.ThemeChoice
import com.nashrulmalik.awqat.data.WidgetStyle
import com.nashrulmalik.awqat.data.WidgetTheme
import com.nashrulmalik.awqat.data.nameIn
import com.nashrulmalik.awqat.data.sortedFor
import com.nashrulmalik.awqat.notice.Greeting
import com.nashrulmalik.awqat.silence.SilenceController
import com.nashrulmalik.awqat.silence.nameRes
import com.nashrulmalik.awqat.widget.WidgetEditActivity
import com.nashrulmalik.awqat.widget.WidgetKind
import java.text.Normalizer
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.launch

private enum class Dialog { LOCATION, METHOD, ADJUST, LANGUAGE, THEME, PRIVACY, NICKNAME }

/** Keep in step with res/xml/locales_config.xml. */
val LANGUAGES = listOf(
    "ar", "bn", "de", "en", "es", "fa", "fr", "hi", "id", "it", "ja", "ko", "ms", "pt", "ru", "sw", "tr", "ur",
    "yo", "zh-Hans", "zh-Hant",
)

@Composable
fun SettingsScreen(settings: Settings, now: Instant, update: ((Settings) -> Settings) -> Unit) {
    val context = LocalContext.current
    val formats = rememberFormats()
    var dialog by rememberSaveable { mutableStateOf<Dialog?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        Text(
            stringResource(R.string.nav_settings), Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.headlineSmallEmphasized,
        )

        Spacer(Modifier.height(8.dp))
        val greets = settings.notice && Greeting.speaks(formats.locale)
        val noticeRows = if (!greets) 1 else if (settings.greeting) 3 else 2
        SegmentedListItem(
            checked = settings.notice,
            onCheckedChange = { on -> update { it.copy(notice = on) } },
            shapes = ListItemDefaults.segmentedShapes(0, noticeRows), colors = rowColors(),
            supportingContent = { Text(stringResource(R.string.notice_desc)) },
            trailingContent = { Switch(settings.notice, null) },
        ) { Text(stringResource(R.string.notice)) }
        if (greets) {
            SegmentedListItem(
                checked = settings.greeting,
                onCheckedChange = { on -> update { it.copy(greeting = on) } },
                shapes = ListItemDefaults.segmentedShapes(1, noticeRows), colors = rowColors(),
                supportingContent = { Text(stringResource(R.string.greeting_desc)) },
                trailingContent = { Switch(settings.greeting, null) },
            ) { Text(stringResource(R.string.greeting)) }
            if (settings.greeting) {
                val name = settings.nickname.ifEmpty { stringResource(R.string.nickname_empty) }
                Row1(stringResource(R.string.nickname), name, 2, noticeRows) { dialog = Dialog.NICKNAME }
            }
        }
        if (settings.notice) {
            NotificationCard(R.string.perm_notif_notice)
            if (!settings.autoSilent) ExactAlarmCard(R.string.perm_alarm_notice) // else asked for below
        }

        Spacer(Modifier.height(16.dp))
        val silentRows = if (settings.autoSilent) 4 else 1
        SegmentedListItem(
            checked = settings.autoSilent,
            onCheckedChange = { on -> update { it.copy(autoSilent = on) } },
            shapes = ListItemDefaults.segmentedShapes(0, silentRows), colors = rowColors(),
            supportingContent = { Text(stringResource(R.string.auto_silent_desc)) },
            trailingContent = { Switch(settings.autoSilent, null) },
        ) { Text(stringResource(R.string.auto_silent)) }
        if (settings.autoSilent) {
            SegmentedListItem(shapes = ListItemDefaults.segmentedShapes(1, silentRows), colors = rowColors()) {
                ModePicker(settings.silentMode) { mode -> update { it.copy(silentMode = mode) } }
            }
            DurationRow(
                stringResource(R.string.duration), settings.silentMinutes, 2, silentRows, formats,
            ) { minutes -> update { it.copy(silentMinutes = minutes) } }
            DurationRow(
                stringResource(R.string.duration) + " · " + stringResource(R.string.jumuah),
                settings.jumuahMinutes, 3, silentRows, formats,
            ) { minutes -> update { it.copy(jumuahMinutes = minutes) } }
            PermissionCards(settings)
        }

        if (settings.notice || settings.autoSilent) {
            Spacer(Modifier.height(16.dp))
            val rows = if (settings.homeToggles) 1 else 1 + Prayer.obligatory.size
            SegmentedListItem(
                checked = settings.homeToggles,
                onCheckedChange = { on -> update { it.copy(homeToggles = on) } },
                shapes = ListItemDefaults.segmentedShapes(0, rows), colors = rowColors(),
                supportingContent = { Text(stringResource(R.string.home_toggles_desc)) },
                trailingContent = { Switch(settings.homeToggles, null) },
            ) { Text(stringResource(R.string.home_toggles)) }
            if (!settings.homeToggles) Prayer.obligatory.forEachIndexed { index, prayer ->
                val name = stringResource(prayer.nameRes())
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(index + 1, rows), colors = rowColors(),
                    verticalAlignment = Alignment.CenterVertically,
                    trailingContent = { Row { PrayerToggles(prayer, name, settings, update) } },
                ) { Text(name) }
            }
        }

        Header(R.string.alarm_prayer)
        val place = listOf(settings.place.nameIn(formats.locale), country(settings.place))
            .filter { it.isNotEmpty() }.joinToString(" · ")
        Row1(stringResource(R.string.location), place, 0, 6) { dialog = Dialog.LOCATION }
        val auto = stringResource(R.string.automatic, settings.autoMethod.label)
        Row1(stringResource(R.string.method), settings.method?.label ?: auto, 1, 6) { dialog = Dialog.METHOD }
        SegmentedListItem(
            checked = settings.hanafi,
            onCheckedChange = { on -> update { it.copy(hanafi = on) } },
            shapes = ListItemDefaults.segmentedShapes(2, 6), colors = rowColors(),
            supportingContent = {
                Text(stringResource(if (settings.hanafi) R.string.asr_hanafi else R.string.asr_standard))
            },
            trailingContent = { Switch(settings.hanafi, null) },
        ) { Text(stringResource(R.string.asr_method) + " · " + stringResource(R.string.asr_hanafi)) }
        Row1(stringResource(R.string.adjustments), null, 3, 6) { dialog = Dialog.ADJUST }
        SegmentedListItem(
            checked = settings.showDhuha,
            onCheckedChange = { on -> update { it.copy(showDhuha = on) } },
            shapes = ListItemDefaults.segmentedShapes(4, 6), colors = rowColors(),
            supportingContent = { Text(stringResource(R.string.dhuha_show) + " " + stringResource(R.string.dhuha_desc)) },
            trailingContent = { Switch(settings.showDhuha, null) },
        ) { Text(stringResource(R.string.dhuha)) }
        val shift = settings.hijriShift
        SegmentedListItem(
            shapes = ListItemDefaults.segmentedShapes(5, 6), colors = rowColors(),
            verticalAlignment = Alignment.CenterVertically,
            supportingContent = { Text(formats.hijri(now.atZone(settings.place.zone).toLocalDate(), shift)) },
            trailingContent = {
                Stepper(formats.signed(shift), shift > -2, shift < 2) { step -> update { it.copy(hijriShift = shift + step) } }
            },
        ) { Text(stringResource(R.string.hijri_date)) }

        Header(R.string.widget_times)
        val checks = permissionChecks()
        val placed = remember(checks) { WidgetKind.placed(context) }
        val widgets = remember { AppWidgetManager.getInstance(context) }
        val canAdd = widgets?.isRequestPinAppWidgetSupported == true
        SegmentedListItem(
            checked = settings.widgetSunrise,
            onCheckedChange = { on -> update { it.copy(widgetSunrise = on) } },
            shapes = ListItemDefaults.segmentedShapes(0, 2), colors = rowColors(),
            trailingContent = { Switch(settings.widgetSunrise, null) },
            verticalAlignment = Alignment.CenterVertically,
        ) { Text(stringResource(R.string.sunrise)) }
        SegmentedListItem(
            checked = settings.widgetDhuha,
            onCheckedChange = { on -> update { it.copy(widgetDhuha = on) } },
            shapes = ListItemDefaults.segmentedShapes(1, 2), colors = rowColors(),
            trailingContent = { Switch(settings.widgetDhuha, null) },
            verticalAlignment = Alignment.CenterVertically,
        ) { Text(stringResource(R.string.dhuha)) }

        Spacer(Modifier.height(16.dp))
        val themed = canHaveTheme(settings.widgetStyle)
        val clear = settings.widgetStyle == WidgetStyle.CLEAR
        val before = if (themed || clear) 2 else 1
        val widgetRows = before + placed.size + if (canAdd) WidgetKind.entries.size else 0
        SegmentedListItem(
            shapes = ListItemDefaults.segmentedShapes(0, widgetRows), colors = rowColors(),
            supportingContent = {
                WidgetStylePicker(settings.widgetStyle, settings.widgetOutline) { style -> update { it.copy(widgetStyle = style) } }
            },
        ) { Text(stringResource(R.string.widget_style)) }
        if (themed) SegmentedListItem(
            shapes = ListItemDefaults.segmentedShapes(1, widgetRows), colors = rowColors(),
            supportingContent = { WidgetThemePicker(settings.widgetTheme) { theme -> update { it.copy(widgetTheme = theme) } } },
        ) { Text(stringResource(R.string.widget_theme)) }
        if (clear) WidgetOutlineSwitch(settings.widgetOutline, widgetRows) { on -> update { it.copy(widgetOutline = on) } }
        for ((index, widget) in placed.withIndex()) {
            Row1(stringResource(R.string.widget_edit), stringResource(widget.first.description), before + index, widgetRows) {
                context.startActivity(WidgetEditActivity.intent(context, widget.second))
            }
        }
        if (canAdd) {
            for ((index, kind) in WidgetKind.entries.withIndex()) {
                Row1(stringResource(R.string.add_widget), stringResource(kind.description), before + placed.size + index, widgetRows) {
                    widgets.requestPinAppWidget(ComponentName(context, kind.provider), null, null)
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
        Row1(
            stringResource(R.string.language),
            if (tag.isEmpty()) stringResource(R.string.system_default) else nativeName(formats.locale.toLanguageTag()),
            0, 4,
        ) { dialog = Dialog.LANGUAGE }
        Row1(stringResource(R.string.theme), stringResource(settings.theme.nameRes()), 1, 4) { dialog = Dialog.THEME }
        SegmentedListItem(
            checked = settings.sky,
            onCheckedChange = { on -> update { it.copy(sky = on) } },
            shapes = ListItemDefaults.segmentedShapes(2, 4), colors = rowColors(),
            supportingContent = { Text(stringResource(R.string.sky_desc)) },
            trailingContent = { Switch(settings.sky, null) },
        ) { Text(stringResource(R.string.sky)) }
        Row1(stringResource(R.string.privacy_policy), null, 3, 4) { dialog = Dialog.PRIVACY }
    }

    val close = { dialog = null }
    when (dialog) {
        null -> Unit
        Dialog.LOCATION -> LocationDialog(close, update)
        Dialog.METHOD -> ChoiceDialog(
            R.string.method,
            listOf<Pair<Method?, String>>(null to stringResource(R.string.automatic, settings.autoMethod.label)) +
                Method.entries.map { it to it.label },
            settings.method, close,
        ) { method -> update { it.copy(method = method) } }
        Dialog.PRIVACY -> PrivacyDialog(close)
        Dialog.NICKNAME -> NicknameDialog(settings.nickname, close) { name -> update { it.copy(nickname = name) } }
        Dialog.THEME -> ChoiceDialog(
            R.string.theme, ThemeChoice.entries.map { it to stringResource(it.nameRes()) }, settings.theme, close,
        ) { theme -> update { it.copy(theme = theme) } }
        Dialog.ADJUST -> AdjustDialog(settings, formats, close, update)
        Dialog.LANGUAGE -> {
            val current = AppCompatDelegate.getApplicationLocales()[0]?.let { l -> LANGUAGES.firstOrNull { matches(it, l) } }
            ChoiceDialog(
                R.string.language,
                listOf<Pair<String?, String>>(null to stringResource(R.string.system_default)) +
                    languagesByName(),
                current, close,
            ) { tag -> AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag.orEmpty())) }
        }
    }
}

@Composable
private fun NicknameDialog(current: String, close: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    val save = {
        onSave(Greeting.cleanName(name))
        close()
    }
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(save) { Text(stringResource(R.string.alarm_save)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.nickname)) },
        text = {
            OutlinedTextField(
                name, { name = it.take(Greeting.MAX_NAME) }, Modifier.fillMaxWidth(), singleLine = true,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions { save() },
            )
        },
    )
}

private fun ThemeChoice.nameRes() = when (this) {
    ThemeChoice.SYSTEM -> R.string.system_default
    ThemeChoice.SUN -> R.string.theme_sun
    ThemeChoice.LIGHT -> R.string.theme_light
    ThemeChoice.DARK -> R.string.theme_dark
}

private fun matches(tag: String, locale: Locale): Boolean {
    val l = Locale.forLanguageTag(tag)
    return l.language == locale.language && (l.script.isEmpty() || l.script == locale.script)
}

internal fun languagesByName() = LANGUAGES.map { it to nativeName(it) }.sortedBy { it.second.lowercase() }

internal fun nativeName(tag: String): String {
    val l = Locale.forLanguageTag(LANGUAGES.firstOrNull { matches(it, Locale.forLanguageTag(tag)) } ?: tag)
    if (l.language == Locale.forLanguageTag("id").language) return "Bahasa Indonesia" // Android says only "Indonesia"
    return l.getDisplayName(l).replaceFirstChar { it.titlecase(l) }
}

@Composable
private fun country(place: Place): String =
    if (place.country.isEmpty()) "" else Locale.Builder().setRegion(place.country).build().getDisplayCountry(rememberFormats().locale)

@Composable
private fun Header(title: Int) = Text(
    stringResource(title),
    Modifier.padding(start = 4.dp, top = 20.dp, bottom = 6.dp).semantics { heading() },
    style = MaterialTheme.typography.titleSmallEmphasized,
    color = MaterialTheme.colorScheme.primary,
)

@Composable
private fun Row1(title: String, value: String?, index: Int, count: Int, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count), colors = rowColors(),
        supportingContent = value?.let { { Text(it) } },
        trailingContent = { Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(24.dp)) },
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(title) }
}

@Composable
private fun ModePicker(mode: SilentMode, onChange: (SilentMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        ToggleButton(
            mode == SilentMode.VIBRATE, { onChange(SilentMode.VIBRATE) }, Modifier.weight(1f),
            icon = { Icon(painterResource(R.drawable.ic_vibrate), null, Modifier.size(20.dp)) },
            shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
        ) { Text(stringResource(R.string.mode_vibrate), maxLines = 1) }
        ToggleButton(
            mode == SilentMode.SILENT, { onChange(SilentMode.SILENT) }, Modifier.weight(1f),
            icon = { Icon(painterResource(R.drawable.ic_dnd), null, Modifier.size(20.dp)) },
            shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
        ) { Text(stringResource(R.string.mode_silent), maxLines = 1) }
    }
}

/** The second of [rows] rows, for widgets without a background. */
@Composable
internal fun WidgetOutlineSwitch(on: Boolean, rows: Int, onChange: (Boolean) -> Unit) = SegmentedListItem(
    checked = on,
    onCheckedChange = onChange,
    shapes = ListItemDefaults.segmentedShapes(1, rows), colors = rowColors(),
    trailingContent = { Switch(on, null) },
    verticalAlignment = Alignment.CenterVertically,
) { Text(stringResource(R.string.widget_outline)) }

/** Without a background the wallpaper decides. */
internal fun canHaveTheme(style: WidgetStyle) = style != WidgetStyle.CLEAR && WidgetTheme.isAvailable

@Composable
internal fun WidgetThemePicker(chosen: WidgetTheme, onChange: (WidgetTheme) -> Unit) {
    Row(
        Modifier.padding(top = 8.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        for (theme in WidgetTheme.entries) ToggleButton(
            theme == chosen, { onChange(theme) }, Modifier.weight(1f).semantics { role = Role.RadioButton },
            shapes = when (theme) {
                WidgetTheme.AUTO -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                WidgetTheme.LIGHT -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                WidgetTheme.DARK -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            },
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            val name = when (theme) {
                WidgetTheme.AUTO -> R.string.theme_auto
                WidgetTheme.LIGHT -> R.string.theme_light
                WidgetTheme.DARK -> R.string.theme_dark
            }
            Text(stringResource(name), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Each style as a small widget on a wallpaper. */
@Composable
internal fun WidgetStylePicker(chosen: WidgetStyle, outline: Boolean, onChange: (WidgetStyle) -> Unit) {
    // Four beside each other would be too narrow for their names.
    val styles = WidgetStyle.available
    Column(Modifier.padding(top = 8.dp).selectableGroup(), Arrangement.spacedBy(4.dp)) {
        for (row in styles.chunked(if (styles.size == 4) 2 else 3)) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (style in row) {
                val selected = style == chosen
                Column(
                    Modifier.weight(1f).clip(MaterialTheme.shapes.large)
                        .selectable(selected, role = Role.RadioButton) { onChange(style) }.padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val border = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                    Box(
                        Modifier.fillMaxWidth().height(72.dp).border(3.dp, border, MaterialTheme.shapes.large).padding(5.dp)
                            .clip(MaterialTheme.shapes.medium).background(PREVIEW_WALLPAPER).padding(horizontal = 6.dp),
                        Alignment.Center,
                    ) {
                        val clear = style == WidgetStyle.CLEAR
                        val background = when (style) {
                            WidgetStyle.SOLID -> colorResource(R.color.widget_background)
                            WidgetStyle.APP -> MaterialTheme.colorScheme.surfaceContainer
                            WidgetStyle.SEMI -> colorResource(R.color.widget_background_semi)
                            WidgetStyle.CLEAR -> Color.Transparent
                        }
                        Row(
                            Modifier.fillMaxWidth().height(32.dp).background(background, CircleShape)
                                .border(1.dp, if (clear && outline) Color.White.copy(alpha = 0.7f) else Color.Transparent, CircleShape)
                                .padding(start = 10.dp, end = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Lines instead of text, since there is no room for it on a narrow screen.
                            val line = when (style) {
                                WidgetStyle.CLEAR -> Color.White
                                WidgetStyle.APP -> MaterialTheme.colorScheme.onSurface
                                else -> colorResource(R.color.widget_time)
                            }
                            Column(Modifier.weight(1f).padding(end = 6.dp), Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.fillMaxWidth(0.9f).height(6.dp).background(line, CircleShape))
                                Box(Modifier.fillMaxWidth(0.6f).height(3.dp).background(line.copy(alpha = 0.7f), CircleShape))
                            }
                            val ring = when (style) {
                                WidgetStyle.CLEAR -> Color.White
                                WidgetStyle.APP -> MaterialTheme.colorScheme.primary
                                else -> colorResource(R.color.widget_next)
                            }
                            Box(Modifier.size(20.dp).border(3.dp, ring, CircleShape))
                        }
                    }
                    Text(
                        stringResource(style.nameRes()), Modifier.padding(top = 4.dp), textAlign = TextAlign.Center,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium.copy(hyphens = Hyphens.Auto),
                    )
                }
            }
        }
    }
}

internal val PREVIEW_WALLPAPER = Brush.linearGradient(listOf(Color(0xFF3F7FB8), Color(0xFF2A9D8F), Color(0xFF14506B)))

private fun WidgetStyle.nameRes() = when (this) {
    WidgetStyle.SOLID -> R.string.style_solid
    WidgetStyle.APP -> R.string.style_app
    WidgetStyle.SEMI -> R.string.style_semi
    WidgetStyle.CLEAR -> R.string.style_clear
}

@Composable
private fun DurationRow(title: String, minutes: Int, index: Int, count: Int, formats: Formats, onChange: (Int) -> Unit) {
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index, count), colors = rowColors(),
        verticalAlignment = Alignment.CenterVertically,
        trailingContent = {
            Stepper(formats.duration(minutes), minutes > 5, minutes < 120) { onChange(minutes + it * 5) }
        },
    ) { Text(title) }
}

@Composable
private fun Stepper(value: String, canDecrease: Boolean, canIncrease: Boolean, onStep: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton(R.drawable.ic_remove, R.string.decrease, canDecrease) { onStep(-1) }
        Text(
            value, Modifier.widthIn(min = 64.dp).padding(horizontal = 4.dp),
            style = MaterialTheme.typography.titleMediumEmphasized, textAlign = TextAlign.Center,
        )
        StepButton(R.drawable.ic_add, R.string.increase, canIncrease) { onStep(1) }
    }
}

/** One card for each permission still missing; they disappear once granted. */
@Composable
private fun PermissionCards(settings: Settings) {
    FullSilenceCard(settings)
    ExactAlarmCard(R.string.perm_alarm)
    if (!settings.notice) NotificationCard(R.string.perm_notif) // else asked for above
}

/** Without this permission the phone only vibrates, although the user chose silence. */
@Composable
fun FullSilenceCard(settings: Settings) {
    val context = LocalContext.current
    val checks = permissionChecks()
    val dnd = remember(checks) { SilenceController(context).canSilenceFully }
    if (settings.silentMode == SilentMode.SILENT && !dnd) {
        ActionCard(stringResource(R.string.perm_dnd), stringResource(R.string.allow)) {
            context.open(Intent(ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
        }
    }
}

/** The same for the notification that a prayer has begun, but one at a time to leave room on the first page. */
@Composable
fun NoticePermissionCard() = NotificationCard(R.string.perm_notif_notice) { ExactAlarmCard(R.string.perm_alarm_notice) }

/** The same for the alarms the user sets. */
@Composable
fun AlarmPermissionCards() {
    val context = LocalContext.current
    ExactAlarmCard(R.string.perm_alarm_ring)
    NotificationCard(R.string.perm_notif_ring)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val checks = permissionChecks()
        val full = remember(checks) { context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent() }
        if (!full) {
            ActionCard(stringResource(R.string.perm_full_screen), stringResource(R.string.allow)) {
                context.open(Intent(ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, context.packageUri))
            }
        }
    }
}

/** Changes whenever the user comes back to the app, perhaps from granting a permission. */
@Composable
private fun permissionChecks(): Int {
    var checks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        checks++
        onPauseOrDispose { }
    }
    return checks
}

@Composable
private fun ExactAlarmCard(text: Int) {
    val context = LocalContext.current
    val checks = permissionChecks()
    val exact = remember(checks) { canScheduleExact(context) }
    if (!exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ActionCard(stringResource(text), stringResource(R.string.allow)) {
            context.open(Intent(ACTION_REQUEST_SCHEDULE_EXACT_ALARM, context.packageUri))
        }
    }
}

@Composable
private fun NotificationCard(text: Int, otherwise: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val checks = permissionChecks()
    var answers by remember { mutableIntStateOf(0) }
    val settingsPage = Intent(ACTION_APP_NOTIFICATION_SETTINGS).putExtra(EXTRA_APP_PACKAGE, context.packageName)
    val ask = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        answers++
        // After two refusals Android no longer asks, so lead to the settings page instead.
        if (!granted) context.open(settingsPage)
    }
    val allowed = remember(checks, answers) { NotificationManagerCompat.from(context).areNotificationsEnabled() }
    if (!allowed) {
        ActionCard(stringResource(text), stringResource(R.string.allow)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                context.open(settingsPage)
            }
        }
    } else {
        otherwise()
    }
}

private val Context.packageUri: Uri get() = Uri.fromParts("package", packageName, null)

private fun Context.open(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Some devices lack the page; the card stays visible.
    }
}

@Composable
private fun <T> ChoiceDialog(title: Int, options: List<Pair<T, String>>, selected: T, close: () -> Unit, onPick: (T) -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(title)) },
        text = {
            LazyColumn {
                items(options) { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(value == selected, role = Role.RadioButton) { onPick(value); close() },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(value == selected, null, Modifier.padding(end = 16.dp))
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
    )
}

/** The same text as docs/privacy/index.html; a test keeps them equal. */
@Composable
private fun PrivacyDialog(close: () -> Unit) {
    val resources = LocalResources.current
    val text = remember(resources) { resources.openRawResource(R.raw.privacy).bufferedReader().use { it.readText() } }
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.privacy_policy)) },
        text = { Text(text.trim(), Modifier.verticalScroll(rememberScrollState())) },
    )
}

@Composable
private fun AdjustDialog(
    settings: Settings, formats: Formats, close: () -> Unit, update: ((Settings) -> Settings) -> Unit,
) {
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.adjustments)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Prayer.entries.forEach { p ->
                    val value = settings.offsets[p] ?: 0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(p.nameRes()), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Stepper(formats.signed(value), value > -30, value < 30) { step ->
                            update { it.copy(offsets = it.offsets + (p to value + step)) }
                        }
                    }
                }
            }
        },
    )
}

/** Without accents, vowel signs and hamzas, and with the Arabic endings that are often typed alike. */
private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    .replace('ة', 'ه').replace('ى', 'ي').lowercase()

/** Lets the user take the phone's location or choose a city. */
@Composable
internal fun LocationDialog(close: () -> Unit, update: ((Settings) -> Settings) -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.location)) },
        text = {
            PlacePicker { place ->
                update { it.copy(place = place, placeIsGuess = false, phoneZone = TimeZone.getDefault().id) }
                close()
            }
        },
    )
}

/** Outside the dialog so that tests can type in it. */
@Composable
internal fun PlacePicker(onPick: (Place) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val locale = rememberFormats().locale
    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun locate() {
        searching = true
        failed = false
        scope.launch {
            val place = DeviceLocation.find(context)
            searching = false
            if (place == null) failed = true else onPick(place)
        }
    }
    val ask = rememberLauncherForActivityResult(RequestPermission()) { if (it) locate() else failed = true }
    val entries = remember(locale) {
        Places.sortedFor(locale).map { it to Locale.Builder().setRegion(it.country).build().getDisplayCountry(locale) }
    }
    val found = remember(query, entries) {
        val q = plain(query.trim())
        entries.filter { (place, country) ->
            listOf(place.nameIn(locale), place.name, country).any { plain(it).contains(q) }
        }
    }

    Column {
        TextButton(
            { if (DeviceLocation.allowed(context)) locate() else ask.launch(DeviceLocation.PERMISSION) },
            enabled = !searching,
        ) {
            if (searching) {
                LoadingIndicator(Modifier.size(24.dp))
            } else {
                Icon(painterResource(R.drawable.ic_location), null, Modifier.size(20.dp))
            }
            Text(stringResource(R.string.use_device_location), Modifier.padding(start = 8.dp))
        }
        if (failed) {
            Text(
                stringResource(R.string.location_failed), Modifier.padding(bottom = 8.dp),
                color = MaterialTheme.colorScheme.error,
            )
        }
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.search_city)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(24.dp)) },
        )
        LazyColumn(Modifier.padding(top = 8.dp)) {
            items(found) { (place, country) ->
                Column(
                    Modifier.fillMaxWidth().selectable(false, role = Role.Button) { onPick(place) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                ) {
                    Text(place.nameIn(locale), style = MaterialTheme.typography.bodyLarge)
                    Text(country, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

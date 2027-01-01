@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nashrulmalik.awqat.ui

import android.annotation.SuppressLint
import android.content.Context
import android.util.SizeF
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.WidgetStyle
import com.nashrulmalik.awqat.widget.WidgetKind
import java.time.Instant

/** What can be changed for one widget. Null makes it follow the settings again; [own] is whether it does not. */
@Composable
fun WidgetEditor(
    kind: WidgetKind, size: SizeF, options: WidgetOptions, own: Boolean, now: Instant, close: () -> Unit, update: (WidgetOptions?) -> Unit,
) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.safeDrawingPadding().page().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.widget_edit), Modifier.padding(horizontal = 4.dp).semantics { heading() },
                style = MaterialTheme.typography.headlineMediumEmphasized,
            )
            Text(
                stringResource(R.string.widget_edit_desc), Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 16.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Preview(kind, size, options, now)

            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                val themed = canHaveTheme(options.style)
                val clear = options.style == WidgetStyle.CLEAR
                val count = if (themed || clear) 2 else 1
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(0, count), colors = rowColors(),
                    supportingContent = { WidgetStylePicker(options.style, options.outline) { update(options.copy(style = it)) } },
                ) { Text(stringResource(R.string.widget_style)) }
                if (themed) SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(1, count), colors = rowColors(),
                    supportingContent = { WidgetThemePicker(options.theme) { update(options.copy(theme = it)) } },
                ) { Text(stringResource(R.string.widget_theme)) }
                if (clear) WidgetOutlineSwitch(options.outline, count) { update(options.copy(outline = it)) }
            }

            Spacer(Modifier.height(16.dp))
            val switches = buildList {
                if (kind.canShowPlace) add(Choice(R.string.widget_place, options.place) { options.copy(place = it) })
                add(Choice(R.string.widget_countdown, options.countdown) { options.copy(countdown = it) })
                if (kind.canShowSunrise) add(Choice(R.string.sunrise, options.sunrise) { options.copy(sunrise = it) })
                add(Choice(R.string.dhuha, options.dhuha) { options.copy(dhuha = it) })
            }
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                for ((index, choice) in switches.withIndex()) {
                    SegmentedListItem(
                        checked = choice.on,
                        onCheckedChange = { update(choice.change(it)) },
                        shapes = ListItemDefaults.segmentedShapes(index, switches.size), colors = rowColors(),
                        trailingContent = { Switch(choice.on, null) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) { Text(stringResource(choice.label)) }
                }
            }
            TextButton({ update(null) }, Modifier.padding(top = 8.dp), enabled = own) { Text(stringResource(R.string.widget_reset)) }
        }
        Button(close, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(stringResource(R.string.close)) }
    }
}

private class Choice(val label: Int, val on: Boolean, val change: (Boolean) -> WidgetOptions)

/** The widget itself, in its own size or as wide as fits, drawn again whenever [now] moves on. */
@Composable
private fun Preview(kind: WidgetKind, size: SizeF, options: WidgetOptions, now: Instant) = BoxWithConstraints(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(PREVIEW_WALLPAPER).padding(16.dp),
    Alignment.Center,
) {
    // Not the activity's: AppCompat's views refuse remote calls, and most widgets follow the phone's theme, not the app's.
    val app = LocalContext.current.applicationContext
    val views = remember(kind, size, options, now) { kind.preview(app, Instant.now(), size, options) }
    val scale = minOf(1f, maxWidth.value / size.width, MAX_HEIGHT / size.height)
    Box(Modifier.size((size.width * scale).dp, (size.height * scale).dp), Alignment.Center) {
        AndroidView(
            ::Untouchable, Modifier.requiredSize(size.width.dp, size.height.dp).scale(scale),
            update = {
                if (it.tag === views) return@AndroidView
                it.tag = views
                it.removeAllViews()
                it.addView(views.apply(app, it))
            },
        )
    }
}

private const val MAX_HEIGHT = 320f

/** A picture only: a touch would open the app. */
@SuppressLint("ViewConstructor")
private class Untouchable(context: Context) : FrameLayout(context) {
    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun dispatchTouchEvent(event: MotionEvent) = false
}

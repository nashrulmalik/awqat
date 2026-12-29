@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nashrulmalik.awqat.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.Qibla
import com.nashrulmalik.awqat.data.Compass
import com.nashrulmalik.awqat.data.CompassReading
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.nameIn
import kotlin.math.abs
import kotlin.math.roundToInt

/** Closer than this the approximate location says nothing about the direction. */
private const val NEAR_KM = 10

@Composable
fun QiblaScreen(settings: Settings, openLocation: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val reading = remember { mutableStateOf<CompassReading?>(null) }
    val compass = remember(settings.place) {
        Compass(context, settings.place, { view.display?.rotation ?: 0 }) { reading.value = it }
    }
    LifecycleResumeEffect(compass) {
        compass.start()
        onPauseOrDispose { compass.stop() }
    }
    QiblaContent(settings, compass.available, reading, openLocation)
}

private enum class Hint(val text: Int) {
    FLAT(R.string.qibla_flat), FACING(R.string.qibla_facing), LEFT(R.string.qibla_left), RIGHT(R.string.qibla_right),
}

@Composable
fun QiblaContent(
    settings: Settings,
    hasCompass: Boolean,
    reading: State<CompassReading?>,
    openLocation: () -> Unit,
) {
    val formats = rememberFormats()
    val place = settings.place
    val bearing = remember(place) { Qibla.bearing(place.latitude, place.longitude) }
    val distance = remember(place) { Qibla.distanceKm(place.latitude, place.longitude) }

    val window = windowSize()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).page(if (window.hasPanes) 1040.dp else 640.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(stringResource(R.string.qibla), style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(
                place.nameIn(formats.locale), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (settings.placeIsGuess) {
            ActionCard(stringResource(R.string.location_guess), stringResource(R.string.location), onClick = openLocation)
        }
        if (distance < NEAR_KM) {
            Notice(R.string.qibla_near)
            return@Column
        }

        // The heading changes many times a second. Only the drawing reads it, the texts read these.
        val hint by remember(bearing, hasCompass) {
            var facing = false
            derivedStateOf {
                val r = reading.value ?: return@derivedStateOf null
                val turn = Qibla.turn(r.heading.toDouble(), bearing)
                facing = abs(turn) <= if (facing) 5 else 3 // no flicker at the edge
                when {
                    !r.flat -> Hint.FLAT
                    facing -> Hint.FACING
                    turn < 0 -> Hint.LEFT
                    else -> Hint.RIGHT
                }
            }
        }
        val poor by remember { derivedStateOf { reading.value?.accurate == false } }
        val haptics = LocalHapticFeedback.current
        LaunchedEffect(hint) {
            if (hint == Hint.FACING) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        }

        if (!hasCompass) Notice(R.string.qibla_no_compass)
        if (poor) Notice(R.string.qibla_calibrate)

        val most = when {
            // Below the title there is not much height left.
            window.hasPanes -> (window.height - 170.dp).coerceIn(280.dp, 560.dp)
            window.isLarge -> 520.dp
            else -> 420.dp
        }
        Panes(window.hasPanes, {
            Dial(
                bearing.toFloat(), hint == Hint.FACING,
                Modifier.align(Alignment.CenterHorizontally).widthIn(max = most).fillMaxWidth().aspectRatio(1f),
            ) { reading.value?.heading ?: 0f }
        }, {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                hint?.let {
                    Text(
                        stringResource(it.text),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        color = if (it == Hint.FACING) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
                Text(
                    stringResource(R.string.qibla_angle, formats.number(bearing.roundToInt()) + "°"),
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(R.string.qibla_distance, formats.kilometres(distance.roundToInt())),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }, Alignment.CenterVertically)
    }
}

@Composable
private fun Notice(text: Int) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.largeIncreased) {
        Text(stringResource(text), Modifier.fillMaxWidth().padding(20.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/**
 * The fixed mark at the top is where the phone points. The disc turns against the phone, with an arrow at true
 * north and the Kaaba at the qibla, so the user turns until the Kaaba meets the mark.
 */
@Composable
private fun Dial(bearing: Float, facing: Boolean, modifier: Modifier, heading: () -> Float) {
    val scheme = MaterialTheme.colorScheme
    val disc by animateColorAsState(if (facing) scheme.primaryContainer else scheme.surfaceContainer)
    val shape = MaterialShapes.Cookie12Sided.toShape()
    val kaaba = painterResource(R.drawable.ic_kaaba)
    val north = painterResource(R.drawable.ic_north)

    Canvas(modifier) {
        val inset = 28.dp.toPx()
        val radius = size.minDimension / 2 - inset
        drawLine(
            if (facing) scheme.primary else scheme.onSurface,
            Offset(center.x, 2.dp.toPx()), Offset(center.x, inset - 6.dp.toPx()), 8.dp.toPx(), StrokeCap.Round,
        )
        rotate(-heading()) {
            translate(inset, inset) {
                val inner = Size(size.width - 2 * inset, size.height - 2 * inset)
                drawOutline(shape.createOutline(inner, layoutDirection, this), disc)
            }
            for (angle in 0 until 360 step 15) {
                rotate(angle.toFloat()) {
                    val top = center.y - radius + 22.dp.toPx()
                    val length = if (angle % 90 == 0) 12.dp else 6.dp
                    drawLine(
                        scheme.outline, Offset(center.x, top), Offset(center.x, top + length.toPx()),
                        2.dp.toPx(), StrokeCap.Round,
                    )
                }
            }
            icon(north, radius - 62.dp.toPx(), 28.dp, scheme.onSurfaceVariant)
            rotate(bearing) {
                val at = Offset(center.x, center.y - radius + 34.dp.toPx())
                drawLine(scheme.primary, center, at, 6.dp.toPx(), StrokeCap.Round)
                drawCircle(scheme.primary, 30.dp.toPx(), at)
                icon(kaaba, radius - 34.dp.toPx(), 34.dp, scheme.onPrimary)
            }
            drawCircle(scheme.primary, 10.dp.toPx())
        }
    }
}

/** Draws [painter] centred at [distance] above the middle. */
private fun DrawScope.icon(painter: Painter, distance: Float, side: Dp, color: Color) {
    val px = side.toPx()
    translate(center.x - px / 2, center.y - distance - px / 2) {
        with(painter) { draw(Size(px, px), colorFilter = ColorFilter.tint(color)) }
    }
}

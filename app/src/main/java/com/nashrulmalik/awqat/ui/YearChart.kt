package com.nashrulmalik.awqat.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.YearSeries
import kotlin.math.abs

// Neighbouring lines keep these hues apart for colour-blind readers, in both themes.
private val lightLines = listOf(0xFF257DE0, 0xFF8A8A8A, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC)
private val darkLines = listOf(0xFF338CED, 0xFF8A8A8A, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B)

@Composable
fun lineColor(p: Prayer): Color = Color((if (isSystemInDarkTheme()) darkLines else lightLines)[p.ordinal])

/**
 * A year of start times: day of year across, clock time down, as in a calendar.
 *
 * With [focus] set the clock axis zooms in on that prayer, its window is shaded and [pins], one for each day,
 * are drawn across the year, in the error colour on days it falls outside the window. Time runs left to right in every
 * language.
 */
@Composable
fun YearChart(
    series: YearSeries,
    focus: Prayer?,
    pins: IntArray?,
    selected: Int,
    onSelect: (Int) -> Unit,
    formats: Formats,
    description: String,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val scheme = MaterialTheme.colorScheme
    val label = MaterialTheme.typography.labelMedium.copy(color = scheme.onSurfaceVariant)
    val pinLabel = MaterialTheme.typography.labelLarge.copy(color = scheme.onTertiary)
    val lines = Prayer.entries.associateWith { lineColor(it) }
    val select by rememberUpdatedState(onSelect)

    val range = if (focus == null) {
        0..maxOf(1440, series.starts(Prayer.ISHA).max())
    } else {
        val starts = series.starts(focus)
        val low = minOf(starts.min(), pins?.min() ?: Int.MAX_VALUE) - 10
        val high = maxOf(starts.max(), pins?.max() ?: Int.MIN_VALUE) + 15
        Math.floorDiv(low, 15) * 15..-Math.floorDiv(-high, 15) * 15
    }
    val step = listOf(15, 30, 60, 120, 240).first { (range.last - range.first) / it <= 6 }

    val pinned = pins?.distinct().orEmpty().takeIf { focus != null }.orEmpty()

    Canvas(
        modifier
            .semantics { contentDescription = description }
            .pointerInput(series) {
                val left = AXIS.toPx()
                fun pick(x: Float) =
                    select(((x - left) / (size.width - left) * series.size).toInt().coerceIn(0, series.size - 1))
                // Horizontal movement reads the chart; vertical movement still scrolls the page.
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pick(down.position.x)
                    awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }?.let { drag ->
                        pick(drag.position.x)
                        horizontalDrag(drag.id) { change -> pick(change.position.x); change.consume() }
                    }
                }
            },
    ) {
        val left = AXIS.toPx()
        val top = 10.dp.toPx()
        val bottom = size.height - 24.dp.toPx()
        fun x(day: Float) = left + (size.width - left) * day / series.size
        fun y(minutes: Float) = top + (bottom - top) * (minutes - range.first) / (range.last - range.first)

        var tick = -Math.floorDiv(-range.first, step) * step
        while (tick <= range.last) {
            val ty = y(tick.toFloat())
            drawLine(scheme.outlineVariant.copy(alpha = 0.6f), Offset(left, ty), Offset(size.width, ty), 1.dp.toPx())
            val text = measurer.measure(formats.shortTime(tick), label)
            // The pin's own label takes precedence over an axis label it would cover.
            if (pinned.all { abs(y(it.toFloat()) - ty) > text.size.height * 1.2f }) {
                drawText(text, topLeft = Offset(left - 8.dp.toPx() - text.size.width, ty - text.size.height / 2))
            }
            tick += step
        }
        for (month in 1..12) {
            val first = series.date(0).withMonth(month)
            val middle = first.dayOfYear - 1 + first.lengthOfMonth() / 2f
            val text = measurer.measure(formats.narrowMonth(first), label)
            drawText(text, topLeft = Offset(x(middle) - text.size.width / 2, bottom + 6.dp.toPx()))
        }

        clipRect(left, 0f, size.width, bottom) {
            if (focus != null) {
                drawPath(band(series.starts(focus), series.ends(focus), ::x, ::y), scheme.primaryContainer.copy(alpha = 0.55f))
            }
            val sx = x(selected + 0.5f)
            drawLine(scheme.outline, Offset(sx, 0f), Offset(sx, bottom), 1.dp.toPx())
            for (p in if (focus == null) Prayer.entries else listOf(focus)) {
                val color = if (focus == null) lines.getValue(p) else scheme.primary
                val width = if (focus == null) 2.dp else 4.dp
                drawPath(line(series.starts(p), ::x, ::y), color, style = Stroke(width.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (focus != null && pins != null) drawPins(series, focus, pins, scheme.tertiary, scheme.error, ::x, ::y)
            for (p in if (focus == null) Prayer.entries else listOf(focus)) {
                val at = Offset(sx, y(series.starts(p)[selected].toFloat()))
                drawCircle(scheme.surfaceContainerLow, 7.dp.toPx(), at)
                drawCircle(if (focus == null) lines.getValue(p) else scheme.primary, 5.dp.toPx(), at)
            }
        }
        for (pin in pinned) {
            drawPill(measurer.measure(formats.shortTime(pin), pinLabel), left, y(pin.toFloat()), scheme.tertiary)
        }
    }
}

private val AXIS = 48.dp

/** A jump this large between two days is a daylight saving change, not a slope. */
private const val JUMP = 25

private fun line(values: IntArray, x: (Float) -> Float, y: (Float) -> Float) = Path().apply {
    values.forEachIndexed { i, v ->
        val px = x(i + 0.5f)
        if (i == 0 || abs(v - values[i - 1]) > JUMP) moveTo(px, y(v.toFloat())) else lineTo(px, y(v.toFloat()))
    }
}

private fun band(starts: IntArray, ends: IntArray, x: (Float) -> Float, y: (Float) -> Float) = Path().apply {
    starts.forEachIndexed { i, v ->
        val py = y(v.toFloat())
        if (i == 0) moveTo(x(0f), py) else lineTo(x(i.toFloat()), py)
        lineTo(x(i + 1f), py)
    }
    for (i in ends.indices.reversed()) {
        lineTo(x(i + 1f), y(ends[i].toFloat()))
        lineTo(x(i.toFloat()), y(ends[i].toFloat()))
    }
    close()
}

private fun DrawScope.drawPins(
    series: YearSeries, p: Prayer, pins: IntArray, ok: Color, bad: Color, x: (Float) -> Float, y: (Float) -> Float,
) {
    val starts = series.starts(p)
    val ends = series.ends(p)
    fun fits(i: Int) = pins[i] >= starts[i] && pins[i] < ends[i]
    var from = 0
    for (i in 1..series.size) {
        if (i == series.size || pins[i] != pins[from] || fits(i) != fits(from)) {
            val py = y(pins[from].toFloat())
            drawLine(if (fits(from)) ok else bad, Offset(x(from.toFloat()), py), Offset(x(i.toFloat()), py), 3.dp.toPx())
            from = i
        }
    }
}

private fun DrawScope.drawPill(text: androidx.compose.ui.text.TextLayoutResult, right: Float, y: Float, color: Color) {
    val w = text.size.width + 12.dp.toPx()
    val h = text.size.height + 4.dp.toPx()
    drawRoundRect(color, Offset(right - w, y - h / 2), Size(w, h), CornerRadius(h / 2))
    drawText(text, topLeft = Offset(right - w + 6.dp.toPx(), y - text.size.height / 2))
}

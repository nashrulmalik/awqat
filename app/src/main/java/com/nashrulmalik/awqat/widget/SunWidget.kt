package com.nashrulmalik.awqat.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.core.Prayer
import java.time.Instant
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/** The 4x3 widget: the next time, the sun on its way from Fajr to Isha, and the five times below it. */
class SunWidget : AwqatWidget() {
    override fun update(context: Context, now: Instant) = Companion.update(context, now)

    companion object {
        /** What styles.xml and sun.xml say, in dp, and the parts of the height. */
        private const val PADDING = 4
        private const val HEADER_START = 16
        private const val HEADER_END = 10
        private const val PILL_PADDING = 14
        private const val GAP = 8

        /** The header's padding and its second row. */
        private const val PLACE_ROW = 22
        private const val NAME_GAP = 6
        private const val HEADER = 0.26f
        private const val CELLS = 0.28f

        /** In dp, on a phone: at most as high as in the 4x1 widget, and the text sizes above. */
        private const val MOST_CELLS = 56f
        private const val MOST_LEFT = 15f
        private const val MOST_MAIN = 28f
        private const val PHONE_WIDTH = 360f
        private const val CELL_PADDING = 3
        private const val NEXT_EXTRA = 0.25f

        /** The curve needs no more pixels than this. */
        private const val MAX_WIDTH = 1200f
        private const val STEPS = 120

        private val SMALLEST = SizeF(220f, 150f)

        fun isPlaced(context: Context) = widgetIds(context, SunWidget::class.java).isNotEmpty()

        fun update(context: Context, now: Instant) {
            if (!isPlaced(context)) return
            val light = wallpaperIsLight(context)
            updateWidgets(context, SunWidget::class.java, listOf(SMALLEST)) { size, options -> build(context, now, size, light, options) }
        }

        /** [size] is in dp. */
        fun build(
            context: Context, now: Instant, size: SizeF, lightWallpaper: Boolean = wallpaperIsLight(context),
            options: WidgetOptions = defaultOptions(context),
        ): RemoteViews {
            val content = WidgetContent(context, now, options)
            val look = WidgetLook(context, now, options, lightWallpaper)
            val views = RemoteViews(context.packageName, look.layout(R.layout.sun, R.layout.sun_clear))
            val density = context.resources.displayMetrics.density
            look.setBackground(
                views, R.drawable.widget_background, R.drawable.widget_background_semi,
                R.drawable.widget_outline_light, R.drawable.widget_outline_dark,
            )
            look.colour(
                views, listOf(R.id.name, R.id.time, R.id.place, R.id.date),
                listOf(R.id.place_icon, R.id.date_icon, R.id.sun_passed, R.id.sun_ahead),
            )
            look.paint(views, Part.BOX, boxes = listOf(android.R.id.background))
            look.paint(views, Part.NAME, listOf(R.id.name, R.id.place, R.id.date), listOf(R.id.place_icon, R.id.date_icon))
            look.paint(views, Part.TIME, listOf(R.id.time))
            look.paint(views, Part.ON_NEXT, listOf(R.id.left, R.id.colons))
            look.paint(views, Part.NEXT, images = listOf(R.id.sun_passed, R.id.sun_ahead), boxes = listOf(R.id.left))
            look.paint(views, Part.SUN, images = listOf(R.id.sun))
            val width = size.width - 2 * PADDING
            val height = size.height - 2 * PADDING

            val scale = (size.width / PHONE_WIDTH).coerceIn(1f, 2.2f)

            val header = height * HEADER
            val left = if (content.lastHour) content.widestSeconds else content.left.joinToString(" ")
            val leftWidth = width(left, MEDIUM)
            val leftSize = minOf(header * 0.3f, (width * 0.4f - 2 * PILL_PADDING) / leftWidth, MOST_LEFT * scale)
            if (content.lastHour) {
                content.countDown(views, R.id.left)
                content.colons(views)
            } else {
                content.stand(views, R.id.left, left)
                views.setViewVisibility(R.id.colons, View.GONE)
            }
            views.setViewVisibility(R.id.left, View.VISIBLE)
            for (id in listOf(R.id.left, R.id.colons)) views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, leftSize)
            if (!options.countdown) {
                views.setViewVisibility(R.id.pill, View.GONE)
                for (id in listOf(R.id.name_row, R.id.place_row)) views.setInt(id, "setGravity", Gravity.CENTER)
                val side = (HEADER_START * density).toInt()
                views.setViewPadding(R.id.header, side, (4 * density).toInt(), side, 0)
            }
            val pill = if (options.countdown) GAP + 2 * PILL_PADDING + leftWidth * leftSize + 1 else 0f
            val room = width - HEADER_START - (if (options.countdown) HEADER_END else HEADER_START) - pill
            views.setTextViewText(R.id.name, content.name)
            views.setTextViewText(R.id.time, content.time)
            val wide = width(content.name, REGULAR) + width(content.time, MEDIUM)
            val main = minOf((room - NAME_GAP) * 0.98f / wide, header * if (options.place) 0.46f else 0.6f, (header - if (options.place) PLACE_ROW else 0) * 0.85f, MOST_MAIN * scale)
            for (id in listOf(R.id.name, R.id.time)) views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, main)
            if (options.place) {
                views.placeAndDate(content.place, content.date, room, header * 1.8f, density)
            } else {
                views.setViewVisibility(R.id.place_row, View.GONE)
            }

            val cellHeight = minOf(height * CELLS, MOST_CELLS * scale)
            val chartHeight = height * (1 - HEADER) - cellHeight
            views.setViewPadding(R.id.chart, 0, 0, 0, (cellHeight * density).toInt())
            views.setViewPadding(R.id.cells, 0, (chartHeight * density).toInt(), 0, 0)
            val chart = chart(content, now, width, chartHeight, minOf(density, MAX_WIDTH / width))
            views.setImageViewBitmap(R.id.sun_passed, chart.passed)
            views.setImageViewBitmap(R.id.sun_ahead, chart.ahead)
            views.setImageViewBitmap(R.id.sun, chart.sun)

            val cells = content.cells
            val cellWidth = (width / (cells.size + NEXT_EXTRA) - 2 * CELL_PADDING) * 0.96f
            val time = minOf(fit(cells.map { it.time }, MEDIUM, cellWidth), cellHeight * 0.4f)
            val name = minOf(fit(cells.map { it.name }, REGULAR, cellWidth), time * 0.7f)
            views.removeAllViews(R.id.cells)
            for (c in cells) {
                val next = c === content.highlighted
                val layout = if (next) R.layout.widget_cell_next_large else look.layout(R.layout.widget_cell_large, R.layout.widget_cell_large_clear)
                val cell = RemoteViews(context.packageName, layout)
                cell.setTextViewText(R.id.name, c.name)
                cell.setTextViewText(R.id.time, c.time)
                cell.setTextViewTextSize(R.id.name, TypedValue.COMPLEX_UNIT_DIP, name)
                cell.setTextViewTextSize(R.id.time, TypedValue.COMPLEX_UNIT_DIP, time)
                if (!next) look.colour(cell, listOf(R.id.name, R.id.time))
                look.paintCell(cell, next)
                views.addView(R.id.cells, cell)
            }
            views.setDirection(content.rtl)
            views.openApp(context, android.R.id.background)
            return views.fresh(context)
        }

        /** Three layers, since each has a colour of its own, which the layout sets. */
        private class Chart(val passed: Bitmap, val ahead: Bitmap, val sun: Bitmap)

        /** Not the true altitude but a smooth curve that crosses the horizon at sunrise and Maghrib. */
        private fun chart(content: WidgetContent, now: Instant, width: Float, height: Float, density: Float): Chart {
            val day = content.countdown.day
            fun at(instant: Instant) = instant.epochSecond.toDouble()
            val rise = at(day.instant(Prayer.SUNRISE))
            val set = at(day.instant(Prayer.MAGHRIB))
            val light = (set - rise).coerceAtLeast(60.0)
            val dark = (86400 - light).coerceAtLeast(60.0)
            fun altitude(t: Double) = when {
                t < rise -> -dark / light * sin(PI * (rise - t) / dark)
                t > set -> -dark / light * sin(PI * (t - set) / dark)
                else -> sin(PI * (t - rise) / light)
            }
            val fajr = at(day.instant(Prayer.FAJR))
            val isha = at(day.instant(Prayer.ISHA))
            val margin = (isha - fajr) * 0.05
            val start = fajr - margin
            val end = isha + margin
            val lowest = minOf(altitude(start), altitude(end), 0.0)

            val w = (width * density).toInt().coerceAtLeast(1)
            val h = (height * density).toInt().coerceAtLeast(1)
            val stroke = (height * 0.055f).coerceIn(3f, 7f) * density
            val sun = stroke * 1.9f
            val side = maxOf(12 * density, sun * 1.2f)
            fun x(t: Double) = (side + (t - start) / (end - start) * (w - 2 * side)).toFloat().let { if (content.rtl) w - it else it }
            fun y(altitude: Double) = (sun * 1.2f + (1 - altitude) / (1 - lowest) * (h - 2.4f * sun)).toFloat()

            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val fill = Paint(Paint.ANTI_ALIAS_FLAG)
            val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
            val bitmaps = List(3) { createBitmap(w, h, Bitmap.Config.ALPHA_8) }
            val (passed, ahead, sunLayer) = bitmaps.map(::Canvas)
            fun curve(from: Double, to: Double) = Path().apply {
                for (i in 0..STEPS) {
                    val t = from + (to - from) * i / STEPS
                    if (i == 0) moveTo(x(t), y(altitude(t))) else lineTo(x(t), y(altitude(t)))
                }
            }
            // At night, between Isha and the coming Fajr, the sun is not on the curve.
            val visible = at(now) in start..end
            val here = at(now).coerceIn(start, end)
            if (here > start) passed.drawPath(curve(start, here), line)
            ahead.drawPath(curve(here, end), line)
            val horizon = Paint(line).apply {
                strokeWidth = stroke * 0.35f
                pathEffect = DashPathEffect(floatArrayOf(0.1f, stroke * 1.2f), 0f)
            }
            passed.drawLine(side, y(0.0), w - side, y(0.0), horizon)

            // Close to the next time only a splinter of the curve would be left.
            val until = at(content.countdown.until)
            val distance = hypot(x(until) - x(here), y(altitude(until)) - y(altitude(here)))
            if (visible && content.highlighted.at == content.countdown.until && distance < sun + 4 * stroke) {
                ahead.drawPath(curve(here, until), Paint(line).apply { strokeWidth = stroke * 2; xfermode = clear.xfermode })
            }
            for (cell in content.cells) {
                val t = at(cell.at)
                val (cx, cy) = x(t) to y(altitude(t))
                val next = cell === content.highlighted && cell.at > now
                for (layer in listOf(passed, ahead)) layer.drawCircle(cx, cy, stroke * if (next) 2.2f else 1.3f, clear)
                val layer = if (t <= here) passed else ahead
                layer.drawCircle(cx, cy, stroke * if (next) 1.6f else 1.3f, fill)
                if (!next) layer.drawCircle(cx, cy, stroke * 0.7f, clear)
            }
            if (!visible) return Chart(bitmaps[0], bitmaps[1], bitmaps[2])
            val altitude = altitude(here)
            for (layer in listOf(passed, ahead)) layer.drawCircle(x(here), y(altitude), sun + stroke * 0.6f, clear)
            sunLayer.drawCircle(x(here), y(altitude), sun, fill)
            // Hollow while it is below the horizon.
            if (altitude < 0) sunLayer.drawCircle(x(here), y(altitude), sun - stroke * 0.6f, clear)
            return Chart(bitmaps[0], bitmaps[1], bitmaps[2])
        }
    }
}

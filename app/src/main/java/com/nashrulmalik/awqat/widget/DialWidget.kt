package com.nashrulmalik.awqat.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.refresh
import java.time.Instant

/** The 4x2 widget: a large ring that runs out until the next time, beside a short list of the five times.
 * The place and date are above the box, as in [PrayerWidget]. */
class DialWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        update(context, Instant.now())

    companion object {
        /** What styles.xml says, in dp. */
        private const val PADDING = 12
        private const val GAP = 10
        private const val LINE_PADDING = 10
        private const val LINE_GAP = 6

        /** The height with two rows on a phone, from which on the row above the box grows. */
        private const val NORMAL_HEIGHT = 190

        /** The part of the width that the ring may take. */
        private const val RING = 0.5f

        private val SMALLEST = SizeF(220f, 110f)

        fun isPlaced(context: Context) = widgetIds(context, DialWidget::class.java).isNotEmpty()

        fun update(context: Context, now: Instant) {
            if (!isPlaced(context)) return
            val light = wallpaperIsLight(context)
            updateWidgets(context, DialWidget::class.java, listOf(SMALLEST)) { build(context, now, it, light) }
        }

        /** [size] is in dp. */
        fun build(context: Context, now: Instant, size: SizeF, lightWallpaper: Boolean = wallpaperIsLight(context)): RemoteViews {
            val content = WidgetContent(context, now)
            val look = WidgetLook(content.settings.widgetStyle, lightWallpaper)
            val views = RemoteViews(context.packageName, look.layout(R.layout.dial, R.layout.dial_clear))
            val density = context.resources.displayMetrics.density
            look.setBackground(
                views, R.drawable.widget_background, R.drawable.widget_background_semi,
                R.drawable.widget_outline_light, R.drawable.widget_outline_dark,
            )
            look.colour(
                views, listOf(R.id.name, R.id.time, R.id.left), listOf(R.id.ring_track, R.id.ring_left),
            )

            // Before Android 12 the height of the row is fixed.
            val scale = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) 1f else (size.height / NORMAL_HEIGHT).coerceIn(1f, 1.6f)
            views.addHeader(context, content, lightWallpaper, scale)
            val width = size.width - 2 * PADDING
            val height = size.height - 2 * PADDING - HEADER * scale
            val ring = minOf(height, width * RING)
            val rings = rings(content.countdown, now)
            for (id in listOf(R.id.ring_track, R.id.ring_left)) views.setInt(id, "setMaxWidth", (ring * density).toInt())
            views.setImageViewBitmap(R.id.ring_track, rings.first)
            views.setImageViewBitmap(R.id.ring_left, rings.second)
            // The ring is narrower where the first and last line are.
            fun line(id: Int, text: String, font: Typeface, width: Float, most: Float) {
                views.setTextViewText(id, text)
                views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, ring * minOf(width / width(text, font), most))
            }
            line(R.id.name, content.name, REGULAR, 0.5f, 0.1f)
            line(R.id.time, content.time, MEDIUM, 0.66f, 0.22f)
            line(R.id.left, content.left.joinToString(" "), MEDIUM, 0.54f, 0.1f)

            val cells = content.cells
            val room = width - ring - GAP - 2 * LINE_PADDING - LINE_GAP
            val wide = cells.maxOf { 0.82f * width(it.name, REGULAR) + width(it.time, MEDIUM) }
            val time = minOf(room * 0.97f / wide, height / cells.size * 0.6f)
            views.removeAllViews(R.id.cells)
            for (c in cells) {
                val next = c === content.highlighted
                val layout = when {
                    next -> R.layout.dial_line_next
                    c.at <= now -> look.layout(R.layout.dial_line_past, R.layout.dial_line_past_clear)
                    else -> look.layout(R.layout.dial_line, R.layout.dial_line_clear)
                }
                val line = RemoteViews(context.packageName, layout)
                line.setTextViewText(R.id.name, c.name)
                line.setTextViewText(R.id.time, c.time)
                line.setTextViewTextSize(R.id.name, TypedValue.COMPLEX_UNIT_DIP, time * 0.82f)
                line.setTextViewTextSize(R.id.time, TypedValue.COMPLEX_UNIT_DIP, time)
                if (!next) look.colour(line, listOf(R.id.name, R.id.time))
                views.addView(R.id.cells, line)
            }
            views.setDirection(content.rtl, R.id.root)
            views.openApp(context, R.id.root)
            return views
        }
    }
}

package com.nashrulmalik.awqat.widget

import android.content.Context
import android.graphics.Typeface
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.WidgetOptions
import java.time.Instant

/** The 4x2 widget: a large ring that runs out in the last hour before the next time, beside a short list of the five times. Without the countdown only the list is left. */
class DialWidget : AwqatWidget() {
    override fun update(context: Context, now: Instant) = Companion.update(context, now)

    companion object {
        /** What styles.xml says, in dp. */
        private const val PADDING = 12
        private const val GAP = 10
        private const val LINE_PADDING = 10
        private const val LINE_GAP = 6

        /** The part of the width that the ring may take. */
        private const val RING = 0.5f

        private val SMALLEST = SizeF(220f, 110f)

        fun isPlaced(context: Context) = widgetIds(context, DialWidget::class.java).isNotEmpty()

        fun update(context: Context, now: Instant) {
            if (!isPlaced(context)) return
            val light = wallpaperIsLight(context)
            updateWidgets(context, DialWidget::class.java, listOf(SMALLEST)) { size, options -> build(context, now, size, light, options) }
        }

        /** [size] is in dp. */
        fun build(
            context: Context, now: Instant, size: SizeF, lightWallpaper: Boolean = wallpaperIsLight(context),
            options: WidgetOptions = defaultOptions(context),
        ): RemoteViews {
            val content = WidgetContent(context, now, options)
            val look = WidgetLook(context, now, options.style, lightWallpaper)
            val views = RemoteViews(context.packageName, look.layout(R.layout.dial, R.layout.dial_clear))
            val density = context.resources.displayMetrics.density
            look.setBackground(
                views, R.drawable.widget_background, R.drawable.widget_background_semi,
                R.drawable.widget_outline_light, R.drawable.widget_outline_dark,
            )
            look.colour(
                views, listOf(R.id.name, R.id.time, R.id.left, R.id.colons), listOf(R.id.ring_track, R.id.ring_left),
            )
            look.paint(views, Part.BOX, boxes = listOf(android.R.id.background))
            look.paint(views, Part.NAME, listOf(R.id.name))
            look.paint(views, Part.TIME, listOf(R.id.time))
            look.paint(views, Part.NEXT, listOf(R.id.left, R.id.colons), listOf(R.id.ring_track, R.id.ring_left))

            val width = size.width - 2 * PADDING
            val height = size.height - 2 * PADDING
            val ring = minOf(height, width * RING)
            val rings = rings(content.countdown.until, now)
            for (id in listOf(R.id.ring_track, R.id.ring_left)) views.setInt(id, "setMaxWidth", (ring * density).toInt())
            views.setImageViewBitmap(R.id.ring_track, rings.first)
            views.setImageViewBitmap(R.id.ring_left, rings.second)
            // The ring is narrower where the first and last line are.
            fun size(id: Int, text: String, font: Typeface, width: Float, most: Float) =
                views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, ring * minOf(width / width(text, font), most))
            views.setTextViewText(R.id.name, content.name)
            size(R.id.name, content.name, REGULAR, 0.5f, 0.1f)
            views.setTextViewText(R.id.time, content.time)
            size(R.id.time, content.time, MEDIUM, 0.66f, 0.22f)
            if (content.lastHour) {
                content.countDown(views, R.id.left)
                content.colons(views)
                for (id in listOf(R.id.left, R.id.colons)) size(id, content.widestSeconds, MEDIUM, 0.54f, 0.12f)
            } else {
                val left = content.left.joinToString(" ")
                views.setViewVisibility(R.id.colons, View.GONE)
                content.stand(views, R.id.left, left)
                size(R.id.left, left, MEDIUM, 0.54f, 0.1f)
            }
            views.setViewVisibility(R.id.left, View.VISIBLE)
            if (!options.countdown) {
                // Only the list. Its margin towards the ring becomes a part of the padding.
                views.setViewVisibility(R.id.ring, View.GONE)
                val (start, side) = listOf(PADDING - GAP, PADDING).map { (it * density).toInt() }
                views.setViewPadding(android.R.id.background, if (content.rtl) side else start, side, if (content.rtl) start else side, side)
            }

            val cells = content.cells
            val room = width - (if (options.countdown) ring + GAP else 0f) - 2 * LINE_PADDING - LINE_GAP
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
                look.paintCell(line, next)
                views.addView(R.id.cells, line)
            }
            views.setDirection(content.rtl)
            views.openApp(context, android.R.id.background)
            return views.fresh(context)
        }
    }
}

package com.nashrulmalik.awqat.widget

import android.content.Context
import android.graphics.Bitmap
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.WidgetOptions
import java.time.Instant
import java.time.temporal.ChronoUnit

/** The 4x1 capsule with only the next time, place and date, beside a ring that runs out in the last hour before. */
class RingWidget : AwqatWidget() {
    override fun update(context: Context, now: Instant) = Companion.update(context, now)

    companion object {
        /** What styles.xml says, in dp. */
        private const val PADDING = 8
        private const val GAP = 8
        private const val NAME_GAP = 6

        /** Until the launcher tells the size, the smallest it can be. */
        private val SMALLEST = SizeF(180f, 48f)

        fun isPlaced(context: Context) = widgetIds(context, RingWidget::class.java).isNotEmpty()

        /** All times are whole minutes, and so is what is left. */
        fun nextChange(now: Instant): Instant = now.truncatedTo(ChronoUnit.MINUTES).plusSeconds(60)

        fun update(context: Context, now: Instant) {
            if (!isPlaced(context)) return
            // One drawing for all sizes, so that together they stay within what Android accepts.
            val rings = mutableMapOf<Boolean, Pair<Bitmap, Bitmap>>()
            val light = wallpaperIsLight(context)
            updateWidgets(context, RingWidget::class.java, listOf(SMALLEST)) { size, options ->
                build(context, now, size, rings.getOrPut(options.dhuha) { rings(context, now, options) }, light, options)
            }
        }

        fun build(
            context: Context, now: Instant, size: SizeF, lightWallpaper: Boolean = wallpaperIsLight(context),
            options: WidgetOptions = defaultOptions(context),
        ): RemoteViews = build(context, now, size, rings(context, now, options), lightWallpaper, options)

        private fun rings(context: Context, now: Instant, options: WidgetOptions) =
            rings(WidgetContent(context, now, options).countdown.until, now)

        /** [size] is in dp. */
        private fun build(
            context: Context, now: Instant, size: SizeF, rings: Pair<Bitmap, Bitmap>, lightWallpaper: Boolean, options: WidgetOptions,
        ): RemoteViews {
            val content = WidgetContent(context, now, options)
            val name = content.name
            val time = content.time
            val look = WidgetLook(options.style, lightWallpaper)
            val views = RemoteViews(context.packageName, look.layout(R.layout.ring, R.layout.ring_clear))
            val density = context.resources.displayMetrics.density
            look.setBackground(
                views, R.drawable.ring_background, R.drawable.ring_background_semi,
                R.drawable.ring_outline_light, R.drawable.ring_outline_dark,
            )
            look.colour(
                views, listOf(R.id.name, R.id.time, R.id.place, R.id.date, R.id.left),
                listOf(R.id.place_icon, R.id.date_icon, R.id.ring_track, R.id.ring_left),
            )

            // In a high cell the ring must leave room for the text.
            val ring = minOf(size.height - 2 * PADDING, size.width * 0.3f)
            val start = size.height * 0.24f
            val room = size.width - 2 * PADDING - ring - start - GAP
            for (id in listOf(R.id.ring_track, R.id.ring_left)) views.setInt(id, "setMaxWidth", (ring * density).toInt())
            views.setImageViewBitmap(R.id.ring_track, rings.first)
            views.setImageViewBitmap(R.id.ring_left, rings.second)
            val padding = listOf(start, GAP.toFloat()).map { (it * density).toInt() }
                .let { if (content.rtl) it.reversed() else it }
            views.setViewPadding(R.id.texts, padding[0], 0, padding[1], 0)

            views.setTextViewText(R.id.name, name)
            views.setTextViewText(R.id.time, time)
            val wide = width(name, REGULAR) + width(time, MEDIUM)
            val main = minOf((room - NAME_GAP) * 0.98f / wide, size.height * if (options.place) 0.32f else 0.4f)
            for (id in listOf(R.id.name, R.id.time)) views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, main)
            if (options.place) {
                views.placeAndDate(content.place, content.date, room, size.height, density)
            } else {
                views.setViewVisibility(R.id.place_row, View.GONE)
            }

            val lines = content.left
            views.setTextViewText(R.id.left, lines.map(::smallUnits).reduce { a, b -> a.append("\n").append(b) })
            val widest = lines.maxOf { line -> line.partition(Char::isDigit).let { width(it.first, MEDIUM) + UNIT * width(it.second, MEDIUM) } }
            val left = if (lines.size > 1) minOf(ring * 0.57f / widest, ring * 0.27f) else minOf(ring * 0.66f / widest, ring * 0.32f)
            views.setTextViewTextSize(R.id.left, TypedValue.COMPLEX_UNIT_DIP, left)

            views.setDirection(content.rtl)
            views.openApp(context, android.R.id.background)
            return views
        }
    }
}

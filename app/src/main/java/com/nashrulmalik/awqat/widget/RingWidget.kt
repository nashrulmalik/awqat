package com.nashrulmalik.awqat.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.refresh
import java.time.Instant
import java.time.temporal.ChronoUnit

/** The 4x1 capsule with only the next time, place and date, beside a ring that runs out until then. */
class RingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        update(context, Instant.now())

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
            val rings = rings(WidgetContent(context, now).countdown, now)
            val light = wallpaperIsLight(context)
            updateWidgets(context, RingWidget::class.java, listOf(SMALLEST)) { build(context, now, it, rings, light) }
        }

        fun build(
            context: Context, now: Instant, size: SizeF, lightWallpaper: Boolean = wallpaperIsLight(context),
        ): RemoteViews = build(context, now, size, rings(WidgetContent(context, now).countdown, now), lightWallpaper)

        /** [size] is in dp. */
        private fun build(
            context: Context, now: Instant, size: SizeF, rings: Pair<Bitmap, Bitmap>, lightWallpaper: Boolean,
        ): RemoteViews {
            val content = WidgetContent(context, now)
            val name = content.name
            val time = content.time
            val look = WidgetLook(content.settings.widgetStyle, lightWallpaper)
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
            val main = minOf((room - NAME_GAP) * 0.98f / wide, size.height * 0.32f)
            for (id in listOf(R.id.name, R.id.time)) views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, main)
            views.placeAndDate(content.place, content.date, room, size.height, density)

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

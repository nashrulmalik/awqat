package com.nashrulmalik.awqat.widget

import android.content.Context
import android.graphics.Bitmap
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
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
        private const val PLACE_ROW = 18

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
            val look = WidgetLook(context, now, options.style, lightWallpaper)
            val views = RemoteViews(context.packageName, look.layout(R.layout.ring, R.layout.ring_clear))
            val density = context.resources.displayMetrics.density
            look.setBackground(
                views, R.drawable.ring_background, R.drawable.ring_background_semi,
                R.drawable.ring_outline_light, R.drawable.ring_outline_dark,
            )
            look.colour(
                views, listOf(R.id.name, R.id.time, R.id.place, R.id.date, R.id.left, R.id.colons, R.id.left_unit),
                listOf(R.id.place_icon, R.id.date_icon, R.id.ring_track, R.id.ring_left),
            )
            look.paint(views, Part.BOX, boxes = listOf(android.R.id.background))
            look.paint(views, Part.NAME, listOf(R.id.name, R.id.place, R.id.date, R.id.left_unit), listOf(R.id.place_icon, R.id.date_icon))
            look.paint(views, Part.TIME, listOf(R.id.time, R.id.left, R.id.colons))
            look.paint(views, Part.NEXT, images = listOf(R.id.ring_track, R.id.ring_left))

            // In a high cell the ring must leave room for the text.
            val ring = if (options.countdown) minOf(size.height - 2 * PADDING, size.width * 0.3f) else 0f
            val start = size.height * 0.24f
            val end = if (options.countdown) GAP.toFloat() else start
            val room = size.width - 2 * PADDING - ring - start - end
            for (id in listOf(R.id.ring_track, R.id.ring_left)) views.setInt(id, "setMaxWidth", (ring * density).toInt())
            views.setImageViewBitmap(R.id.ring_track, rings.first)
            views.setImageViewBitmap(R.id.ring_left, rings.second)
            val padding = listOf(start, end).map { (it * density).toInt() }
                .let { if (content.rtl) it.reversed() else it }
            views.setViewPadding(R.id.texts, padding[0], 0, padding[1], 0)

            views.setTextViewText(R.id.name, name)
            views.setTextViewText(R.id.time, time)
            val wide = width(name, REGULAR) + width(time, MEDIUM)
            val high = if (options.place) minOf(size.height * 0.32f, (size.height - 2 * PADDING - PLACE_ROW) / 1.2f) else size.height * 0.4f
            val main = minOf((room - NAME_GAP) * 0.98f / wide, high)
            for (id in listOf(R.id.name, R.id.time)) views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, main)
            if (options.place) {
                views.placeAndDate(content.place, content.date, room, size.height, density)
            } else {
                views.setViewVisibility(R.id.place_row, View.GONE)
            }

            if (!options.countdown) {
                views.setViewVisibility(R.id.ring, View.GONE)
                for (id in listOf(R.id.name_row, R.id.place_row)) views.setInt(id, "setGravity", Gravity.CENTER)
            }
            // The hours with the minutes small below them, and in the last hour the minutes and seconds.
            fun size(id: Int, wide: Float, room: Float, most: Float) =
                views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, ring * minOf(room / wide, most))
            if (content.lastHour) {
                content.countDown(views, R.id.left)
                content.colons(views)
                for (id in listOf(R.id.left, R.id.colons)) size(id, width(content.widestSeconds, MEDIUM), 0.63f, 0.3f)
            } else {
                views.setViewVisibility(R.id.colons, View.GONE)
                content.stand(views, R.id.left, smallUnits(content.hours))
                val (digits, unit) = content.hours.partition(Char::isDigit)
                size(R.id.left, width(digits, MEDIUM) + UNIT * width(unit, MEDIUM), 0.62f, 0.28f)
            }
            views.setViewVisibility(R.id.left, View.VISIBLE)
            val below = content.minutesBeyond.takeUnless { content.lastHour }
            views.setViewVisibility(R.id.left_unit, if (below == null) View.GONE else View.VISIBLE)
            if (below != null) {
                views.setTextViewText(R.id.left_unit, below)
                size(R.id.left_unit, width(below, REGULAR), 0.58f, 0.145f)
            }

            views.setDirection(content.rtl)
            views.openApp(context, android.R.id.background)
            return views.fresh(context)
        }
    }
}

package com.nashrulmalik.awqat.widget

import android.content.Context
import android.util.SizeF
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.RemoteViews
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.WidgetOptionsStore
import java.time.Duration
import java.time.Instant

/**
 * The 4x1 card in two tones: a panel with the five times, and below it a line with place, date and countdown. In the last hour
 * a small ring beside the countdown shows the minutes that are left, as on a clock.
 */
class CardWidget : AwqatWidget() {
    override fun update(context: Context, now: Instant) = Companion.update(context, now)

    companion object {
        /** What styles.xml says, in dp. */
        private const val PADDING = 8
        private const val CELL_PADDING = 3
        private const val NEXT_EXTRA = 0.25f
        private const val FOOTER_PADDING = 14
        private const val RING_GAP = 6

        /** In dp, the room above and below the text of the last line, which lies in the middle of it. */
        private const val ABOVE = 7f

        /** Lower than this, in dp, all but the times gets smaller. */
        private const val LOW = 64
        private const val LOW_PADDING = 3
        private const val LOW_ABOVE = 2f

        /** The text of the last line, and how high a line is for a text size of 1. */
        private const val INFO = 12f
        private const val LOW_INFO = 10.5f
        private const val LINE = 1.18f

        /** As high as the line of text beside it, and drawn with this many pixels, of which the stroke takes a part. */
        private const val RING = 1.18f
        private const val RING_PIXELS = 128
        private const val RING_STROKE = RING_PIXELS / 5.5f

        /** In dp: between the left and right part of the last line, and the least that is worth showing of the place's name. */
        private const val GAP = 10
        private const val LEAST_PLACE = 36f

        private val SMALLEST = SizeF(180f, 48f)

        /** When the first of the cards needs redrawing; null if none is placed. */
        fun nextChange(context: Context, settings: Settings, now: Instant): Instant? {
            val edited = WidgetOptionsStore(context)
            return widgetIds(context, CardWidget::class.java)
                .map { edited[it]?.dhuha ?: settings.widgetDhuha }.distinct().minOfOrNull { nextChange(settings, now, it) }
        }

        /** Each minute in the last hour, when the ring gets shorter; else when that begins, or the date or the countdown's width changes. */
        fun nextChange(settings: Settings, now: Instant, dhuha: Boolean): Instant {
            val schedule = settings.schedule
            val until = schedule.countdown(now, dhuha).until
            if (Duration.between(now, until).seconds <= 3600) return RingWidget.nextChange(now)
            val midnight = schedule.today(now).plusDays(1).atStartOfDay(settings.place.zone).toInstant()
            return listOf(until.minusSeconds(10 * 3600), until.minusSeconds(3600), midnight).filter { it > now }.min()
        }

        fun update(context: Context, now: Instant) {
            if (widgetIds(context, CardWidget::class.java).isEmpty()) return
            val light = wallpaperIsLight(context)
            updateWidgets(context, CardWidget::class.java, listOf(SMALLEST)) { size, options -> build(context, now, size, light, options) }
        }

        /** [size] is in dp. */
        fun build(
            context: Context, now: Instant, size: SizeF, lightWallpaper: Boolean = wallpaperIsLight(context),
            options: WidgetOptions = defaultOptions(context),
        ): RemoteViews {
            val content = WidgetContent(context, now, options)
            val look = WidgetLook(context, now, options, lightWallpaper)
            val views = RemoteViews(context.packageName, look.layout(R.layout.card, R.layout.card_clear))
            val density = context.resources.displayMetrics.density
            look.setBackground(
                views, R.drawable.card_background, R.drawable.card_background_semi,
                R.drawable.card_outline_light, R.drawable.card_outline_dark,
            )
            look.setBackground(
                views, R.drawable.card_panel, R.drawable.card_panel_semi,
                R.drawable.card_panel_light, R.drawable.card_panel_dark, R.id.cells,
            )
            look.colour(
                views, listOf(R.id.place, R.id.date, R.id.target, R.id.countdown, R.id.colons), listOf(R.id.ring_track, R.id.ring_left),
            )
            look.paint(views, Part.LOWER, boxes = listOf(android.R.id.background))
            look.paint(views, Part.BOX, boxes = listOf(R.id.cells))
            look.paint(views, Part.INFO, listOf(R.id.place, R.id.date, R.id.target))
            look.paint(views, Part.TIME, listOf(R.id.countdown, R.id.colons))
            look.paint(views, Part.NEXT, images = listOf(R.id.ring_track, R.id.ring_left))

            val low = size.height < LOW
            val vertical = if (low) LOW_PADDING else PADDING
            val (side, top) = listOf(PADDING, vertical).map { (it * density).toInt() }
            views.setViewPadding(R.id.cells, side, top, side, top)

            val footer = options.place || options.countdown
            views.setViewVisibility(R.id.footer, if (footer) View.VISIBLE else View.GONE)
            val info = if (low) LOW_INFO else INFO * (widgetScale(size) ?: 1f)
            val line = info * LINE + 2 * if (low) LOW_ABOVE else ABOVE
            if (footer) {
                // The height of a view can be set since Android 12 only, but its least height always.
                views.setInt(R.id.footer, "setMinimumHeight", (line * density).toInt())
                footer(views, content, options, now, size.width - 2 * FOOTER_PADDING, info, density)
            }

            val cells = content.cells
            val high = size.height - 2 * vertical - if (footer) line else 0f
            val wide = ((size.width - 2 * PADDING) / (cells.size + NEXT_EXTRA) - 2 * CELL_PADDING) * 0.96f
            // Above and below the text the highlight needs some room.
            val time = minOf(fit(cells.map { it.time }, MEDIUM, wide), high * 0.92f / (1.65f * LINE))
            val name = minOf(fit(cells.map { it.name }, REGULAR, wide), time * 0.65f)
            views.removeAllViews(R.id.cells)
            for (c in cells) {
                val next = c === content.highlighted
                val layout = if (next) R.layout.card_cell_next else look.layout(R.layout.card_cell, R.layout.card_cell_clear)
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

        /**
         * Place and date on one side, the countdown on the other; one of them alone is in the middle. Where [room] is short, first
         * the words before the countdown go, as the highlight tells the same, unless it leads to a sunrise that is not shown.
         * Then the place's name gets shorter.
         */
        private fun footer(
            views: RemoteViews, content: WidgetContent, options: WidgetOptions, now: Instant, room: Float, info: Float, density: Float,
        ) {
            fun wide(text: String, bold: Boolean = false) = width(text, if (bold) BOLD else REGULAR) * info + 1
            fun show(id: Int, shown: Boolean) = views.setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)
            for (id in listOf(R.id.place, R.id.date, R.id.target, R.id.countdown, R.id.colons)) {
                views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, info)
            }
            var left = room
            if (options.countdown) {
                content.countDown(views, R.id.countdown)
                // In some phones' own fonts a medium weight looks like the regular one of the words before it.
                content.colons(views, font = BOLD)
                left -= wide(content.widestCountdown, true) + GAP
            } else {
                for (id in listOf(R.id.countdown, R.id.colons)) show(id, false)
            }
            val ring = options.countdown && content.lastHour
            show(R.id.ring, ring)
            if (ring) {
                val (track, rest) = rings(content.countdown.until, now, RING_PIXELS, RING_STROKE)
                for ((id, bitmap) in listOf(R.id.ring_track to track, R.id.ring_left to rest)) {
                    for (most in listOf("setMaxWidth", "setMaxHeight")) views.setInt(id, most, (info * RING * density).toInt())
                    views.setImageViewBitmap(id, bitmap)
                }
                left -= info * RING + RING_GAP
            }
            val date = if (options.place) "• ${content.date}" else ""
            val place = if (options.place) wide(content.place) + 3 else 0f
            val target = wide(content.target) + 4
            val hidden = content.highlighted.at != content.countdown.until
            val dated = options.place && (!hidden || left - target >= wide(date))
            val named = options.countdown && (hidden || left - target >= (if (options.place) wide(date) else 0f) + minOf(place, 2 * LEAST_PLACE))
            if (named) left -= target
            views.setTextViewText(R.id.target, content.target)
            show(R.id.target, named)
            if (hidden) views.setInt(R.id.target, "setMaxWidth", ((left + target).coerceAtLeast(0f) * density).toInt())

            left -= wide(date)
            val placed = dated && left >= minOf(place, LEAST_PLACE)
            views.setTextViewText(R.id.place, content.place)
            show(R.id.place, placed)
            views.setInt(R.id.place, "setMaxWidth", (left.coerceAtLeast(0f) * density).toInt())
            views.setTextViewText(R.id.date, if (placed) date else content.date)
            show(R.id.date, dated)

            val both = dated && options.countdown
            show(R.id.space, both)
            if (!both) views.setInt(R.id.footer, "setGravity", Gravity.CENTER)
        }
    }
}

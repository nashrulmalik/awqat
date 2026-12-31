package com.nashrulmalik.awqat.widget

import android.content.Context
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.WidgetOptions
import java.time.Instant

/** The 4x1 card with all that [PrayerWidget] shows in one box: the five times, a bar that runs out, and a line with place, date and countdown. */
class CardWidget : AwqatWidget() {
    override fun update(context: Context, now: Instant) = Companion.update(context, now)

    companion object {
        /** What styles.xml says, in dp. */
        private const val PADDING = 8
        private const val CELL_PADDING = 3
        private const val NEXT_EXTRA = 0.25f
        private const val FOOTER_PADDING = 6
        private const val BAR = 10
        private const val FOOTER_GAP = 4

        /** Lower than this, in dp, the bar gives way to the times, and then a part of the padding too. */
        private const val BAR_HEIGHT = 76
        private const val LOW = 64
        private const val LOW_PADDING = 4
        private const val LOW_FOOTER_GAP = 1

        /** The text of the last line, and how high a line is for a text size of 1. */
        private const val INFO = 12f
        private const val LOW_INFO = 10.5f
        private const val LINE = 1.18f

        /** In dp: between the left and right part of the last line, and the least that is worth showing of the place's name. */
        private const val GAP = 10
        private const val LEAST_PLACE = 36f

        private val SMALLEST = SizeF(180f, 48f)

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
            val look = WidgetLook(options.style, lightWallpaper)
            val views = RemoteViews(context.packageName, look.layout(R.layout.card, R.layout.card_clear))
            val density = context.resources.displayMetrics.density
            look.setBackground(
                views, R.drawable.card_background, R.drawable.card_background_semi,
                R.drawable.card_outline_light, R.drawable.card_outline_dark,
            )
            look.colour(views, listOf(R.id.place, R.id.date, R.id.target, R.id.countdown, R.id.colons))
            look.colourBar(views, R.id.remaining)

            val low = size.height < LOW
            val vertical = if (low) LOW_PADDING else PADDING
            val (side, top) = listOf(PADDING, vertical).map { (it * density).toInt() }
            views.setViewPadding(android.R.id.background, side, top, side, top)

            val bar = options.countdown && size.height >= BAR_HEIGHT
            views.setViewVisibility(R.id.remaining, if (bar) View.VISIBLE else View.GONE)
            if (bar) views.setProgressBar(R.id.remaining, 1000, content.part, false)
            val footer = options.place || options.countdown
            views.setViewVisibility(R.id.footer, if (footer) View.VISIBLE else View.GONE)
            val info = if (low) LOW_INFO else INFO * (widgetScale(size) ?: 1f)
            val gap = if (low) LOW_FOOTER_GAP else FOOTER_GAP
            val (beside, above) = listOf(FOOTER_PADDING, gap).map { (it * density).toInt() }
            views.setViewPadding(R.id.footer, beside, above, beside, 0)
            if (footer) footer(views, content, options, size.width - 2 * (PADDING + FOOTER_PADDING), info, density)

            val cells = content.cells
            val high = size.height - 2 * vertical - (if (bar) BAR else 0) - if (footer) gap + info * LINE else 0f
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
                views.addView(R.id.cells, cell)
            }
            views.setDirection(content.rtl)
            views.openApp(context, android.R.id.background)
            return views.fresh(context)
        }

        /**
         * Place and date on one side, the countdown on the other. Where [room] is short, first the words before the countdown go,
         * as the highlight tells the same, unless it leads to a sunrise that is not shown. Then the place's name gets shorter.
         */
        private fun footer(views: RemoteViews, content: WidgetContent, options: WidgetOptions, room: Float, info: Float, density: Float) {
            fun wide(text: String, bold: Boolean = false) = width(text, if (bold) MEDIUM else REGULAR) * info + 1
            for (id in listOf(R.id.place, R.id.date, R.id.target, R.id.countdown, R.id.colons)) {
                views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, info)
            }
            var left = room
            if (options.countdown) {
                content.countDown(views, R.id.countdown)
                content.colons(views)
                left -= wide(content.widestCountdown, true) + GAP
            } else {
                for (id in listOf(R.id.countdown, R.id.colons)) views.setViewVisibility(id, View.GONE)
            }
            val date = if (options.place) "· ${content.date}" else ""
            val place = if (options.place) wide(content.place) + 3 else 0f
            val target = wide(content.target) + 4
            val hidden = content.highlighted.at != content.countdown.until
            val dateFits = !hidden || left - target >= wide(date)
            val shown = options.countdown && (hidden || left - target >= (if (options.place) wide(date) else 0f) + minOf(place, 2 * LEAST_PLACE))
            if (shown) left -= target
            views.setTextViewText(R.id.target, content.target)
            views.setViewVisibility(R.id.target, if (shown) View.VISIBLE else View.GONE)
            if (hidden) views.setInt(R.id.target, "setMaxWidth", ((left + target).coerceAtLeast(0f) * density).toInt())

            left -= wide(date)
            val named = options.place && dateFits && left >= minOf(place, LEAST_PLACE)
            views.setTextViewText(R.id.place, content.place)
            views.setViewVisibility(R.id.place, if (named) View.VISIBLE else View.GONE)
            views.setInt(R.id.place, "setMaxWidth", (left.coerceAtLeast(0f) * density).toInt())
            views.setTextViewText(R.id.date, if (named) date else content.date)
            views.setViewVisibility(R.id.date, if (options.place && dateFits) View.VISIBLE else View.GONE)
        }
    }
}

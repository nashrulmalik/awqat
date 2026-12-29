package com.nashrulmalik.awqat.widget

import android.content.Context
import android.os.SystemClock
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.WidgetOptionsStore
import java.time.Duration
import java.time.Instant
import kotlin.math.ceil

/**
 * The 4x1 widget: place and date, a box with the five times, and a bar that runs out until the next prayer.
 * The user can add sunrise and Dhuha. During Fajr the bar runs out until sunrise, and the box then highlights
 * Fajr if it does not show sunrise.
 * Where the launcher's row is too low for the bar, the countdown moves next to the prayer's name; the user can then make
 * the widget taller. That does not stretch it: it stays in the middle. Only on a tablet, where a row is higher, it grows.
 */
class PrayerWidget : AwqatWidget() {
    override fun update(context: Context, now: Instant) = Companion.update(context, now)

    companion object {
        /** Lowest height, in dp, at which the bar fits below a still readable box. */
        private const val BAR_HEIGHT = 70

        /** The bar moves in this many steps, but at most once a minute. */
        private const val BAR_STEPS = 120

        /** What styles.xml says: how much wider the next cell is, the box's padding and theirs, and the rows around it. */
        private const val NEXT_EXTRA = 0.25f
        private const val PADDING = 4
        private const val CELL_PADDING = 3
        private const val HEADER = 19
        private const val FOOTER = 18

        /** In dp: up to this height the text has its normal size, and from this width on the widget grows with its rows. */
        private const val NORMAL_HEIGHT = 100f
        private const val TABLET_WIDTH = 480f

        /** The part of [size] that the widget fills: all of one row, and about one row's height of more. */
        private fun filled(size: SizeF, countdown: Boolean): SizeF {
            val rows = ceil(size.height / ROW_HEIGHT)
            val height = when {
                size.width >= TABLET_WIDTH -> minOf(size.height, highest(size.width))
                rows > 1 -> maxOf(size.height / rows, NORMAL_HEIGHT)
                else -> size.height
            }
            // The box gets no higher where the bar would have been.
            val bar = FOOTER * (widgetScale(SizeF(size.width, height)) ?: 1f)
            return SizeF(size.width, if (countdown) height else maxOf(height - bar, minOf(height, NORMAL_HEIGHT - FOOTER)))
        }

        fun isPlaced(context: Context) = widgetIds(context, PrayerWidget::class.java).isNotEmpty()

        /** When the first of the widgets needs redrawing; null if none is placed. */
        fun nextChange(context: Context, settings: Settings, now: Instant): Instant? {
            val edited = WidgetOptionsStore(context)
            return widgetIds(context, PrayerWidget::class.java)
                .map { edited[it]?.dhuha ?: settings.widgetDhuha }.distinct().minOfOrNull { nextChange(settings, now, it) }
        }

        /** When a widget next needs redrawing: the bar shrinks, the countdown gets shorter, the highlight moves, or the date changes. */
        fun nextChange(settings: Settings, now: Instant, dhuha: Boolean = settings.widgetDhuha): Instant {
            val schedule = settings.schedule
            val midnight = schedule.today(now).plusDays(1).atStartOfDay(settings.place.zone).toInstant()
            val (from, next) = schedule.countdown(now, dhuha)
            val step = (Duration.between(from, next).seconds / BAR_STEPS).coerceAtLeast(60)
            val tick = from.plusSeconds((Duration.between(from, now).seconds / step + 1) * step)
            // The countdown then loses a digit of its hours, or the hours with their colon.
            val shorter = listOf(10L, 1L).map { next.minusSeconds(it * 3600) }.firstOrNull { it > now } ?: next
            return minOf(tick, shorter, next, midnight)
        }

        fun update(context: Context, now: Instant) = updateWidgets(
            // Before the launcher tells any size: it picks the largest one that fits.
            context, PrayerWidget::class.java, listOf(SizeF(100f, 40f), SizeF(100f, BAR_HEIGHT.toFloat())),
        ) { size, options -> build(context, now, hasBar(size, options), size, options = options) }

        /** Without the place and date there is room for the bar in a lower widget. */
        fun hasBar(size: SizeF, options: WidgetOptions) = options.countdown && size.height >= if (options.place) BAR_HEIGHT else BAR_HEIGHT - HEADER

        /** In dp, the same for all prayers. */
        private class TextSizes(val name: Float, val time: Float)

        /** Limited by the width or by the height of the box, of which the times take [part]. */
        private fun textSizes(cells: List<WidgetCell>, size: SizeF, scale: Float, rows: Int, part: Float): TextSizes {
            val names = cells.map { it.name }
            val times = cells.map { it.time }
            val height = size.height - rows * scale - 2 * PADDING
            val cell = ((size.width - 2 * PADDING) / (cells.size + NEXT_EXTRA) - 2 * CELL_PADDING) * 0.96f
            val time = minOf(fit(times, MEDIUM, cell), height * part)
            return TextSizes(minOf(fit(names, REGULAR, cell), time * 0.65f), time)
        }

        /** [space] is in dp; without it, or up to one row high, the text has its normal size. */
        fun build(
            context: Context, now: Instant, bar: Boolean, space: SizeF? = null, lightWallpaper: Boolean = wallpaperIsLight(context),
            options: WidgetOptions = defaultOptions(context),
        ): RemoteViews {
            val size = space?.let { filled(it, options.countdown) }
            val scale = size?.takeIf { bar || !options.countdown }?.let(::widgetScale)
            val content = WidgetContent(context, now, options)
            val text = content.text
            val (from, until, _, day) = content.countdown
            val cells = content.cells
            // Only sunrise can be missing from the box.
            val target = cells.firstOrNull { it.at == until }
            val highlighted = content.highlighted
            val rows = (if (options.place) HEADER else 0) + if (bar) FOOTER else 0
            val large = when {
                size == null || !bar && options.countdown || size.height - rows <= NORMAL_HEIGHT - HEADER - FOOTER -> null
                scale == null -> textSizes(cells, size, 1f, rows, 0.365f)
                else -> textSizes(cells, size, scale, rows, 0.45f)
            }
            val row = RemoteViews(context.packageName, R.layout.widget)
            val beside = if (space == null || size == null) 0f else (space.height - size.height) / 2
            val margin = (beside * context.resources.displayMetrics.density).toInt()
            row.setViewPadding(R.id.root, 0, margin, 0, margin)
            row.removeAllViews(R.id.header)
            if (options.place) {
                val headerLayout = if (lightWallpaper) R.layout.widget_header_dark else R.layout.widget_header
                val header = RemoteViews(context.packageName, headerLayout)
                header.setTextViewText(R.id.place, content.place)
                header.setTextViewText(R.id.date, content.date)
                if (scale != null) header.enlarge(scale, R.id.header_row, HEADER, listOf(R.id.place, R.id.date), listOf(R.id.place_icon, R.id.date_icon))
                row.addView(R.id.header, header)
            }
            val look = WidgetLook(options.style, lightWallpaper)
            look.setBackground(
                row, R.drawable.widget_background, R.drawable.widget_background_semi,
                R.drawable.widget_outline_light, R.drawable.widget_outline_dark,
            )
            row.removeAllViews(android.R.id.background)
            // The launcher counts down by itself. Only the bar needs redrawing.
            val end = SystemClock.elapsedRealtime() + Duration.between(now, until).toMillis()
            row.removeAllViews(R.id.footer)
            if (bar) {
                val left = Duration.between(now, until).seconds * 1000 / Duration.between(from, until).seconds
                val footer = RemoteViews(
                    context.packageName, if (lightWallpaper) R.layout.widget_footer_dark else R.layout.widget_footer,
                )
                footer.setProgressBar(R.id.remaining, 1000, left.toInt(), false)
                val toSunrise = until == day.instant(Prayer.SUNRISE)
                val targetName = if (target == null || toSunrise) text.getString(R.string.sunrise) else target.name
                footer.setTextViewText(R.id.target, text.getString(R.string.countdown_to, targetName))
                footer.setChronometerCountDown(R.id.countdown, true)
                footer.setChronometer(R.id.countdown, end, null, true)
                content.colons(footer)
                if (scale != null) {
                    footer.enlarge(scale, R.id.footer_row, FOOTER, listOf(R.id.target, R.id.countdown, R.id.colons))
                    footer.setInt(R.id.target, "setMaxWidth", (size.width * 0.45f * context.resources.displayMetrics.density).toInt())
                }
                row.addView(R.id.footer, footer)
            }
            for (c in cells) {
                val here = c === highlighted
                val countdownHere = here && !bar && options.countdown
                val layout = when {
                    countdownHere -> R.layout.widget_cell_next_countdown
                    large == null -> if (here) R.layout.widget_cell_next else look.layout(R.layout.widget_cell, R.layout.widget_cell_clear)
                    else -> if (here) R.layout.widget_cell_next_large else look.layout(R.layout.widget_cell_large, R.layout.widget_cell_large_clear)
                }
                val cell = RemoteViews(context.packageName, layout)
                if (countdownHere) {
                    cell.setChronometerCountDown(R.id.countdown, true)
                    cell.setChronometer(R.id.countdown, end, "${c.name} · %s", true)
                    content.colons(cell, "${c.name} · ", REGULAR)
                } else {
                    cell.setTextViewText(R.id.name, c.name)
                }
                cell.setTextViewText(R.id.time, c.time)
                if (!here) look.colour(cell, listOf(R.id.name, R.id.time))
                if (large != null) {
                    cell.setTextViewTextSize(R.id.time, TypedValue.COMPLEX_UNIT_DIP, large.time)
                    cell.setTextViewTextSize(R.id.name, TypedValue.COMPLEX_UNIT_DIP, large.name)
                }
                row.addView(android.R.id.background, cell)
            }
            row.openApp(context, R.id.root)
            return row
        }
    }
}

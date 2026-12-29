package com.nashrulmalik.awqat.widget

import android.app.PendingIntent
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import com.nashrulmalik.awqat.MainActivity
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.isUnlocked
import com.nashrulmalik.awqat.data.nameIn
import com.nashrulmalik.awqat.refresh
import com.nashrulmalik.awqat.silence.nameRes
import com.nashrulmalik.awqat.ui.Formats
import java.time.Duration
import java.time.Instant

/**
 * The 4x1 widget: place and date, a box with the five times, and a bar that runs out until the next prayer.
 * The user can add sunrise and Dhuha. During Fajr the bar runs out until sunrise, and the box then highlights
 * Fajr if it does not show sunrise.
 * In a taller widget the text is larger. Where the launcher's row is too low for the bar, the countdown moves next to the prayer's name.
 */
class PrayerWidget : AppWidgetProvider() {
    // Also schedules the alarm that moves the highlight.
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        update(context, Instant.now())

    companion object {
        /** Lowest height, in dp, at which the bar fits below a still readable box. */
        private const val BAR_HEIGHT = 70

        /** The bar moves in this many steps, but at most once a minute. */
        private const val BAR_STEPS = 120

        /** From this size on, in dp, the widget is more than one row and its text grows with it. */
        private const val ROW_HEIGHT = 125f
        private const val ROW_WIDTH = 270f
        private const val MAX_SCALE = 2.2f

        /** What styles.xml says: how much wider the next cell is, the box's padding and theirs, and both rows around it. */
        private const val NEXT_EXTRA = 0.25f
        private const val PADDING = 4
        private const val CELL_PADDING = 3
        private const val LINE_PADDING = 16
        private const val ROWS = 37
        private const val NAME_FONT = "sans-serif"
        private const val TIME_FONT = "sans-serif-medium"

        /** As many as Android accepts. */
        private const val MAX_SIZES = 16

        private fun ids(context: Context): IntArray {
            if (!isUnlocked(context)) return IntArray(0) // Android refuses the question until then
            return AppWidgetManager.getInstance(context)
                ?.getAppWidgetIds(ComponentName(context, PrayerWidget::class.java)) ?: IntArray(0)
        }

        fun isPlaced(context: Context) = ids(context).isNotEmpty()

        /** When the widget next needs redrawing: the bar shrinks, the highlight moves, or the date changes. */
        fun nextChange(settings: Settings, now: Instant): Instant {
            val schedule = settings.schedule
            val midnight = schedule.today(now).plusDays(1).atStartOfDay(settings.place.zone).toInstant()
            val (from, next) = span(settings, now)
            val step = (Duration.between(from, next).seconds / BAR_STEPS).coerceAtLeast(60)
            val tick = from.plusSeconds((Duration.between(from, now).seconds / step + 1) * step)
            return minOf(tick, next, midnight)
        }

        /** What the bar runs from and to. Dhuha counts only if the widget shows it. */
        private fun span(settings: Settings, now: Instant): Pair<Instant, Instant> {
            val from = settings.schedule.previous(now).at
            val next = settings.schedule.next(now)
            val dhuha = next.day.dhuha.takeIf { settings.widgetDhuha && next.prayer == Prayer.DHUHR }
            return when {
                dhuha == null -> from to next.at
                now < dhuha -> from to dhuha
                else -> dhuha to next.at
            }
        }

        private class Cell(val name: String, val time: String, val at: Instant)

        fun update(context: Context, now: Instant) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            for (id in ids) manager.updateAppWidget(id, views(context, now, manager.getAppWidgetOptions(id)))
        }

        /** One layout for each size in which the launcher shows the widget, such as portrait and landscape. */
        private fun views(context: Context, now: Instant, options: Bundle): RemoteViews {
            fun fitting(size: SizeF) = build(context, now, bar = size.height >= BAR_HEIGHT, size)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val sizes = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
                    .orEmpty().distinct().take(MAX_SIZES)
                if (sizes.isNotEmpty()) return RemoteViews(sizes.associateWith(::fitting))
            }
            fun size(width: String, height: String) = SizeF(options.getInt(width).toFloat(), options.getInt(height).toFloat())
            val landscape = size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val portrait = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (portrait.width <= 0 || portrait.height <= 0)) {
                // The launcher has not told any size. It picks the largest one that fits.
                return RemoteViews(listOf(SizeF(100f, 40f), SizeF(100f, BAR_HEIGHT.toFloat())).associateWith(::fitting))
            }
            return RemoteViews(fitting(landscape), fitting(portrait))
        }

        /** How much larger than in one row the text above and below the box is. */
        private fun scale(size: SizeF) = minOf(size.height / ROW_HEIGHT, size.width / ROW_WIDTH).coerceIn(1f, MAX_SCALE)

        /** The largest text size, in dp, at which each of [texts] is at most [width] dp wide. */
        private fun fit(texts: List<String>, font: String, width: Float): Float {
            val paint = Paint().apply { typeface = Typeface.create(font, Typeface.NORMAL); textSize = 100f }
            return width / texts.maxOf(paint::measureText) * 100f
        }

        /** The same hint launchers use to choose the colour of icon labels. */
        private fun wallpaperIsLight(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
            val colors = runCatching {
                WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            }.getOrNull() ?: return false
            return colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
        }

        /** In dp, the same for all prayers. With [list] they are below each other instead of side by side. */
        private class TextSizes(val name: Float, val time: Float, val list: Boolean)

        /** Limited by the width or by the height of the box; whichever arrangement allows clearly larger text wins. */
        private fun textSizes(cells: List<Cell>, size: SizeF, scale: Float): TextSizes {
            val names = cells.map { it.name }
            val times = cells.map { it.time }
            val height = size.height - ROWS * scale - 2 * PADDING
            val cell = ((size.width - 2 * PADDING) / (cells.size + NEXT_EXTRA) - 2 * CELL_PADDING) * 0.96f
            val time = minOf(fit(times, TIME_FONT, cell), height * 0.45f)
            val line = (size.width - 2 * PADDING - 2 * LINE_PADDING) * 0.94f
            val lineTime = minOf(fit(times, TIME_FONT, line * 0.45f), height / names.size * 0.62f)
            if (lineTime > time * 1.1f) {
                return TextSizes(minOf(fit(names, NAME_FONT, line * 0.55f), lineTime * 0.8f), lineTime, list = true)
            }
            return TextSizes(minOf(fit(names, NAME_FONT, cell), time * 0.65f), time, list = false)
        }

        /** [size] is in dp; without it, or up to one row high, the text has its normal size. */
        fun build(context: Context, now: Instant, bar: Boolean, size: SizeF? = null): RemoteViews {
            val scale = size?.takeIf { bar && it.height > ROW_HEIGHT }?.let(::scale)
            val text = ContextCompat.getContextForLanguage(context)
            val formats = Formats(text)
            val settings = SettingsStore.get(context).flow.value
            val schedule = settings.schedule
            // After Isha this is already tomorrow's day.
            val day = schedule.next(now).day
            val (from, until) = span(settings, now)
            fun cell(name: Int, at: Instant) =
                Cell(text.getString(name), formats.shortTime(at.atZone(day.zone).toLocalTime()), at)
            fun cell(prayer: Prayer) =
                cell(if (schedule.isJumuah(prayer, day.date)) R.string.jumuah else prayer.nameRes(), day.instant(prayer))
            val cells = buildList {
                add(cell(Prayer.FAJR))
                if (settings.widgetSunrise) add(cell(R.string.sunrise_short, day.instant(Prayer.SUNRISE)))
                if (settings.widgetDhuha) day.dhuha?.let { add(cell(R.string.dhuha, it)) }
                for (prayer in Prayer.obligatory - Prayer.FAJR) add(cell(prayer))
            }
            // Only sunrise can be missing from the box.
            val target = cells.firstOrNull { it.at == until }
            val highlighted = target ?: cells.first()
            val large = if (size == null || scale == null) null else textSizes(cells, size, scale)
            val row = RemoteViews(context.packageName, if (large?.list == true) R.layout.widget_list else R.layout.widget)
            val lightWallpaper = wallpaperIsLight(context)
            val headerLayout = if (lightWallpaper) R.layout.widget_header_dark else R.layout.widget_header
            val header = RemoteViews(context.packageName, headerLayout)
            header.setTextViewText(R.id.place, settings.place.nameIn(formats.locale))
            header.setTextViewText(R.id.date, formats.weekday(schedule.today(now)))
            if (scale != null) header.enlarge(scale, R.id.header_row, 19, listOf(R.id.place, R.id.date), listOf(R.id.place_icon, R.id.date_icon))
            row.removeAllViews(R.id.header)
            row.addView(R.id.header, header)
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
                if (scale != null) {
                    footer.enlarge(scale, R.id.footer_row, 18, listOf(R.id.target, R.id.countdown))
                    footer.setInt(R.id.target, "setMaxWidth", (size.width * 0.45f * context.resources.displayMetrics.density).toInt())
                }
                row.addView(R.id.footer, footer)
            }
            for (c in cells) {
                val here = c === highlighted
                val countdownHere = here && !bar
                val layout = when {
                    countdownHere -> R.layout.widget_cell_next_countdown
                    large == null -> if (here) R.layout.widget_cell_next else R.layout.widget_cell
                    large.list -> if (here) R.layout.widget_line_next else R.layout.widget_line
                    else -> if (here) R.layout.widget_cell_next_large else R.layout.widget_cell_large
                }
                val cell = RemoteViews(context.packageName, layout)
                if (countdownHere) {
                    cell.setChronometerCountDown(R.id.countdown, true)
                    cell.setChronometer(R.id.countdown, end, "${c.name} · %s", true)
                } else {
                    cell.setTextViewText(R.id.name, c.name)
                }
                cell.setTextViewText(R.id.time, c.time)
                if (large != null) {
                    cell.setTextViewTextSize(R.id.time, TypedValue.COMPLEX_UNIT_DIP, large.time)
                    cell.setTextViewTextSize(R.id.name, TypedValue.COMPLEX_UNIT_DIP, large.name)
                }
                row.addView(android.R.id.background, cell)
            }
            row.setOnClickPendingIntent(
                R.id.root,
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            return row
        }

        /** Before Android 12 the height of a row is fixed, so its text keeps its size. */
        private fun RemoteViews.enlarge(scale: Float, row: Int, height: Int, texts: List<Int>, icons: List<Int> = emptyList()) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
            for (id in texts) setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, 12 * scale)
            setViewLayoutHeight(row, height * scale, TypedValue.COMPLEX_UNIT_DIP)
            for (id in icons) {
                setViewLayoutWidth(id, 14 * scale, TypedValue.COMPLEX_UNIT_DIP)
                setViewLayoutHeight(id, 14 * scale, TypedValue.COMPLEX_UNIT_DIP)
            }
        }
    }
}

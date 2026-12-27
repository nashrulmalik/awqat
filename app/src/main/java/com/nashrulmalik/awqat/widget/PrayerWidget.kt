package com.nashrulmalik.awqat.widget

import android.app.PendingIntent
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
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
 * During Fajr it runs out until sunrise. The box stays the day's timetable, so it then highlights Fajr.
 * Where the launcher's row is too low for the bar, the countdown moves next to the prayer's name.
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
            val from = schedule.previous(now).at
            val next = schedule.next(now).at
            val step = (Duration.between(from, next).seconds / BAR_STEPS).coerceAtLeast(60)
            val tick = from.plusSeconds((Duration.between(from, now).seconds / step + 1) * step)
            return minOf(tick, next, midnight)
        }

        fun update(context: Context, now: Instant) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val manager = AppWidgetManager.getInstance(context)
            val low = build(context, now, bar = false)
            val full = build(context, now, bar = true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // The launcher picks the largest one that fits.
                val sizes = mapOf(SizeF(100f, 40f) to low, SizeF(100f, BAR_HEIGHT.toFloat()) to full)
                manager.updateAppWidget(ids, RemoteViews(sizes))
            } else {
                for (id in ids) {
                    // The maximum height is the one in portrait.
                    val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
                    manager.updateAppWidget(id, if (height >= BAR_HEIGHT) full else low)
                }
            }
        }

        /** The same hint launchers use to choose the colour of icon labels. */
        private fun wallpaperIsLight(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
            val colors = runCatching {
                WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            }.getOrNull() ?: return false
            return colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
        }

        fun build(context: Context, now: Instant, bar: Boolean): RemoteViews {
            val text = ContextCompat.getContextForLanguage(context)
            val formats = Formats(text)
            val settings = SettingsStore.get(context).flow.value
            val schedule = settings.schedule
            // After Isha this is already tomorrow's day.
            val next = schedule.next(now)
            val row = RemoteViews(context.packageName, R.layout.widget)
            val lightWallpaper = wallpaperIsLight(context)
            val headerLayout = if (lightWallpaper) R.layout.widget_header_dark else R.layout.widget_header
            val header = RemoteViews(context.packageName, headerLayout)
            header.setTextViewText(R.id.place, settings.place.nameIn(formats.locale))
            header.setTextViewText(R.id.date, formats.weekday(schedule.today(now)))
            row.removeAllViews(R.id.header)
            row.addView(R.id.header, header)
            row.removeAllViews(android.R.id.background)
            // The launcher counts down by itself. Only the bar needs redrawing.
            val end = SystemClock.elapsedRealtime() + Duration.between(now, next.at).toMillis()
            row.removeAllViews(R.id.footer)
            if (bar) {
                val from = schedule.previous(now).at
                val left = Duration.between(now, next.at).seconds * 1000 / Duration.between(from, next.at).seconds
                val footer = RemoteViews(
                    context.packageName, if (lightWallpaper) R.layout.widget_footer_dark else R.layout.widget_footer,
                )
                footer.setProgressBar(R.id.remaining, 1000, left.toInt(), false)
                val nextName = if (schedule.isJumuah(next.prayer, next.day.date)) R.string.jumuah else next.prayer.nameRes()
                footer.setTextViewText(R.id.target, text.getString(R.string.countdown_to, text.getString(nextName)))
                footer.setChronometerCountDown(R.id.countdown, true)
                footer.setChronometer(R.id.countdown, end, null, true)
                row.addView(R.id.footer, footer)
            }
            val highlighted = if (next.prayer == Prayer.SUNRISE) Prayer.FAJR else next.prayer
            for (prayer in Prayer.obligatory) {
                val countdownHere = prayer == highlighted && !bar
                val layout = when {
                    countdownHere -> R.layout.widget_cell_next_countdown
                    prayer == highlighted -> R.layout.widget_cell_next
                    else -> R.layout.widget_cell
                }
                val name = if (schedule.isJumuah(prayer, next.day.date)) R.string.jumuah else prayer.nameRes()
                val time = next.day.instant(prayer).atZone(next.day.zone).toLocalTime()
                val cell = RemoteViews(context.packageName, layout)
                if (countdownHere) {
                    cell.setChronometerCountDown(R.id.countdown, true)
                    cell.setChronometer(R.id.countdown, end, text.getString(name) + " · %s", true)
                } else {
                    cell.setTextViewText(R.id.name, text.getString(name))
                }
                cell.setTextViewText(R.id.time, formats.shortTime(time))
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
    }
}

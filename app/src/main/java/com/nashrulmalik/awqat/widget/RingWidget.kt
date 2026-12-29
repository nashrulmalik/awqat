package com.nashrulmalik.awqat.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.nashrulmalik.awqat.MainActivity
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.nameIn
import com.nashrulmalik.awqat.refresh
import com.nashrulmalik.awqat.silence.nameRes
import com.nashrulmalik.awqat.ui.Formats
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** The 4x1 capsule with only the next time, place and date, beside a ring that runs out until then. */
class RingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        update(context, Instant.now())

    companion object {
        /** The ring's bitmap, in pixels: enough for a row on a sharp screen. Its stroke is a twelfth of it. */
        private const val PIXELS = 336
        private const val STROKE = PIXELS / 12f

        /** What styles.xml says, in dp. */
        private const val PADDING = 8
        private const val GAP = 8
        private const val NAME_GAP = 6
        private const val ICON = 17f

        /** Less of the place's name than this, in dp, says nothing. */
        private const val LEAST_PLACE = 36f

        /** The units beside the numbers in the ring are this much smaller. */
        private const val UNIT = 0.62f

        /** Until the launcher tells the size, the smallest it can be. */
        private val SMALLEST = SizeF(180f, 48f)

        fun isPlaced(context: Context) = widgetIds(context, RingWidget::class.java).isNotEmpty()

        /** All times are whole minutes, and so is what is left. */
        fun nextChange(now: Instant): Instant = now.truncatedTo(ChronoUnit.MINUTES).plusSeconds(60)

        fun update(context: Context, now: Instant) {
            if (!isPlaced(context)) return
            val rings = rings(context, now)
            val light = wallpaperIsLight(context)
            updateWidgets(context, RingWidget::class.java, listOf(SMALLEST)) { build(context, now, it, rings, light) }
        }

        /** The ring behind and the part that is left. The layout colours them, so that they follow the theme. */
        private fun rings(context: Context, now: Instant): Pair<Bitmap, Bitmap> {
            val settings = SettingsStore.get(context).flow.value
            val (from, until) = settings.schedule.countdown(now, settings.widgetDhuha)
            val left = 360f * Duration.between(now, until).seconds / Duration.between(from, until).seconds
            // The round ends stick out by half a stroke each; leave a little more than that between the parts.
            val gap = Math.toDegrees(1.6 * STROKE / ((PIXELS - STROKE) / 2)).toFloat()
            fun arc(start: Float, sweep: Float) = createBitmap(PIXELS, PIXELS, Bitmap.Config.ALPHA_8).also {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = STROKE
                    strokeCap = Paint.Cap.ROUND
                }
                val edge = STROKE / 2
                Canvas(it).drawArc(edge, edge, PIXELS - edge, PIXELS - edge, start - 90, sweep, false, paint)
            }
            fun part(start: Float, sweep: Float) =
                if (sweep > 360 - gap) arc(0f, 360f) else arc(start + gap / 2, (sweep - gap).coerceAtLeast(0.1f))
            val passed = 360 - left
            val track = if (passed < gap) createBitmap(PIXELS, PIXELS, Bitmap.Config.ALPHA_8) else part(0f, passed)
            return track to part(passed, left)
        }

        fun build(
            context: Context, now: Instant, size: SizeF, lightWallpaper: Boolean = wallpaperIsLight(context),
        ): RemoteViews = build(context, now, size, rings(context, now), lightWallpaper)

        /** [size] is in dp. */
        private fun build(
            context: Context, now: Instant, size: SizeF, rings: Pair<Bitmap, Bitmap>, lightWallpaper: Boolean,
        ): RemoteViews {
            val text = ContextCompat.getContextForLanguage(context)
            val formats = Formats(text)
            val settings = SettingsStore.get(context).flow.value
            val schedule = settings.schedule
            val (_, until, prayer, day) = schedule.countdown(now, settings.widgetDhuha)
            val name = text.getString(
                when {
                    prayer == null -> R.string.dhuha
                    schedule.isJumuah(prayer, day.date) -> R.string.jumuah
                    else -> prayer.nameRes()
                },
            )
            val time = formats.time(until.atZone(day.zone).toLocalTime())
            val look = WidgetLook(settings.widgetStyle, lightWallpaper)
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
                .let { if (text.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) it.reversed() else it }
            views.setViewPadding(R.id.texts, padding[0], 0, padding[1], 0)

            views.setTextViewText(R.id.name, name)
            views.setTextViewText(R.id.time, time)
            val wide = width(name, REGULAR) + width(time, MEDIUM)
            val main = minOf((room - NAME_GAP) * 0.98f / wide, size.height * 0.32f)
            for (id in listOf(R.id.name, R.id.time)) views.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, main)
            views.placeAndDate(settings.place.nameIn(formats.locale), formats.weekday(schedule.today(now)), room, size.height, density)

            // Rounded up like on the first page, so that one minute shows until the time has really begun.
            val minutes = ((Duration.between(now, until).seconds + 59) / 60).toInt()
            val lines = listOfNotNull(
                formats.duration(minutes / 60 * 60).takeIf { minutes >= 60 },
                formats.duration(minutes % 60).takeIf { minutes % 60 > 0 },
            )
            views.setTextViewText(R.id.left, lines.map(::smallUnits).reduce { a, b -> a.append("\n").append(b) })
            val widest = lines.maxOf { line -> line.partition(Char::isDigit).let { width(it.first, MEDIUM) + UNIT * width(it.second, MEDIUM) } }
            val left = if (lines.size > 1) minOf(ring * 0.57f / widest, ring * 0.27f) else minOf(ring * 0.66f / widest, ring * 0.32f)
            views.setTextViewTextSize(R.id.left, TypedValue.COMPLEX_UNIT_DIP, left)

            views.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            return views
        }

        private val REGULAR = Typeface.create("sans-serif", Typeface.NORMAL)
        private val MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        /** For a text size of 1. */
        private fun width(text: String, font: Typeface) =
            Paint().apply { typeface = font; textSize = 100f }.measureText(text) / 100

        private fun smallUnits(line: String) = SpannableStringBuilder(line).apply {
            var from = 0
            while (from < line.length) {
                var to = from
                while (to < line.length && line[to].isDigit() == line[from].isDigit()) to++
                if (!line[from].isDigit()) setSpan(RelativeSizeSpan(UNIT), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                from = to
            }
        }

        /** The date is always whole. In a narrow widget the icons go first, then the end of the place's name. */
        private fun RemoteViews.placeAndDate(place: String, date: String, room: Float, height: Float, density: Float) {
            setTextViewText(R.id.place, place)
            setTextViewText(R.id.date, date)
            val placeWidth = width(place, REGULAR) * 12 + 1
            val dateWidth = width(date, REGULAR) * 12 + 1
            val icons = room - dateWidth - 2 * ICON - GAP >= minOf(placeWidth, LEAST_PLACE)
            if (!icons) for (id in listOf(R.id.place_icon, R.id.date_icon)) setViewVisibility(id, View.GONE)
            val fixed = if (icons) 2 * ICON + GAP else GAP.toFloat()
            // Before Android 12 the size of the icons is fixed, so the text keeps its size too.
            val most = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) minOf(height / 100, 2f) else 1f
            val scale = minOf(most, room / (placeWidth + dateWidth + fixed)).coerceAtLeast(1f)
            for (id in listOf(R.id.place, R.id.date)) setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, 12 * scale)
            if (scale > 1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                for (id in listOf(R.id.place_icon, R.id.date_icon)) {
                    setViewLayoutWidth(id, 14 * scale, TypedValue.COMPLEX_UNIT_DIP)
                    setViewLayoutHeight(id, 14 * scale, TypedValue.COMPLEX_UNIT_DIP)
                }
            }
            val left = room - (dateWidth + fixed) * scale
            if (left < minOf(placeWidth, LEAST_PLACE)) setViewVisibility(R.id.place, View.GONE)
            setInt(R.id.place, "setMaxWidth", (left.coerceAtLeast(0f) * density).toInt())
        }
    }
}

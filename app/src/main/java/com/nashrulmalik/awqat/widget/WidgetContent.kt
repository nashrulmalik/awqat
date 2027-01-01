package com.nashrulmalik.awqat.widget

import android.annotation.SuppressLint
import android.app.LocaleManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.ScaleXSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.nashrulmalik.awqat.MainActivity
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.nameIn
import com.nashrulmalik.awqat.silence.nameRes
import com.nashrulmalik.awqat.ui.Formats
import java.time.Duration
import java.time.Instant

internal class WidgetCell(val name: String, val time: String, val at: Instant)

/** What the widgets tell, in the language of the app. */
internal class WidgetContent(context: Context, now: Instant, options: WidgetOptions) {
    val text: Context = ContextCompat.getContextForLanguage(context)
    val rtl = text.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
    val formats = Formats(text)
    private val settings = SettingsStore.get(context).flow.value
    private val schedule = settings.schedule

    /** After Isha its day is already tomorrow. */
    val countdown = schedule.countdown(now, options.dhuha)
    private val day = countdown.day
    val name = countdown.prayer?.let(::name) ?: text.getString(R.string.dhuha)
    val time = formats.time(countdown.until.atZone(day.zone).toLocalTime())
    val place = settings.place.nameIn(formats.locale)
    val date = formats.weekday(schedule.today(now))

    /** Rounded up like on the first page, so that one minute shows until the time has really begun. */
    private val minutes = ((Duration.between(now, countdown.until).seconds + 59) / 60).toInt()

    /** Then the minutes and seconds are counted down, which the launcher does by itself. */
    private val remaining = Duration.between(now, countdown.until)
    val lastHour = remaining.seconds <= 3600

    /** The hours alone and the minutes beyond them, in whole words. */
    val hours = formats.duration(minutes / 60 * 60, wide = true)
    val minutesBeyond = if (minutes % 60 > 0) formats.duration(minutes % 60, wide = true) else null

    /** Lets [id] tick, without a word for the unit: the seconds tell that it is a countdown. */
    fun countDown(views: RemoteViews, id: Int) = count(views, id, true)

    /** Writes [text] into the same view, which must stop first. It keeps the time, which it tells to screen readers. */
    fun stand(views: RemoteViews, id: Int, text: CharSequence) {
        count(views, id, false)
        views.setTextViewText(id, text)
    }

    private fun count(views: RemoteViews, id: Int, started: Boolean) {
        views.setChronometerCountDown(id, true)
        views.setChronometer(id, SystemClock.elapsedRealtime() + remaining.toMillis(), null, started)
    }

    /**
     * Android writes 29.45 where the phone's language has points in its times, which looks like one of the prayer times.
     * The point lies where the lower dot of a colon does, so that a colon over it makes 29:45. All else is invisible.
     * At a large [size], in pixels, it should be the true one, since the widths of letters are rounded.
     */
    fun colons(views: RemoteViews, before: String = "", font: Typeface = BOLD, size: Float = 100f) {
        val shown = countsWithPoints(text)
        views.setViewVisibility(R.id.colons, if (shown) View.VISIBLE else View.GONE)
        if (!shown) return
        val line = SpannableStringBuilder(before + if (lastHour) "00:00" else "0".repeat(if (remaining.toHours() < 10) 1 else 2) + ":00:00")
        val asWide = width(".", font, size) / width(":", font, size)
        for (i in line.indices) {
            if (i < before.length || line[i] != ':') {
                line.setSpan(ForegroundColorSpan(Color.TRANSPARENT), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                line.setSpan(ScaleXSpan(asWide), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        views.setTextViewText(R.id.colons, line)
    }

    /** The part that is left, of 1000. */
    val part = (remaining.seconds * 1000 / Duration.between(countdown.from, countdown.until).seconds).toInt()

    /** As wide as the minutes and seconds can be. */
    val widestSeconds = formats.number(0).repeat(4) + ":"

    /** As wide as the hours, minutes and seconds that are left. */
    val widestCountdown get() = if (lastHour) widestSeconds else formats.number(0).repeat(if (remaining.toHours() < 10) 5 else 6) + "::"

    /** The hours and the minutes that are left, without those that are zero. */
    val left = listOfNotNull(
        formats.duration(minutes / 60 * 60).takeIf { minutes >= 60 },
        formats.duration(minutes % 60).takeIf { minutes % 60 > 0 },
    )

    /** The five prayers, and sunrise and Dhuha if the user added them. */
    val cells = buildList {
        add(cell(Prayer.FAJR))
        if (options.sunrise) add(cell(text.getString(R.string.sunrise_short), day.instant(Prayer.SUNRISE)))
        if (options.dhuha) day.dhuha?.let { add(cell(text.getString(R.string.dhuha), it)) }
        for (prayer in Prayer.obligatory - Prayer.FAJR) add(cell(prayer))
    }

    /** The next one, or Fajr until a sunrise that is not shown. */
    val highlighted = cells.firstOrNull { it.at == countdown.until } ?: cells.first()

    /** Says what the countdown leads to. In full, as there is room for it. */
    val target: String = text.getString(
        R.string.countdown_to,
        cells.firstOrNull { it.at == countdown.until && it.at != day.instant(Prayer.SUNRISE) }?.name ?: text.getString(R.string.sunrise),
    )

    private fun name(prayer: Prayer) =
        text.getString(if (schedule.isJumuah(prayer, day.date)) R.string.jumuah else prayer.nameRes())

    private fun cell(name: String, at: Instant) = WidgetCell(name, formats.shortTime(at.atZone(day.zone).toLocalTime()), at)

    private fun cell(prayer: Prayer) = cell(name(prayer), day.instant(prayer))
}

/**
 * Whether the launcher, which speaks the phone's language and not the app's, counts down as 29.45: with points, and with
 * 0 to 9, which are all equally wide.
 */
@SuppressLint("DiscouragedApi") // Android's own format for a Chronometer has no public name
private fun countsWithPoints(context: Context): Boolean {
    val phone = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.getSystemService(LocaleManager::class.java)?.systemLocales?.takeUnless { it.isEmpty }
    } else {
        null
    } ?: Resources.getSystem().configuration.locales
    val resources = context.createConfigurationContext(Configuration().apply { setLocales(phone) }).resources
    val format = resources.getIdentifier("elapsed_time_short_format_mm_ss", "string", "android")
    return format != 0 && '.' in resources.getString(format) && String.format(phone[0], "%d", 0) == "0"
}

/** For a widget that was not edited. */
internal fun defaultOptions(context: Context) = WidgetOptions(SettingsStore.get(context).flow.value)

/** The app's language can have another direction than the launcher's. */
internal fun RemoteViews.setDirection(rtl: Boolean) =
    setInt(android.R.id.background, "setLayoutDirection", if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR)

/**
 * The launcher keeps the views of a layout that it already shows, with all that an earlier drawing did to them: what was
 * hidden stays so, and a ring keeps its size, since an image does not notice a new maximum width. Views inside another
 * layout are made anew.
 */
internal fun RemoteViews.fresh(context: Context) = RemoteViews(context.packageName, R.layout.fresh).also {
    it.removeAllViews(R.id.root)
    it.addView(R.id.root, this)
}

internal fun RemoteViews.openApp(context: Context, id: Int) = setOnClickPendingIntent(
    id, PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
)

/** The ring's bitmap, in pixels: enough for a row on a sharp screen. */
private const val PIXELS = 336

/** The units beside the numbers in the ring are this much smaller. */
internal const val UNIT = 0.62f

/** What styles.xml says, in dp: an icon with its margin, and the space between place and date. */
private const val ICON = 17f
private const val GAP = 8

/** Less of the place's name than this, in dp, says nothing. */
private const val LEAST_PLACE = 36f

/** A turn of the ring takes as long as one of a clock's minute hand. */
private const val TURN = 3600f

/**
 * The whole ring behind, and on it the part that is left: whole too until the last hour, which it then counts down.
 * The layout colours them, so that they follow the theme.
 */
internal fun rings(until: Instant, now: Instant, pixels: Int = PIXELS, stroke: Float = pixels / 12f): Pair<Bitmap, Bitmap> {
    val left = 360 * (Duration.between(now, until).seconds / TURN).coerceAtMost(1f)
    fun arc(start: Float, sweep: Float) = createBitmap(pixels, pixels, Bitmap.Config.ALPHA_8).also {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
        }
        val edge = stroke / 2
        Canvas(it).drawArc(edge, edge, pixels - edge, pixels - edge, start - 90, sweep, false, paint)
    }
    if (left == 360f) return arc(0f, 360f).let { it to it }
    // The round ends stick out by half a stroke each, so the arc itself is shorter. It ends at the top.
    val end = Math.toDegrees(stroke / (pixels - stroke).toDouble()).toFloat()
    val sweep = (left - 2 * end).coerceAtLeast(0.1f)
    return arc(0f, 360f) to arc(360 - end - sweep, sweep)
}

internal val REGULAR = Typeface.create("sans-serif", Typeface.NORMAL)
internal val MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL)
internal val BOLD = Typeface.create("sans-serif", Typeface.BOLD)

/** For a text size of 1. */
internal fun width(text: String, font: Typeface, measured: Float = 100f) =
    Paint().apply { typeface = font; textSize = measured }.measureText(text) / measured

internal fun smallUnits(line: String) = SpannableStringBuilder(line).apply {
    var from = 0
    while (from < line.length) {
        var to = from
        while (to < line.length && line[to].isDigit() == line[from].isDigit()) to++
        if (!line[from].isDigit()) setSpan(RelativeSizeSpan(UNIT), from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        from = to
    }
}

/** The date is always whole. In a narrow widget the icons go first, then the end of the place's name. */
internal fun RemoteViews.placeAndDate(place: String, date: String, room: Float, height: Float, density: Float) {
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

/** The largest text size at which each of [texts] is at most [width] wide. */
internal fun fit(texts: List<String>, font: Typeface, width: Float): Float = width / texts.maxOf { width(it, font) }

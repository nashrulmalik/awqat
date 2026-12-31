package com.nashrulmalik.awqat.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.annotation.StringRes
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.WidgetOptionsStore
import com.nashrulmalik.awqat.refresh
import java.time.Instant

/** What all our widgets do alike. */
abstract class AwqatWidget : AppWidgetProvider() {
    // Also schedules the alarm for the next drawing.
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onDeleted(context: Context, ids: IntArray) {
        val store = WidgetOptionsStore(context)
        for (id in ids) store[id] = null
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        update(context, Instant.now())

    protected abstract fun update(context: Context, now: Instant)
}

/** [size] is the usual one, in dp, until the launcher tells it. */
enum class WidgetKind(val provider: Class<out AwqatWidget>, @param:StringRes val description: Int, private val size: SizeF) {
    TIMES(PrayerWidget::class.java, R.string.widget_desc, SizeF(340f, 90f)),
    RING(RingWidget::class.java, R.string.ring_desc, SizeF(340f, 90f)),
    SUN(SunWidget::class.java, R.string.sun_desc, SizeF(340f, 290f)),
    DIAL(DialWidget::class.java, R.string.dial_desc, SizeF(340f, 190f)),
    CARD(CardWidget::class.java, R.string.card_desc, SizeF(340f, 90f));

    /** The capsule shows one time only, and always counts down to sunrise. */
    val canShowSunrise get() = this != RING
    val canShowPlace get() = this != DIAL

    fun size(context: Context, id: Int): SizeF {
        val options = AppWidgetManager.getInstance(context)?.getAppWidgetOptions(id) ?: return size
        val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return if (width > 0 && height > 0) SizeF(width.toFloat(), height.toFloat()) else size
    }

    /** As it looks on a dark wallpaper. */
    fun preview(context: Context, now: Instant, size: SizeF, options: WidgetOptions): RemoteViews = when (this) {
        TIMES -> PrayerWidget.build(context, now, PrayerWidget.hasBar(size, options), size, false, options)
        RING -> RingWidget.build(context, now, size, false, options)
        SUN -> SunWidget.build(context, now, size, false, options)
        DIAL -> DialWidget.build(context, now, size, false, options)
        CARD -> CardWidget.build(context, now, size, false, options)
    }

    companion object {
        /** The widgets on the home screen, with their numbers. */
        fun placed(context: Context): List<Pair<WidgetKind, Int>> =
            entries.flatMap { kind -> widgetIds(context, kind.provider).map { kind to it } }
    }
}

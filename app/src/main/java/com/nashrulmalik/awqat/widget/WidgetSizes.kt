package com.nashrulmalik.awqat.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.core.os.BundleCompat
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.WidgetOptionsStore
import com.nashrulmalik.awqat.data.isUnlocked

/** From this size on, in dp, a widget is more than one row and its text grows with it. */
internal const val ROW_HEIGHT = 125f
private const val ROW_WIDTH = 270f
private const val MAX_SCALE = 2.2f

/** As many as Android accepts. */
private const val MAX_SIZES = 16

internal fun widgetIds(context: Context, widget: Class<out AppWidgetProvider>): IntArray {
    if (!isUnlocked(context)) return IntArray(0) // Android refuses the question until then
    return AppWidgetManager.getInstance(context)?.getAppWidgetIds(ComponentName(context, widget)) ?: IntArray(0)
}

/** Draws each placed [widget] with [build] for its own options and sizes, or for [unknown] until the launcher tells them. */
internal fun updateWidgets(
    context: Context,
    widget: Class<out AppWidgetProvider>,
    unknown: List<SizeF>,
    build: (SizeF, WidgetOptions) -> RemoteViews,
) {
    val ids = widgetIds(context, widget)
    if (ids.isEmpty()) return
    val manager = AppWidgetManager.getInstance(context)
    val edited = WidgetOptionsStore(context)
    val usual = defaultOptions(context)
    for (id in ids) {
        val options = edited[id] ?: usual
        manager.updateAppWidget(id, sized(manager.getAppWidgetOptions(id), unknown) { build(it, options) })
    }
}

/** One layout for each size in which the launcher shows the widget, such as portrait and landscape. */
private fun sized(options: Bundle, unknown: List<SizeF>, build: (SizeF) -> RemoteViews): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val sizes = BundleCompat.getParcelableArrayList(options, AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
            .orEmpty().distinct().take(MAX_SIZES)
        if (sizes.isNotEmpty()) return RemoteViews(sizes.associateWith(build))
    }
    fun size(width: String, height: String) = SizeF(options.getInt(width).toFloat(), options.getInt(height).toFloat())
    val landscape = size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    val portrait = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (portrait.width <= 0 || portrait.height <= 0)) {
        return RemoteViews(unknown.associateWith(build))
    }
    return RemoteViews(build(landscape), build(portrait))
}

/** How much larger than in one row the text of a fixed size is; null in one row. */
internal fun widgetScale(size: SizeF): Float? =
    if (size.height <= ROW_HEIGHT) null else minOf(size.height / ROW_HEIGHT, size.width / ROW_WIDTH).coerceIn(1f, MAX_SCALE)

/** From this height on, [widgetScale] does not grow at this width. */
internal fun highest(width: Float) = ROW_HEIGHT * (width / ROW_WIDTH).coerceIn(1f, MAX_SCALE)

/** Before Android 12 the height of a row is fixed, so its text keeps its size. */
internal fun RemoteViews.enlarge(scale: Float, row: Int, height: Int, texts: List<Int>, icons: List<Int> = emptyList()) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    for (id in texts) setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, 12 * scale)
    setViewLayoutHeight(row, height * scale, TypedValue.COMPLEX_UNIT_DIP)
    for (id in icons) {
        setViewLayoutWidth(id, 14 * scale, TypedValue.COMPLEX_UNIT_DIP)
        setViewLayoutHeight(id, 14 * scale, TypedValue.COMPLEX_UNIT_DIP)
    }
}

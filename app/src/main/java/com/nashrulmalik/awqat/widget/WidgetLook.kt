package com.nashrulmalik.awqat.widget

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.WidgetStyle
import java.time.Instant

/**
 * With a background the colours follow the phone's theme unless the options say otherwise, which only resources do by themselves.
 * Without one the text is on the wallpaper, and only that decides: white with a shadow, or dark on a light one.
 */
internal class WidgetLook(private val style: WidgetStyle, private val lightWallpaper: Boolean, private val outline: Boolean, private val own: WidgetColors?) {
    constructor(context: Context, now: Instant, options: WidgetOptions, lightWallpaper: Boolean) :
        this(options.style, lightWallpaper, options.outline, WidgetColors.of(context, now, options))

    private val dark = style == WidgetStyle.CLEAR && lightWallpaper

    fun layout(normal: Int, clear: Int) = if (style == WidgetStyle.CLEAR && !lightWallpaper) clear else normal

    fun setBackground(views: RemoteViews, solid: Int, semi: Int, light: Int, dark: Int, id: Int = android.R.id.background) {
        val background = when (style) {
            WidgetStyle.SOLID, WidgetStyle.APP -> solid
            WidgetStyle.SEMI -> semi
            // The one of the whole widget is only an outline.
            WidgetStyle.CLEAR -> if (!outline && id == android.R.id.background) 0 else if (lightWallpaper) dark else light
        }
        views.setInt(id, "setBackgroundResource", background)
        // The launcher may still have the colour of an earlier drawing.
        if (own == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setColorStateList(id, "setBackgroundTintList", null as ColorStateList?)
        }
    }

    fun colour(views: RemoteViews, texts: List<Int>, images: List<Int> = emptyList()) {
        if (!dark) return
        for (id in texts) views.setTextColor(id, DARK)
        for (id in images) views.setInt(id, "setColorFilter", DARK)
    }

    /** Gives views the colour of a [part], if it is another one than the layout's: see [WidgetColors.of]. A background keeps its opacity. */
    fun paint(views: RemoteViews, part: Part, texts: List<Int> = emptyList(), images: List<Int> = emptyList(), boxes: List<Int> = emptyList()) {
        if (own == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val (day, night) = listOf(own.day, own.night).map { it.getValue(part) }
        for (id in texts) views.setColorInt(id, "setTextColor", day, night)
        for (id in images) views.setColorInt(id, "setColorFilter", day, night)
        for (id in boxes) views.setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(day), ColorStateList.valueOf(night))
    }

    /** A prayer with its time, which is on a box of its own if it is the [next] one. */
    fun paintCell(views: RemoteViews, next: Boolean) {
        if (next) {
            paint(views, Part.ON_NEXT, listOf(R.id.name, R.id.time, R.id.countdown, R.id.colons))
            paint(views, Part.NEXT, boxes = listOf(R.id.highlight))
        } else {
            paint(views, Part.NAME, listOf(R.id.name))
            paint(views, Part.TIME, listOf(R.id.time))
        }
    }

    fun paintBar(views: RemoteViews, id: Int) {
        if (own == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        for ((method, part) in listOf("setProgressTintList" to Part.NEXT, "setProgressBackgroundTintList" to Part.BOX)) {
            val (day, night) = listOf(own.day, own.night).map { ColorStateList.valueOf(it.getValue(part)) }
            views.setColorStateList(id, method, day, night)
        }
    }

    private companion object {
        val DARK = Color.rgb(0x1A, 0x1C, 0x1E)
    }
}

/** The same hint launchers use to choose the colour of icon labels. */
internal fun wallpaperIsLight(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val colors = runCatching {
        WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
    }.getOrNull() ?: return false
    return colors.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0
}

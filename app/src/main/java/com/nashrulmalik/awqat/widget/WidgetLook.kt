package com.nashrulmalik.awqat.widget

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.widget.RemoteViews
import com.nashrulmalik.awqat.data.WidgetStyle

/**
 * With a background the colours follow the theme, which only resources do by themselves.
 * Without one the text is on the wallpaper, and only that decides: white with a shadow, or dark on a light one.
 */
internal class WidgetLook(private val style: WidgetStyle, private val lightWallpaper: Boolean) {
    private val dark = style == WidgetStyle.CLEAR && lightWallpaper

    fun layout(normal: Int, clear: Int) = if (style == WidgetStyle.CLEAR && !lightWallpaper) clear else normal

    fun setBackground(views: RemoteViews, solid: Int, semi: Int, light: Int, dark: Int) {
        val background = when (style) {
            WidgetStyle.SOLID -> solid
            WidgetStyle.SEMI -> semi
            WidgetStyle.CLEAR -> if (lightWallpaper) dark else light
        }
        views.setInt(android.R.id.background, "setBackgroundResource", background)
    }

    fun colour(views: RemoteViews, texts: List<Int>, images: List<Int> = emptyList()) {
        if (!dark) return
        for (id in texts) views.setTextColor(id, DARK)
        for (id in images) views.setInt(id, "setColorFilter", DARK)
    }

    /** Only a light wallpaper asks for this, which is not known before Android 12. */
    fun colourBar(views: RemoteViews, id: Int) {
        if (!dark || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        views.setColorStateList(id, "setProgressTintList", ColorStateList.valueOf(DARK))
        views.setColorStateList(id, "setProgressBackgroundTintList", ColorStateList.valueOf(DARK and 0xFFFFFF or (0x40 shl 24)))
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

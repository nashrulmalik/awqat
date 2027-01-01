package com.nashrulmalik.awqat.data

import android.content.Context
import androidx.core.content.edit

/** How one widget looks: like the settings say, until the user edits that widget. */
data class WidgetOptions(
    val style: WidgetStyle,
    val sunrise: Boolean,
    val dhuha: Boolean,
    /** Whether it tells the place and date, if it has room for them at all. */
    val place: Boolean = true,
    val countdown: Boolean = true,
    val theme: WidgetTheme = WidgetTheme.AUTO,
    /** Only without a background. */
    val outline: Boolean = true,
) {
    constructor(settings: Settings) : this(settings.widgetStyle, settings.widgetSunrise, settings.widgetDhuha, theme = settings.widgetTheme, outline = settings.widgetOutline)
}

/** The options of the edited widgets, by the number that Android gave them on this phone. */
class WidgetOptionsStore(context: Context) {
    private val prefs = context.preferences("widgets")

    /** Null for a widget that follows the settings. */
    operator fun get(id: Int): WidgetOptions? {
        val style = prefs.getString("style_$id", null) ?: return null
        return WidgetOptions(
            WidgetStyle.entries.firstOrNull { it.name == style } ?: return null,
            prefs.getBoolean("sunrise_$id", false), prefs.getBoolean("dhuha_$id", false),
            prefs.getBoolean("place_$id", true), prefs.getBoolean("countdown_$id", true),
            prefs.getString("theme_$id", null).let { name -> WidgetTheme.entries.firstOrNull { it.name == name } } ?: WidgetTheme.AUTO,
            prefs.getBoolean("outline_$id", true),
        )
    }

    operator fun set(id: Int, options: WidgetOptions?) = prefs.edit {
        if (options == null) {
            for (key in listOf("style", "sunrise", "dhuha", "place", "countdown", "theme", "outline")) remove("${key}_$id")
        } else {
            putString("style_$id", options.style.name)
            putBoolean("sunrise_$id", options.sunrise)
            putBoolean("dhuha_$id", options.dhuha)
            putBoolean("place_$id", options.place)
            putBoolean("countdown_$id", options.countdown)
            putString("theme_$id", options.theme.name)
            putBoolean("outline_$id", options.outline)
        }
    }
}

package com.nashrulmalik.awqat.widget

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.ColorRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.WidgetStyle
import com.nashrulmalik.awqat.data.WidgetTheme
import com.nashrulmalik.awqat.nightMode
import com.nashrulmalik.awqat.ui.Sky
import com.nashrulmalik.awqat.ui.plainColors
import com.nashrulmalik.awqat.ui.scheme
import java.time.Instant

/** What a widget consists of, in its usual colour and in the one that the [app] has for the same. */
internal enum class Part(@param:ColorRes val usual: Int, val app: (ColorScheme) -> Color?) {
    BOX(R.color.widget_background, ColorScheme::surfaceContainer),

    /** The last line of the card, and the place and date on it. */
    LOWER(R.color.card_lower, ColorScheme::primaryContainer),
    INFO(R.color.widget_name, ColorScheme::onSurface),
    NEXT(R.color.widget_next, ColorScheme::primary),
    ON_NEXT(R.color.widget_on_next, ColorScheme::onPrimary),
    NAME(R.color.widget_name, ColorScheme::onSurfaceVariant),
    TIME(R.color.widget_time, ColorScheme::onSurface),

    /** As yellow as everywhere else. */
    SUN(R.color.widget_sun, { null }),
}

/** The colours on a phone that is light and on one that is dark. They are the same unless the widget follows the phone. */
internal class WidgetColors(val day: Map<Part, Int>, val night: Map<Part, Int>) {
    companion object {
        /** Null if the layouts have the right colours already, and change them with the phone by themselves. */
        fun of(context: Context, now: Instant, options: WidgetOptions): WidgetColors? {
            val app = options.style == WidgetStyle.APP
            if (options.style == WidgetStyle.CLEAR || !app && options.theme == WidgetTheme.AUTO) return null
            val settings = SettingsStore.get(context).flow.value
            val sky = if (settings.sky) Sky.at(now, settings.schedule) else null
            fun colors(dark: Boolean): Map<Part, Int> {
                val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                // Only what is set here differs from the phone's own configuration.
                val there = context.createConfigurationContext(Configuration().apply { uiMode = night })
                val scheme = if (app) plainColors(context, dark).let { sky?.scheme(it, dark) ?: it } else null
                return Part.entries.associateWith { part -> scheme?.let(part.app)?.toArgb() ?: there.getColor(part.usual) }
            }
            val mode = when (options.theme) {
                WidgetTheme.AUTO -> settings.nightMode(now)
                WidgetTheme.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                WidgetTheme.DARK -> AppCompatDelegate.MODE_NIGHT_YES
            }
            return when (mode) {
                AppCompatDelegate.MODE_NIGHT_NO -> colors(false).let { WidgetColors(it, it) }
                AppCompatDelegate.MODE_NIGHT_YES -> colors(true).let { WidgetColors(it, it) }
                else -> WidgetColors(colors(false), colors(true))
            }
        }
    }
}

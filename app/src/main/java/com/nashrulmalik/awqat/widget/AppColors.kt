package com.nashrulmalik.awqat.widget

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.nightMode
import com.nashrulmalik.awqat.ui.Sky
import com.nashrulmalik.awqat.ui.plainColors
import com.nashrulmalik.awqat.ui.scheme
import java.time.Instant

/** What a widget consists of, in the colours that the app has for the same. [LOWER] is the line below the card's times. */
internal enum class Part(val color: (ColorScheme) -> Color) {
    BOX(ColorScheme::surfaceContainer), LOWER(ColorScheme::primaryContainer), NEXT(ColorScheme::primary), ON_NEXT(ColorScheme::onPrimary),
    NAME(ColorScheme::onSurfaceVariant), TIME(ColorScheme::onSurface),
}

/** The app's colours on a phone that is light and on one that is dark. They differ only if the app follows the phone. */
internal class AppColors(val day: ColorScheme, val night: ColorScheme) {
    companion object {
        fun at(context: Context, now: Instant): AppColors {
            val settings = SettingsStore.get(context).flow.value
            val sky = if (settings.sky) Sky.at(now, settings.schedule) else null
            fun colors(dark: Boolean) = plainColors(context, dark).let { sky?.scheme(it, dark) ?: it }
            return when (settings.nightMode(now)) {
                AppCompatDelegate.MODE_NIGHT_NO -> colors(false).let { AppColors(it, it) }
                AppCompatDelegate.MODE_NIGHT_YES -> colors(true).let { AppColors(it, it) }
                else -> AppColors(colors(false), colors(true))
            }
        }
    }
}

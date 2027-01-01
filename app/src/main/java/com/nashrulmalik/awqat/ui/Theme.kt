@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nashrulmalik.awqat.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.nashrulmalik.awqat.R

// Used below Android 12, where there are no wallpaper colours.
private val light = lightColorScheme(
    primary = Color(0xFF006B5B), onPrimary = Color.White,
    primaryContainer = Color(0xFF9FF2DF), onPrimaryContainer = Color(0xFF00201A),
    secondary = Color(0xFF4A635C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDE9DF), onSecondaryContainer = Color(0xFF07201A),
    tertiary = Color(0xFF7D5700), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDEA9), onTertiaryContainer = Color(0xFF271900),
    background = Color(0xFFF5FBF7), onBackground = Color(0xFF171D1A),
    surface = Color(0xFFF5FBF7), onSurface = Color(0xFF171D1A),
    surfaceVariant = Color(0xFFDBE5E0), onSurfaceVariant = Color(0xFF3F4945),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFEFF5F1),
    surfaceContainer = Color(0xFFE9EFEB), surfaceContainerHigh = Color(0xFFE3EAE5),
    surfaceContainerHighest = Color(0xFFDEE4E0),
    outline = Color(0xFF6F7975), outlineVariant = Color(0xFFBFC9C4),
)
private val dark = darkColorScheme(
    primary = Color(0xFF83D5C4), onPrimary = Color(0xFF00382F),
    primaryContainer = Color(0xFF005144), onPrimaryContainer = Color(0xFF9FF2DF),
    secondary = Color(0xFFB1CCC3), onSecondary = Color(0xFF1D352F),
    secondaryContainer = Color(0xFF334B45), onSecondaryContainer = Color(0xFFCDE9DF),
    tertiary = Color(0xFFF3BE5C), onTertiary = Color(0xFF422C00),
    tertiaryContainer = Color(0xFF5F4100), onTertiaryContainer = Color(0xFFFFDEA9),
    background = Color(0xFF0F1512), onBackground = Color(0xFFDEE4E0),
    surface = Color(0xFF0F1512), onSurface = Color(0xFFDEE4E0),
    surfaceVariant = Color(0xFF3F4945), onSurfaceVariant = Color(0xFFBFC9C4),
    surfaceContainerLowest = Color(0xFF0A0F0D), surfaceContainerLow = Color(0xFF171D1A),
    surfaceContainer = Color(0xFF1B211E), surfaceContainerHigh = Color(0xFF252B29),
    surfaceContainerHighest = Color(0xFF303633),
    outline = Color(0xFF89938F), outlineVariant = Color(0xFF3F4945),
)

private val googleSans = FontFamily(
    Font(R.font.google_sans_regular, FontWeight.Normal),
    Font(R.font.google_sans_medium, FontWeight.Medium),
    Font(R.font.google_sans_semibold, FontWeight.SemiBold),
)

/** Languages whose script is not in the font files, and Urdu, which the system writes in Nastaliq. */
private val systemFontOnly = setOf("bn", "hi", "ja", "ko", "ur", "zh")

/** Google Sans, with a bolder clock (the display styles). */
internal fun typographyFor(language: String): Typography {
    val base = Typography()
    val family = if (language in systemFontOnly) FontFamily.SansSerif else googleSans
    fun TextStyle.google() = copy(fontFamily = family)
    fun TextStyle.clock() = copy(fontFamily = family, fontWeight = FontWeight.SemiBold)
    return base.copy(
        displayLarge = base.displayLarge.clock(),
        displayMedium = base.displayMedium.clock(),
        displaySmall = base.displaySmall.clock(),
        headlineLarge = base.headlineLarge.google(),
        headlineMedium = base.headlineMedium.google(),
        headlineSmall = base.headlineSmall.google(),
        displayLargeEmphasized = base.displayLargeEmphasized.clock(),
        displayMediumEmphasized = base.displayMediumEmphasized.clock(),
        displaySmallEmphasized = base.displaySmallEmphasized.clock(),
        headlineLargeEmphasized = base.headlineLargeEmphasized.google(),
        headlineMediumEmphasized = base.headlineMediumEmphasized.google(),
        headlineSmallEmphasized = base.headlineSmallEmphasized.google(),
        titleLarge = base.titleLarge.google(),
        titleMedium = base.titleMedium.google(),
        titleSmall = base.titleSmall.google(),
        bodyLarge = base.bodyLarge.google(),
        bodyMedium = base.bodyMedium.google(),
        bodySmall = base.bodySmall.google(),
        labelLarge = base.labelLarge.google(),
        labelMedium = base.labelMedium.google(),
        labelSmall = base.labelSmall.google(),
        titleLargeEmphasized = base.titleLargeEmphasized.google(),
        titleMediumEmphasized = base.titleMediumEmphasized.google(),
        titleSmallEmphasized = base.titleSmallEmphasized.google(),
        bodyLargeEmphasized = base.bodyLargeEmphasized.google(),
        bodyMediumEmphasized = base.bodyMediumEmphasized.google(),
        bodySmallEmphasized = base.bodySmallEmphasized.google(),
        labelLargeEmphasized = base.labelLargeEmphasized.google(),
        labelMediumEmphasized = base.labelMediumEmphasized.google(),
        labelSmallEmphasized = base.labelSmallEmphasized.google(),
    )
}

/** Digits of one width, so that times below each other line up. */
internal val TextStyle.evenDigits get() = copy(fontFeatureSettings = "tnum")

/** Segmented rows that stand out from the plain page background. */
@Composable
fun rowColors() = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)

/** The phone's own colours, or ours before Android 12. */
internal fun plainColors(context: Context, isDark: Boolean) = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    isDark -> dark
    else -> light
}

@Composable
fun AwqatTheme(content: @Composable () -> Unit) {
    val isDark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = plainColors(context, isDark)
    val language = LocalConfiguration.current.locales[0].language
    val typography = remember(language) { typographyFor(language) }
    MaterialExpressiveTheme(colors, MotionScheme.expressive(), typography = typography, content = content)
}

/** The colours of [sky] in place of the phone's, if there is one. */
@Composable
fun SkyTheme(sky: Sky?, content: @Composable () -> Unit) {
    val plain = MaterialTheme.colorScheme
    val dark = isSystemInDarkTheme()
    val colors = remember(sky, plain, dark) { sky?.scheme(plain, dark) ?: plain }
    MaterialExpressiveTheme(colors, MaterialTheme.motionScheme, typography = MaterialTheme.typography, content = content)
}

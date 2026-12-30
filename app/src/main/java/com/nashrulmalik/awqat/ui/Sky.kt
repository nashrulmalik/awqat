package com.nashrulmalik.awqat.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.LayoutDirection
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.Schedule
import java.time.Instant
import kotlin.math.PI
import kotlin.math.sin

/** How the sky looks from each of these times on. The night lasts until Fajr. */
enum class Sky(private val from: Prayer) {
    FAJR(Prayer.FAJR), DAY(Prayer.SUNRISE), ASR(Prayer.ASR), MAGHRIB(Prayer.MAGHRIB), NIGHT(Prayer.ISHA);

    companion object {
        /** Isha can be after midnight, so yesterday counts too. */
        fun at(now: Instant, schedule: Schedule): Sky {
            val today = schedule.today(now)
            return listOf(today, today.minusDays(1)).map(schedule::day)
                .flatMap { day -> entries.map { it to day.instant(it.from) } }
                .filter { (_, start) -> start <= now }.maxBy { (_, start) -> start }.first
        }
    }
}

/** The colours of a sky from top to bottom, and of what stands before it. [page] fades into the page's own background. */
class SkyColors(val card: List<Color>, val content: Color, val ink: Color, val light: Color, val page: List<Color>)

private val NAVY = Color(0xFF1B2B50)

fun Sky.colors(dark: Boolean): SkyColors {
    fun colors(card: List<Long>, content: Color, ink: Long, light: Long, page: List<Long>) =
        SkyColors(card.map(::Color), content, Color(ink), Color(light), page.map(::Color))
    return when (this) {
        Sky.FAJR -> colors(
            listOf(0xFF26356B, 0xFF6F5A94, 0xFFA3604F), Color.White, 0xFF1D2447, 0xFFFFF3D6,
            if (dark) listOf(0xFF262A55, 0xFF33273F) else listOf(0xFFD8D6F5, 0xFFF6E1E4),
        )
        Sky.DAY -> if (dark) {
            colors(listOf(0xFF16406B, 0xFF245A8C, 0xFF3D749F), Color.White, 0xFF0D2A47, 0xFFFFD54F, listOf(0xFF12304D, 0xFF17283A))
        } else {
            colors(listOf(0xFF8CC4FF, 0xFFC4E2FF, 0xFFEAF5FF), NAVY, 0xFF4D7399, 0xFFFFD54F, listOf(0xFFCBE3FF, 0xFFE6F1FF))
        }
        Sky.ASR -> if (dark) {
            colors(listOf(0xFF3A4A78, 0xFF855A5C, 0xFF9C6038), Color.White, 0xFF2B2740, 0xFFFFB74D, listOf(0xFF26304F, 0xFF3A2A22))
        } else {
            colors(listOf(0xFFB9D4FF, 0xFFFFE3C2, 0xFFFFCF9F), NAVY, 0xFF7D6F9C, 0xFFFFB74D, listOf(0xFFCFE3FF, 0xFFFDE9D8))
        }
        Sky.MAGHRIB -> colors(
            listOf(0xFF4A4A8C, 0xFFA34D69, 0xFFB5573A), Color.White, 0xFF35264F, 0xFFFFB057,
            if (dark) listOf(0xFF33305C, 0xFF452A2C) else listOf(0xFFDAD6F3, 0xFFFFDDD0),
        )
        Sky.NIGHT -> colors(
            listOf(0xFF0C1433, 0xFF1F2C5C, 0xFF3A4A80), Color.White, 0xFF070C22, 0xFFFFE9B0,
            if (dark) listOf(0xFF10173A, 0xFF161B33) else listOf(0xFFCDD4EE, 0xFFE4E7F7),
        )
    }
}

/** [plain] with rows, buttons and the navigation in the colours of the sky. The background stays, since the sky fades into it. */
fun Sky.scheme(plain: ColorScheme, dark: Boolean): ColorScheme {
    fun scheme(accent: Long, onAccent: Long, row: Long, strong: Long) = plain.copy(
        primary = Color(accent), onPrimary = Color(onAccent), secondary = Color(accent), onSecondary = Color(onAccent),
        primaryContainer = Color(strong), onPrimaryContainer = plain.onSurface,
        secondaryContainer = Color(strong), onSecondaryContainer = plain.onSurface,
        // Notices and the pin are as yellow as the sun, which suits every sky.
        tertiary = Color(if (dark) 0xFFE8C650 else 0xFF765A00), onTertiary = Color(if (dark) 0xFF3A2D00 else 0xFFFFFFFF),
        tertiaryContainer = Color(if (dark) 0xFF4F4010 else 0xFFFFF0B8), onTertiaryContainer = Color(if (dark) 0xFFF8E7B0 else 0xFF3A2D00),
        surfaceContainerLow = Color(row), surfaceContainer = Color(row), surfaceContainerHigh = Color(row),
        surfaceContainerHighest = lerp(Color(row), Color(strong), 0.4f),
    )
    return if (dark) when (this) {
        Sky.FAJR -> scheme(0xFFCDBDFF, 0xFF1B172B, 0xFF2C2645, 0xFF4B3F78)
        Sky.DAY -> scheme(0xFF9CCAFF, 0xFF0E2133, 0xFF17324A, 0xFF1F4F7A)
        Sky.ASR -> scheme(0xFFFFB87C, 0xFF241A12, 0xFF3D2C20, 0xFF6B4522)
        Sky.MAGHRIB -> scheme(0xFFFFB4A3, 0xFF2A1712, 0xFF402823, 0xFF743D31)
        Sky.NIGHT -> scheme(0xFFB7C4FF, 0xFF11162C, 0xFF1D2547, 0xFF36437F)
    } else when (this) {
        Sky.FAJR -> scheme(0xFF5B4B93, 0xFFFFFFFF, 0xFFE9E2F8, 0xFFCFC0F0)
        Sky.DAY -> scheme(0xFF1F5FA8, 0xFFFFFFFF, 0xFFDCEBFC, 0xFFAFD3FA)
        Sky.ASR -> scheme(0xFF8F4C18, 0xFFFFFFFF, 0xFFFBE8D6, 0xFFF6CB9F)
        Sky.MAGHRIB -> scheme(0xFF9E4034, 0xFFFFFFFF, 0xFFFBE1DA, 0xFFF6BBAA)
        Sky.NIGHT -> scheme(0xFF35468A, 0xFFFFFFFF, 0xFFDFE4F6, 0xFFBAC6EE)
    }
}

@Composable
fun Sky.colors() = colors(isSystemInDarkTheme())

/** Behind the upper half of the window. */
fun Modifier.skyPage(colors: SkyColors, background: Color) = drawBehind {
    drawRect(Brush.verticalGradient(0f to colors.page[0], 0.22f to colors.page[1], 0.5f to background))
}

/** How high the sun is, from 0 on the horizon to 1 in the middle of the day. */
fun sunHeight(now: Instant, schedule: Schedule): Float {
    val day = schedule.day(schedule.today(now))
    val (rise, set) = listOf(Prayer.SUNRISE, Prayer.MAGHRIB).map { day.instant(it).epochSecond.toDouble() }
    return sin(PI * ((now.epochSecond - rise) / (set - rise)).coerceIn(0.0, 1.0)).toFloat()
}

/** The size at which the picture was drawn. It keeps to the end of the card, since the text is at the start. */
private const val HEIGHT = 462f
private const val BODY = 150f
private const val MOSQUE = 235f

private val STARS = listOf(
    500 to 60, 560 to 190, 610 to 30, 640 to 235, 330 to 40, 370 to 120, 300 to 200, 250 to 70, 210 to 150, 180 to 30,
    120 to 210, 90 to 60, 50 to 130, 40 to 25, 680 to 110, 720 to 40, 350 to 255, 270 to 265,
)

/** The sun or the moon above a mosque. [sun] is what [sunHeight] tells. */
fun Modifier.skyCard(sky: Sky, colors: SkyColors, sun: Float) = drawBehind {
    drawRect(Brush.verticalGradient(colors.card))
    val unit = size.height / HEIGHT
    val fromEnd = { x: Float -> if (layoutDirection == LayoutDirection.Rtl) x * unit else size.width - x * unit }
    when (sky) {
        Sky.FAJR, Sky.NIGHT -> {
            for ((i, star) in STARS.withIndex()) {
                drawCircle(Color.White, (1.8f + i % 3 * 0.8f) * unit, Offset(fromEnd(star.first.toFloat()), star.second * unit), alpha = 0.8f)
            }
            crescent(Offset(fromEnd(BODY), 105 * unit), 50 * unit, colors.light)
        }
        // Setting behind the dome.
        Sky.MAGHRIB -> {
            val at = Offset(fromEnd(MOSQUE), 305 * unit)
            drawCircle(colors.light, 135 * unit, at, alpha = 0.25f)
            drawCircle(colors.light, 92 * unit, at)
        }
        else -> {
            val at = Offset(fromEnd(BODY), (330 - 225 * sun) * unit)
            drawCircle(Color.White, 82 * unit, at, alpha = 0.28f)
            drawCircle(colors.light, 50 * unit, at)
        }
    }
    val hill = Path().apply {
        moveTo(0f, size.height)
        lineTo(0f, 440 * unit)
        quadraticTo(size.width * 0.3f, 400 * unit, size.width * 0.6f, 440 * unit)
        quadraticTo(size.width * 0.8f, 450 * unit, size.width, 425 * unit)
        lineTo(size.width, size.height)
        close()
    }
    drawPath(hill, colors.ink, alpha = 0.3f)
    translate(fromEnd(MOSQUE), size.height) { scale(unit * 0.72f, Offset.Zero) { drawPath(mosque, colors.ink, alpha = if (sky == Sky.MAGHRIB) 0.9f else 0.55f) } }
}

private fun DrawScope.crescent(center: Offset, radius: Float, color: Color) {
    fun disc(at: Offset, r: Float) = Path().apply { addOval(Rect(at, r)) }
    val moon = Path.combine(PathOperation.Difference, disc(center, radius), disc(center + Offset(radius * 0.46f, -radius * 0.3f), radius * 0.88f))
    drawPath(moon, color)
}

/** Centred on the ground, 550 wide. One outline, so that its parts do not darken each other. */
private val mosque: Path by lazy {
    fun box(x: Float, y: Float, w: Float, h: Float, round: Float = 0f) = Path().apply {
        addRoundRect(RoundRect(Rect(Offset(x, y), Size(w, h)), CornerRadius(round)))
    }
    fun dome(x: Float, base: Float, w: Float, h: Float) = listOf(
        Path().apply {
            moveTo(x - w / 2, base)
            cubicTo(x - w * 0.72f, base - h * 0.5f, x - w * 0.12f, base - h * 0.72f, x, base - h)
            cubicTo(x + w * 0.12f, base - h * 0.72f, x + w * 0.72f, base - h * 0.5f, x + w / 2, base)
            close()
        },
        box(x - 2.5f, base - h - 26, 5f, 32f),
        Path().apply { addOval(Rect(Offset(x, base - h - 28), 6f)) },
    )
    fun minaret(x: Float) = listOf(box(x - 11, -220f, 22f, 230f), box(x - 19, -160f, 38f, 9f, 3f), box(x - 19, -221f, 38f, 9f, 3f)) +
        dome(x, -220f, 24f, 37f)
    val parts = listOf(box(-150f, -90f, 300f, 100f), box(-250f, -55f, 500f, 65f)) +
        dome(0f, -88f, 170f, 140f) + dome(-170f, -54f, 80f, 62f) + dome(170f, -54f, 80f, 62f) + minaret(-275f) + minaret(275f)
    parts.reduce { whole, part -> Path.combine(PathOperation.Union, whole, part) }
}

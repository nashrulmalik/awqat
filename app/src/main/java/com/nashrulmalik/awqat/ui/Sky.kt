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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.LayoutDirection
import com.nashrulmalik.awqat.R
import com.nashrulmalik.awqat.core.Prayer
import com.nashrulmalik.awqat.core.PrayerDay
import com.nashrulmalik.awqat.core.Schedule
import com.nashrulmalik.awqat.silence.nameRes
import java.time.Duration
import java.time.Instant
import kotlin.math.PI
import kotlin.math.sin

/** How the sky looks from each of these times on. The night lasts until Fajr. In the last [fade] minutes it nears the next one. */
enum class Sky(internal val from: Prayer, private val fade: Long = 0) {
    FAJR(Prayer.FAJR, 60), MORNING(Prayer.SUNRISE), DAY(Prayer.DHUHR), ASR(Prayer.ASR, 120), MAGHRIB(Prayer.MAGHRIB, 60), NIGHT(Prayer.ISHA);

    companion object {
        /** The sky and the day on which it began. Isha can be after midnight, so yesterday counts too. */
        private fun begun(now: Instant, schedule: Schedule): Pair<Sky, PrayerDay> {
            val today = schedule.today(now)
            return listOf(today, today.minusDays(1)).map(schedule::day)
                .flatMap { day -> entries.map { it to day } }
                .filter { (sky, day) -> day.instant(sky.from) <= now }.maxBy { (sky, day) -> day.instant(sky.from) }
        }

        fun at(now: Instant, schedule: Schedule): Sky = begun(now, schedule).first

        /** The prayer whose time it is, as a name. After sunrise that is Dhuha, once it has begun and if it is [dhuha] shown. */
        fun prayerNow(now: Instant, schedule: Schedule, dhuha: Boolean): Int? {
            val (sky, day) = begun(now, schedule)
            return when {
                sky == MORNING -> R.string.dhuha.takeIf { dhuha && day.dhuha?.let { it <= now } == true }
                schedule.isJumuah(sky.from, day.date) -> R.string.jumuah
                else -> sky.from.nameRes()
            }
        }

        /**
         * Whether the sun has only just risen, when no voluntary prayer is prayed (Muslim 831 and 832): until it is a spear's
         * length up, which is taken to be 15 minutes. Missed prayers are another matter, so the text must speak of voluntary ones.
         */
        fun isJustRisen(now: Instant, schedule: Schedule): Boolean {
            val (sky, day) = begun(now, schedule)
            return sky == MORNING && now < day.instant(Prayer.SUNRISE).plusSeconds(15 * 60)
        }

        /** From 0 to 1, how near the next sky is. In steps, since nobody sees the difference of a second. */
        fun late(now: Instant, schedule: Schedule): Float {
            val (sky, day) = begun(now, schedule)
            if (sky.fade == 0L) return 0f
            val end = day.instant(entries[sky.ordinal + 1].from)
            val span = minOf(sky.fade, Duration.between(day.instant(sky.from), end).toMinutes()).coerceAtLeast(1)
            return (1 - Duration.between(now, end).toMinutes().toFloat() / span).coerceIn(0f, 1f)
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
        Sky.MORNING -> if (dark) {
            colors(listOf(0xFF0F4F5F, 0xFF2D6F70, 0xFF6B6C3E), Color.White, 0xFF0B2F33, 0xFFFFCF57, listOf(0xFF103A44, 0xFF2A3322))
        } else {
            colors(listOf(0xFF8FD8E6, 0xFFDDF3E2, 0xFFFFEFB8), NAVY, 0xFF4B8580, 0xFFFFC53D, listOf(0xFFCDEEF2, 0xFFFBF6DD))
        }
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

/** What [colors] turn into towards the end. The text keeps its colour, so it can be read all the way. */
private fun Sky.lateColors(dark: Boolean): SkyColors? {
    fun colors(card: List<Long>, content: Color, ink: Long, light: Long, page: List<Long>) =
        SkyColors(card.map(::Color), content, Color(ink), Color(light), page.map(::Color))
    return when (this) {
        Sky.FAJR -> colors(
            listOf(0xFF3D5FA0, 0xFFA0607F, 0xFFB65A31), Color.White, 0xFF2B2A55, 0xFFFFF3D6,
            if (dark) listOf(0xFF2A3A63, 0xFF442F33) else listOf(0xFFD3E0FA, 0xFFFFE6D3),
        )
        Sky.ASR -> if (dark) {
            colors(listOf(0xFF3E3C7A, 0xFF9A5260, 0xFFB35B33), Color.White, 0xFF2B2040, 0xFFFF9A4D, listOf(0xFF2C2C55, 0xFF452B22))
        } else {
            colors(listOf(0xFFA9AFE8, 0xFFFFBE93, 0xFFFF9C66), NAVY, 0xFF6B558C, 0xFFFF8A3D, listOf(0xFFD9D9F9, 0xFFFFE7D8))
        }
        Sky.MAGHRIB -> colors(
            listOf(0xFF171D49, 0xFF4B3168, 0xFF7C4560), Color.White, 0xFF150F2C, 0xFFFF9B57,
            if (dark) listOf(0xFF1A1C42, 0xFF2C2036) else listOf(0xFFDCDCF4, 0xFFF1E1EB),
        )
        else -> null
    }
}

/** [late] is what [Sky.late] tells. */
fun Sky.colors(dark: Boolean, late: Float): SkyColors {
    val from = colors(dark)
    val to = lateColors(dark) ?: return from
    fun mix(a: List<Color>, b: List<Color>) = a.zip(b) { x, y -> lerp(x, y, late) }
    return SkyColors(mix(from.card, to.card), from.content, lerp(from.ink, to.ink, late), lerp(from.light, to.light, late), mix(from.page, to.page))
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
        Sky.MORNING -> scheme(0xFF8FD6CC, 0xFF0E2624, 0xFF17383A, 0xFF1F5B59)
        Sky.DAY -> scheme(0xFF9CCAFF, 0xFF0E2133, 0xFF17324A, 0xFF1F4F7A)
        Sky.ASR -> scheme(0xFFFFB87C, 0xFF241A12, 0xFF3D2C20, 0xFF6B4522)
        Sky.MAGHRIB -> scheme(0xFFFFB4A3, 0xFF2A1712, 0xFF402823, 0xFF743D31)
        Sky.NIGHT -> scheme(0xFFB7C4FF, 0xFF11162C, 0xFF1D2547, 0xFF36437F)
    } else when (this) {
        Sky.FAJR -> scheme(0xFF5B4B93, 0xFFFFFFFF, 0xFFE9E2F8, 0xFFCFC0F0)
        Sky.MORNING -> scheme(0xFF17676A, 0xFFFFFFFF, 0xFFDDF2EE, 0xFFA8DDD6)
        Sky.DAY -> scheme(0xFF1F5FA8, 0xFFFFFFFF, 0xFFDCEBFC, 0xFFAFD3FA)
        Sky.ASR -> scheme(0xFF8F4C18, 0xFFFFFFFF, 0xFFFBE8D6, 0xFFF6CB9F)
        Sky.MAGHRIB -> scheme(0xFF9E4034, 0xFFFFFFFF, 0xFFFBE1DA, 0xFFF6BBAA)
        Sky.NIGHT -> scheme(0xFF35468A, 0xFFFFFFFF, 0xFFDFE4F6, 0xFFBAC6EE)
    }
}

@Composable
fun Sky.colors(late: Float) = colors(isSystemInDarkTheme(), late)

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
private const val WIDTH = 930f
private const val BODY = 118f
private const val MOSQUE = 180f

private val STARS = listOf(
    500 to 60, 560 to 190, 610 to 30, 640 to 235, 330 to 40, 370 to 120, 300 to 200, 250 to 70, 210 to 150, 180 to 30,
    120 to 210, 90 to 60, 50 to 130, 40 to 25, 680 to 110, 720 to 40, 350 to 255, 270 to 265,
)

private val BIRDS = listOf(Triple(232, 70, 1f), Triple(276, 100, 0.75f), Triple(208, 122, 0.65f))
private val CLOUDS = listOf(Triple(82, 176, 1f), Triple(224, 64, 0.6f))

/** The sun or the moon above a mosque. [sun] is what [sunHeight] tells and [late] what [Sky.late] does. */
fun Modifier.skyCard(sky: Sky, colors: SkyColors, sun: Float, late: Float) = drawBehind {
    drawRect(Brush.verticalGradient(colors.card))
    val unit = size.height / HEIGHT
    // A card with a line more does not get a larger mosque, which would reach the text.
    val ground = minOf(unit, size.width / WIDTH)
    val fromEnd = { x: Float -> if (layoutDirection == LayoutDirection.Rtl) x * unit else size.width - x * unit }
    val mosqueAt = if (layoutDirection == LayoutDirection.Rtl) MOSQUE * ground else size.width - MOSQUE * ground
    when (sky) {
        Sky.FAJR, Sky.NIGHT -> {
            // The sun is about to rise.
            val shine = if (sky == Sky.FAJR) 1 - late else 1f
            for ((i, star) in STARS.withIndex()) {
                drawCircle(Color.White, (1.8f + i % 3 * 0.8f) * unit, Offset(fromEnd(star.first.toFloat()), star.second * unit), alpha = 0.8f * shine)
            }
            crescent(Offset(fromEnd(BODY), 82 * unit), 43 * unit, colors.light.copy(alpha = 0.35f + 0.65f * shine))
        }
        // Setting behind the dome.
        Sky.MAGHRIB -> {
            val at = Offset(mosqueAt, size.height - (157 - 250 * late) * ground)
            drawCircle(colors.light, 135 * ground, at, alpha = 0.25f)
            drawCircle(colors.light, 92 * ground, at)
        }
        else -> {
            val at = Offset(fromEnd(BODY), (330 - 225 * sun) * unit)
            drawCircle(Color.White, 76 * unit, at, alpha = 0.28f)
            drawCircle(colors.light, 50 * unit, at)
            val dark = colors.content == Color.White
            if (sky == Sky.MORNING && sun > 0.1f) { // no birds yet while a longer text stands there
                for ((x, y, size) in BIRDS) translate(fromEnd(x.toFloat()), y * unit) {
                    scale(unit * size, Offset.Zero) { drawPath(bird, colors.content, alpha = 0.6f, style = Stroke(5f, cap = StrokeCap.Round)) }
                }
            }
            if (sky == Sky.DAY) {
                for ((x, y, size) in CLOUDS) translate(fromEnd(x.toFloat()), y * unit) {
                    scale(unit * size, Offset.Zero) { drawPath(cloud, Color.White, alpha = if (dark) 0.35f else 0.92f) }
                }
            }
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
    translate(mosqueAt, size.height) { scale(ground * 0.58f, Offset.Zero) { drawPath(mosque, colors.ink, alpha = if (sky == Sky.MAGHRIB) 0.9f else 0.55f) } }
}

private fun DrawScope.crescent(center: Offset, radius: Float, color: Color) {
    fun disc(at: Offset, r: Float) = Path().apply { addOval(Rect(at, r)) }
    val moon = Path.combine(PathOperation.Difference, disc(center, radius), disc(center + Offset(radius * 0.46f, -radius * 0.3f), radius * 0.88f))
    drawPath(moon, color)
}

/** Two wings, 40 wide. */
private val bird: Path by lazy {
    Path().apply {
        moveTo(-20f, -5f)
        quadraticTo(-9f, -14f, 0f, 2f)
        quadraticTo(9f, -14f, 20f, -5f)
    }
}

/** 130 wide, on its flat underside. */
private val cloud: Path by lazy {
    val parts = listOf(Rect(Offset(-38f, -20f), 20f), Rect(Offset(-6f, -34f), 32f), Rect(Offset(34f, -24f), 24f)).map { Path().apply { addOval(it) } } +
        Path().apply { addRoundRect(RoundRect(Rect(-65f, -34f, 65f, 0f), CornerRadius(17f))) }
    parts.reduce { whole, part -> Path.combine(PathOperation.Union, whole, part) }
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

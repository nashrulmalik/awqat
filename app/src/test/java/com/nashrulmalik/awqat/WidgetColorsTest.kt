package com.nashrulmalik.awqat

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.nashrulmalik.awqat.data.Places
import com.nashrulmalik.awqat.data.Settings
import com.nashrulmalik.awqat.data.SettingsStore
import com.nashrulmalik.awqat.data.ThemeChoice
import com.nashrulmalik.awqat.data.WidgetOptions
import com.nashrulmalik.awqat.data.WidgetStyle
import com.nashrulmalik.awqat.data.WidgetTheme
import com.nashrulmalik.awqat.ui.Sky
import com.nashrulmalik.awqat.ui.plainColors
import com.nashrulmalik.awqat.ui.scheme
import com.nashrulmalik.awqat.widget.Part
import com.nashrulmalik.awqat.widget.WidgetColors
import com.nashrulmalik.awqat.widget.WidgetKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate

/** Widgets that are to look like the app. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "in-w392dp-h800dp-xhdpi")
class WidgetColorsTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val density = context.resources.displayMetrics.density
    private val hours = mapOf(Sky.FAJR to 4.5, Sky.MORNING to 9.0, Sky.DAY to 13.0, Sky.ASR to 16.0, Sky.MAGHRIB to 18.3, Sky.NIGHT to 21.0)

    private fun settings(theme: ThemeChoice, sky: Boolean = true) = SettingsStore.get(context).update {
        Settings(Places.all.first { p -> p.name == "Yogyakarta" }, placeIsGuess = false, theme = theme, sky = sky)
    }

    private fun at(hour: Double): Instant = LocalDate.of(2027, 1, 8).atStartOfDay(SettingsStore.get(context).flow.value.place.zone)
        .toInstant().plusSeconds((hour * 3600).toLong())

    private fun size(kind: WidgetKind) = when (kind) {
        WidgetKind.SUN -> SizeF(340f, 290f)
        WidgetKind.DIAL -> SizeF(340f, 190f)
        else -> SizeF(340f, 92f)
    }

    private fun lay(view: View, size: SizeF) {
        val (w, h) = listOf(size.width, size.height).map { (it * density).toInt() }
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, w, h)
    }

    private fun drawing(kind: WidgetKind, now: Instant, style: WidgetStyle, theme: WidgetTheme = WidgetTheme.AUTO) =
        kind.preview(context, now, size(kind), WidgetOptions(style, sunrise = false, dhuha = false, theme = theme))

    private fun picture(view: View) = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }

    private fun all(view: View): List<View> =
        listOf(view) + ((view as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())

    /** Everything in the box has one of the app's colours; a layout's own colour would be one that was forgotten. */
    private fun check(about: String, view: View, now: Instant, dark: Boolean, sky: Sky?) {
        val scheme = plainColors(context, dark).let { sky?.scheme(it, dark) ?: it }
        val parts = Part.entries.associateWith { it.app(scheme)?.toArgb() }
        for (v in all(view.findViewById(android.R.id.background))) {
            val name = "$about ${v.javaClass.simpleName} ${runCatching { context.resources.getResourceEntryName(v.id) }.getOrNull()}"
            if (v is TextView) assertTrue(name, v.currentTextColor in listOf(Part.NAME, Part.TIME, Part.NEXT, Part.ON_NEXT).map { parts[it] })
            if (v.background != null) assertTrue(name, v.backgroundTintList?.defaultColor in listOf(Part.BOX, Part.LOWER, Part.NEXT).map { parts[it] })
            if (v is ImageView) assertTrue(name, v.colorFilter != null)
        }
        view.findViewById<ProgressBar>(R.id.remaining)?.let { assertEquals(about, parts[Part.NEXT], it.progressTintList?.defaultColor) }
    }

    /** All skies beside each other, and the widgets below each other. */
    private fun sheet(name: String, dark: Boolean) {
        val gap = 16
        val width = (340 * density).toInt() + gap
        val heights = WidgetKind.entries.map { (size(it).height * density).toInt() + gap }
        val sheet = Bitmap.createBitmap(width * 6 + gap, heights.sum() + gap, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(0xFF5B7F95.toInt()) }
        for ((column, entry) in hours.entries.withIndex()) {
            val (sky, hour) = entry
            val now = at(hour)
            assertEquals(sky, Sky.at(now, SettingsStore.get(context).flow.value.schedule))
            for ((row, kind) in WidgetKind.entries.withIndex()) {
                val view = drawing(kind, now, WidgetStyle.APP).apply(context, FrameLayout(context)).also { lay(it, size(kind)) }
                check("$name $sky $kind", view, now, dark, sky)
                canvas.drawBitmap(picture(view), (gap + column * width).toFloat(), (gap + heights.take(row).sum()).toFloat(), null)
            }
        }
        File("build/screenshots/app_colors_$name.png").apply { parentFile!!.mkdirs() }.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun widgetsHaveTheColoursOfTheSky() {
        settings(ThemeChoice.SYSTEM)
        sheet("light", false)
    }

    @Test
    @Config(qualifiers = "in-w392dp-h800dp-night-xhdpi")
    fun widgetsHaveTheColoursOfTheSkyAtNight() {
        settings(ThemeChoice.SYSTEM)
        sheet("dark", true)
    }

    /** The phone is light, but the app is not. */
    @Test
    fun widgetsFollowTheThemeOfTheApp() {
        settings(ThemeChoice.DARK)
        sheet("forced", true)
        settings(ThemeChoice.SUN)
        for ((hour, dark) in listOf(9.0 to false, 13.0 to false, 18.3 to true, 21.0 to true, 4.5 to true)) {
            val now = at(hour)
            val sky = Sky.at(now, SettingsStore.get(context).flow.value.schedule)
            check("sun $hour", drawing(WidgetKind.CARD, now, WidgetStyle.APP).apply(context, FrameLayout(context)), now, dark, sky)
        }
    }

    @Test
    fun widgetsHaveThePhonesColoursWithoutASky() {
        settings(ThemeChoice.DARK, sky = false)
        for (kind in WidgetKind.entries) {
            check("plain $kind", drawing(kind, at(9.0), WidgetStyle.APP).apply(context, FrameLayout(context)), at(9.0), true, null)
        }
    }

    /** The launcher keeps its views, so nothing of the app's colours may stay when another style is chosen. */
    @Test
    fun anotherStyleLeavesNoColourBehind() {
        settings(ThemeChoice.DARK)
        val now = at(13.0)
        for (kind in WidgetKind.entries) for (style in listOf(WidgetStyle.SOLID, WidgetStyle.SEMI, WidgetStyle.CLEAR)) {
            val kept = drawing(kind, now, WidgetStyle.APP).apply(context, FrameLayout(context)).also { lay(it, size(kind)) }
            drawing(kind, now, style).reapply(context, kept)
            val fresh = drawing(kind, now, style).apply(context, FrameLayout(context))
            val (a, b) = listOf(kept, fresh).map { lay(it, size(kind)); picture(it) }
            assertTrue("$kind $style", a.sameAs(b))
            drawing(kind, now, WidgetStyle.APP).reapply(context, kept)
            lay(kept, size(kind))
            assertFalse("$kind $style", picture(kept).sameAs(b))
        }
    }

    @Test
    fun textCanBeReadInAllColours() {
        for (sky in Sky.entries + null) for (dark in listOf(false, true)) {
            val scheme = plainColors(context, dark).let { sky?.scheme(it, dark) ?: it }
            fun contrast(text: Part, box: Part) = ColorUtils.calculateContrast(text.app(scheme)!!.toArgb(), box.app(scheme)!!.toArgb())
            for ((text, box) in listOf(
                Part.NAME to Part.BOX, Part.TIME to Part.BOX, Part.NEXT to Part.BOX, Part.ON_NEXT to Part.NEXT, Part.TIME to Part.LOWER,
            )) assertTrue("$sky $dark $text on $box: ${contrast(text, box)}", contrast(text, box) >= 4.5)
            assertTrue("$sky $dark ring: ${contrast(Part.NEXT, Part.LOWER)}", contrast(Part.NEXT, Part.LOWER) >= 3)
        }
    }

    @Test
    @Config(sdk = [29])
    fun olderPhonesAreNotOfferedIt() {
        settings(ThemeChoice.DARK)
        assertFalse(WidgetStyle.APP in WidgetStyle.available)
        // From a newer phone's backup.
        for (kind in WidgetKind.entries) {
            val (app, solid) = listOf(WidgetStyle.APP, WidgetStyle.SOLID).map {
                drawing(kind, at(13.0), it).apply(context, FrameLayout(context)).let { v -> lay(v, size(kind)); picture(v) }
            }
            assertTrue("$kind", app.sameAs(solid))
        }
    }

    @Test
    fun onlyAnAppThatFollowsThePhoneHasTwoSets() {
        val options = WidgetOptions(WidgetStyle.APP, sunrise = false, dhuha = false)
        fun colors(options: WidgetOptions) = WidgetColors.of(context, at(9.0), options)
        settings(ThemeChoice.SYSTEM)
        colors(options)!!.run { assertFalse(day == night) }
        val light = colors(options.copy(theme = WidgetTheme.LIGHT))!!.run { assertEquals(day, night); day }
        settings(ThemeChoice.LIGHT)
        colors(options)!!.run { assertEquals(light, day); assertEquals(light, night) }
        // Left to the layouts, and to the wallpaper.
        assertNull(colors(options.copy(style = WidgetStyle.SOLID)))
        assertNull(colors(options.copy(style = WidgetStyle.CLEAR, theme = WidgetTheme.DARK)))
    }

    private fun shown(kind: WidgetKind, style: WidgetStyle, theme: WidgetTheme) =
        drawing(kind, at(11.3), style, theme).apply(context, FrameLayout(context)).let { lay(it, size(kind)); picture(it) }

    /** A widget that is always dark looks on a light phone as any widget does on a dark one, and the other way round. */
    @Test
    fun widgetsHaveAThemeOfTheirOwn() {
        settings(ThemeChoice.SYSTEM)
        val styles = listOf(WidgetStyle.SOLID, WidgetStyle.SEMI, WidgetStyle.APP)
        fun all(theme: WidgetTheme) = WidgetKind.entries.flatMap { kind -> styles.map { "$kind $it" to shown(kind, it, theme) } }.toMap()
        RuntimeEnvironment.setQualifiers("+notnight")
        val light = all(WidgetTheme.AUTO)
        val alwaysDark = all(WidgetTheme.DARK)
        RuntimeEnvironment.setQualifiers("+night")
        val dark = all(WidgetTheme.AUTO)
        val alwaysLight = all(WidgetTheme.LIGHT)
        for (name in light.keys) {
            assertFalse(name, light[name]!!.sameAs(dark[name]))
            // The lower line of the card lies on its own shape, where tinting may round a channel differently.
            assertTrue("$name dark", near(dark[name]!!, alwaysDark[name]!!))
            assertTrue("$name light", near(light[name]!!, alwaysLight[name]!!))
        }
        val gap = 16
        val rows = WidgetKind.entries
        val sheet = Bitmap.createBitmap(styles.size * (light.values.first().width + gap) + gap, rows.sumOf { light["$it SOLID"]!!.height + gap } + gap, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(0xFF5B7F95.toInt()) }
        for ((x, style) in styles.withIndex()) {
            var y = gap
            for (kind in rows) alwaysDark["$kind $style"]!!.let {
                canvas.drawBitmap(it, (gap + x * (it.width + gap)).toFloat(), y.toFloat(), null)
                y += it.height + gap
            }
        }
        File("build/screenshots/always_dark.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun near(a: Bitmap, b: Bitmap): Boolean {
        val (p, q) = listOf(a, b).map { IntArray(it.width * it.height).also { to -> it.getPixels(to, 0, it.width, 0, 0, it.width, it.height) } }
        return a.width == b.width && a.height == b.height &&
            p.indices.all { i -> (0..24 step 8).all { kotlin.math.abs((p[i] ushr it and 255) - (q[i] ushr it and 255)) <= 3 } }
    }
}

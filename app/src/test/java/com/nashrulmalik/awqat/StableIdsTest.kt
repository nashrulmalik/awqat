package com.nashrulmalik.awqat

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Widgets survive an update of the app only if what they use keeps its number: see build.gradle.kts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StableIdsTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val kept = File("stable-ids.txt").readLines().associate { line ->
        val (name, number) = line.split(" = ")
        name.substringAfter(':') to Integer.decode(number)
    }

    @Test
    fun numbersAreKept() {
        for ((name, number) in kept) {
            val (type, entry) = name.split('/')
            assertEquals(name, number, context.resources.getIdentifier(entry, type, context.packageName))
        }
    }

    /** If this fails, add the missing names with a number that is still free, and do not change the others. */
    @Test
    fun everythingThatWidgetsUseIsListed() {
        val layouts = File("src/main/res/layout").listFiles()!!
        val code = File("src/main/java/com/nashrulmalik/awqat/widget").listFiles()!!
        val used = layouts.map { "layout/${it.nameWithoutExtension}" } +
            layouts.flatMap { Regex("\"@\\+?((?:id|drawable|color|dimen)/\\w+)\"").findAll(it.readText()) }.map { it.groupValues[1] } +
            code.flatMap { Regex("(?<!android\\.)R\\.(id|drawable|color|dimen|layout)\\.(\\w+)").findAll(it.readText()) }
                .map { it.groupValues[1] + "/" + it.groupValues[2] }
        assertEquals(emptyList<String>(), used.distinct() - kept.keys)
    }
}

package com.nashrulmalik.awqat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** The app's window, which on a tablet or an unfolded phone may be only a part of the screen. */
@Composable
fun windowSize(): DpSize = LocalWindowInfo.current.containerDpSize

/** A tablet or an unfolded phone, with room for the navigation at the side. A phone on its side is too low for that. */
val DpSize.isLarge get() = width >= 600.dp && height >= 480.dp

/** Wide and low enough to put the two parts of a page side by side. */
val DpSize.hasPanes get() = width >= 736.dp && width > height

/** Keeps the lines of a page readable: centred, and no wider than [max]. Put it after the scrolling, which stays as wide as the window. */
fun Modifier.page(max: Dp = 640.dp) = wrapContentWidth().widthIn(max = max).fillMaxWidth()

/** The two parts of a page, side by side or below each other. */
@Composable
fun ColumnScope.Panes(
    sideBySide: Boolean,
    first: @Composable ColumnScope.() -> Unit,
    second: @Composable ColumnScope.() -> Unit,
    alignment: Alignment.Vertical = Alignment.Top,
    gap: Dp = 16.dp,
) {
    if (!sideBySide) {
        first()
        second()
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = alignment) {
        for (pane in listOf(first, second)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp), content = pane)
        }
    }
}

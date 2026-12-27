@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.nashrulmalik.awqat.alarm

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.nashrulmalik.awqat.R
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val HEIGHT = 96.dp
private val GAP = 8.dp
private val THUMB = HEIGHT - GAP * 2

/** How much of the way the thumb must have gone when it is let go. */
private const val FAR_ENOUGH = 0.85f

/** Unlike a button it cannot be pressed half asleep. Screen readers can still activate it like a button. */
@Composable
fun SlideToStop(stop: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.alarm_slide)
    val stopLabel = stringResource(R.string.alarm_stop)
    val scope = rememberCoroutineScope()
    var travelled by remember { mutableFloatStateOf(0f) }
    var goingBack by remember { mutableStateOf<Job?>(null) }
    val spring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(HEIGHT).clip(CircleShape).background(colors.primary)
            .clearAndSetSemantics {
                contentDescription = stopLabel
                role = Role.Button
                onClick { stop(); true }
            },
    ) {
        val way = with(LocalDensity.current) { (maxWidth - HEIGHT).toPx() }
        Text(
            label,
            Modifier.align(Alignment.Center).padding(start = HEIGHT, end = 24.dp)
                .graphicsLayer { alpha = (1 - travelled / way * 2).coerceIn(0f, 1f) },
            color = colors.onPrimary, style = MaterialTheme.typography.titleLargeEmphasized,
            textAlign = TextAlign.Center, maxLines = 2,
        )
        Box(
            Modifier.padding(GAP).offset { IntOffset(travelled.roundToInt(), 0) }.size(THUMB)
                .draggable(
                    rememberDraggableState { travelled = (travelled + it).coerceIn(0f, way) },
                    Orientation.Horizontal,
                    reverseDirection = LocalLayoutDirection.current == LayoutDirection.Rtl,
                    onDragStarted = { goingBack?.cancel() },
                    onDragStopped = {
                        if (travelled >= way * FAR_ENOUGH) {
                            travelled = way
                            stop()
                        } else {
                            goingBack = scope.launch {
                                animate(travelled, 0f, animationSpec = spring) { value, _ -> travelled = value.coerceIn(0f, way) }
                            }
                        }
                    },
                )
                .background(colors.onPrimary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_chevron), null, Modifier.size(40.dp), colors.primary)
        }
    }
}

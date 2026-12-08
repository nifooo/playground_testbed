package app.paperlessviewer.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

@Stable
class ZoomState {
    var scale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }

    fun toggle() {
        if (scale > 1f) reset() else scale = 2.5f
    }
}

/**
 * Pinch to zoom and double tap to zoom in or out. With [panVertically] false, vertical
 * movement is left to a scrolling child (the page list of the PDF viewer).
 */
fun Modifier.pinchZoom(state: ZoomState, panVertically: Boolean, maxScale: Float = 5f): Modifier = this
    .pointerInput(state) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = event.changes.count { it.pressed }
                if (fingers > 1 || state.scale > 1f) {
                    val zoom = event.calculateZoom()
                    val pan = event.calculatePan()
                    val scale = (state.scale * zoom).coerceIn(1f, maxScale)
                    val maxX = (scale - 1f) * size.width / 2f
                    val maxY = (scale - 1f) * size.height / 2f
                    state.scale = scale
                    state.offset = Offset(
                        (state.offset.x + pan.x).coerceIn(-maxX, maxX),
                        if (panVertically) (state.offset.y + pan.y).coerceIn(-maxY, maxY) else 0f,
                    )
                    if (fingers > 1 || panVertically) event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
    .pointerInput(state) {
        detectTapGestures(onDoubleTap = { state.toggle() })
    }
    .graphicsLayer {
        scaleX = state.scale
        scaleY = state.scale
        translationX = state.offset.x
        translationY = state.offset.y
    }

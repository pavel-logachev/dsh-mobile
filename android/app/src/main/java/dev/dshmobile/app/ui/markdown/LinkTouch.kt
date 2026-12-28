package dev.dshmobile.app.ui.markdown

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Remembers the finger on a text, to tell a tap on a link from a tap beside it or a long press for the message menu. */
internal class LinkTouch {
    var layout: TextLayoutResult? = null
    private var down: Offset? = null
    private var slop = 0f
    private var held = false

    /** A link takes the touch for itself, so its [onLongPress] is reported from here. */
    suspend fun track(scope: PointerInputScope, onLongPress: () -> Unit) = coroutineScope {
        // Undispatched: this starts inside the first touch, and a frame later that touch is already missed.
        launch(start = CoroutineStart.UNDISPATCHED) { with(scope) { follow() } }
        with(scope) { awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false)
            if (first.isConsumed && awaitLongPressOrCancellation(first.id) != null) onLongPress()
        } }
    }

    private suspend fun PointerInputScope.follow() {
        slop = 8.dp.toPx()
        awaitEachGesture {
            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            down = first.position; held = false
            do {
                // The link acts between these two passes of the same event.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                held = event.changes.any { it.uptimeMillis - first.uptimeMillis >= viewConfiguration.longPressTimeoutMillis }
                awaitPointerEvent(PointerEventPass.Final)
            } while (event.changes.any { it.pressed })
            down = null
        }
    }

    /** True without a finger: TalkBack and a keyboard open the link they have focused. */
    fun isOn(start: Int, end: Int): Boolean {
        val at = down ?: return true
        if (held) return false
        val text = layout ?: return true
        if (start >= end || end > text.layoutInput.text.length) return true
        return (text.getLineForOffset(start)..text.getLineForOffset(end - 1)).any { line ->
            val from = maxOf(start, text.getLineStart(line)); val to = minOf(end, text.getLineEnd(line, visibleEnd = true))
            from < to && text.getPathForRange(from, to).getBounds().inflate(slop).contains(at)
        }
    }
}

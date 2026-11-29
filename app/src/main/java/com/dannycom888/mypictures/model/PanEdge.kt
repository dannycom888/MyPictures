package com.dannycom888.mypictures.model

import kotlin.math.max
import kotlin.math.min

/**
 * Pure pan/edge math for the viewer's zoomable photo view. No Android
 * imports here so plain JUnit can cover everything.
 *
 * Input is the photo's on-screen bounding box — the axis-aligned box of
 * the drawable under the current image matrix, rotation included — plus
 * the viewport size and one single-finger drag delta. Output is the
 * delta that may actually be applied and which edges have been reached.
 *
 * Rules:
 * - On an axis where the box is larger than the viewport, the drag is
 *   clamped so the box lands exactly on the edge, never past it (no
 *   blank gap, no flying away). The clamp never flips the drag's sign,
 *   so a box already outside the valid pan range (only reachable via
 *   the unclamped two-finger pan) just refuses to move further out.
 * - On an axis where the box fits inside the viewport (e.g. a rotated
 *   photo whose bounding box is smaller than the screen), there is no
 *   pan room at all: the delta is zeroed and BOTH edges count as
 *   reached, so a horizontal swipe goes straight to page turning.
 */
object PanEdge {

    /** Px slack when deciding an edge has reached the viewport edge. */
    const val TOLERANCE_PX = 1f

    data class Result(
        /** Drag amounts that may be applied after clamping. */
        val dx: Float,
        val dy: Float,
        /** Box's left edge reached the viewport's left edge: no room to pan right (dx > 0). */
        val atLeftEdge: Boolean,
        /** Box's right edge reached the viewport's right edge: no room to pan left (dx < 0). */
        val atRightEdge: Boolean,
        /** Box's top edge reached the viewport's top edge: no room to pan down (dy > 0). */
        val atTopEdge: Boolean,
        /** Box's bottom edge reached the viewport's bottom edge: no room to pan up (dy < 0). */
        val atBottomEdge: Boolean,
    )

    fun clamp(
        left: Float, top: Float, right: Float, bottom: Float,
        viewWidth: Float, viewHeight: Float,
        dx: Float, dy: Float,
    ): Result {
        val h = clampAxis(left, right, viewWidth, dx)
        val v = clampAxis(top, bottom, viewHeight, dy)
        return Result(
            dx = h.clampedDelta,
            dy = v.clampedDelta,
            atLeftEdge = h.atMinEdge,
            atRightEdge = h.atMaxEdge,
            atTopEdge = v.atMinEdge,
            atBottomEdge = v.atMaxEdge,
        )
    }

    private data class AxisResult(
        val clampedDelta: Float,
        /** Min edge (left/top) reached the viewport's min edge. */
        val atMinEdge: Boolean,
        /** Max edge (right/bottom) reached the viewport's max edge. */
        val atMaxEdge: Boolean,
    )

    private fun clampAxis(min: Float, max: Float, viewSize: Float, delta: Float): AxisResult {
        val size = max - min
        if (size <= viewSize + TOLERANCE_PX) {
            // Box fits inside the viewport on this axis: no pan room,
            // both edges count as reached.
            return AxisResult(0f, atMinEdge = true, atMaxEdge = true)
        }
        // Clamp so the box lands exactly on an edge, without ever
        // flipping the drag direction.
        val clamped = when {
            delta > 0f -> min(delta, max(0f, -min))
            delta < 0f -> max(delta, min(0f, viewSize - max))
            else -> 0f
        }
        return AxisResult(
            clampedDelta = clamped,
            atMinEdge = min >= -TOLERANCE_PX,
            atMaxEdge = max <= viewSize + TOLERANCE_PX,
        )
    }
}

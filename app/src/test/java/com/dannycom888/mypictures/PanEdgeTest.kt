package com.dannycom888.mypictures

import com.dannycom888.mypictures.model.PanEdge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.7: pan/edge math behind the viewer's edge hand-off. While a
 * photo is zoomed or rotated, single-finger drags pan it — clamped to
 * the edges — and once the drag direction's edge is reached the rest
 * of the gesture goes back to ViewPager2 so the page can still turn.
 *
 * Viewport is 1000x2000 throughout. The reference box
 * (-200, -300, 1400, 2300) is 1600x2600: larger than the viewport on
 * both axes, away from every edge.
 */
class PanEdgeTest {

    private fun clamp(
        left: Float, top: Float, right: Float, bottom: Float,
        dx: Float, dy: Float,
    ) = PanEdge.clamp(left, top, right, bottom, 1000f, 2000f, dx, dy)

    @Test
    fun pansFreelyWhenAwayFromEdges() {
        val r = clamp(-200f, -300f, 1400f, 2300f, dx = 50f, dy = -90f)
        assertEquals(50f, r.dx, 0.001f)
        assertEquals(-90f, r.dy, 0.001f)
        assertFalse(r.atLeftEdge)
        assertFalse(r.atRightEdge)
        assertFalse(r.atTopEdge)
        assertFalse(r.atBottomEdge)
    }

    @Test
    fun overshootIsClampedExactlyToTheEdge() {
        // Left edge lands on 0, not past it.
        assertEquals(200f, clamp(-200f, -300f, 1400f, 2300f, 500f, 0f).dx, 0.001f)
        // Right edge lands on the viewport width.
        assertEquals(-400f, clamp(-200f, -300f, 1400f, 2300f, -900f, 0f).dx, 0.001f)
        // Top edge lands on 0.
        assertEquals(300f, clamp(-200f, -300f, 1400f, 2300f, 0f, 1000f).dy, 0.001f)
        // Bottom edge lands on the viewport height.
        assertEquals(-300f, clamp(-200f, -300f, 1400f, 2300f, 0f, -1000f).dy, 0.001f)
    }

    @Test
    fun alreadyAtLeftEdgeYieldsZeroAndFlag() {
        val r = clamp(0f, -300f, 1600f, 2300f, dx = 50f, dy = 0f)
        assertEquals(0f, r.dx, 0.001f)
        assertTrue(r.atLeftEdge)
        assertFalse(r.atRightEdge)
    }

    @Test
    fun alreadyAtRightEdgeYieldsZeroAndFlag() {
        val r = clamp(-600f, -300f, 1000f, 2300f, dx = -50f, dy = 0f)
        assertEquals(0f, r.dx, 0.001f)
        assertTrue(r.atRightEdge)
        assertFalse(r.atLeftEdge)
    }

    @Test
    fun boxSmallerThanViewportIsAtBothEdgesOnThatAxis() {
        // Rotated photo whose bounding box (600x700) fits the screen:
        // no pan room at all, every direction counts as at-edge.
        val r = clamp(100f, 200f, 700f, 900f, dx = 60f, dy = -40f)
        assertEquals(0f, r.dx, 0.001f)
        assertEquals(0f, r.dy, 0.001f)
        assertTrue(r.atLeftEdge)
        assertTrue(r.atRightEdge)
        assertTrue(r.atTopEdge)
        assertTrue(r.atBottomEdge)
    }

    @Test
    fun axesAreIndependent() {
        // Wide horizontally (pans), short vertically (frozen / at-edge).
        val r = clamp(-200f, 200f, 1400f, 900f, dx = 50f, dy = 50f)
        assertEquals(50f, r.dx, 0.001f)
        assertEquals(0f, r.dy, 0.001f)
        assertFalse(r.atLeftEdge)
        assertFalse(r.atRightEdge)
        assertTrue(r.atTopEdge)
        assertTrue(r.atBottomEdge)
    }

    @Test
    fun withinToleranceCountsAsAtEdge() {
        // Box is 1001.4 wide (just over the viewport + tolerance, so it
        // takes the larger-than-viewport branch) with both edges a
        // fraction of a px past the viewport edges.
        val r = clamp(-0.5f, -300f, 1000.9f, 2300f, dx = 10f, dy = 0f)
        assertTrue(r.atLeftEdge)
        assertTrue(r.atRightEdge)
    }

    @Test
    fun zeroDeltaReportsPositionOnly() {
        val r = clamp(-200f, -300f, 1400f, 2300f, dx = 0f, dy = 0f)
        assertEquals(0f, r.dx, 0.001f)
        assertEquals(0f, r.dy, 0.001f)
        assertFalse(r.atLeftEdge)
        assertFalse(r.atRightEdge)
        assertFalse(r.atTopEdge)
        assertFalse(r.atBottomEdge)
    }

    @Test
    fun clampNeverFlipsDragSignWhenBoxOutsidePanRange() {
        // Box wider than the viewport but shifted right (gap at the
        // left, only reachable via the unclamped two-finger pan): a
        // rightward drag must come out as 0, never as a leftward jump,
        // while a leftward drag may still move back toward the range.
        val r = clamp(100f, -300f, 1700f, 2300f, dx = 50f, dy = 0f)
        assertEquals(0f, r.dx, 0.001f)
        assertTrue(r.atLeftEdge)
        val back = clamp(100f, -300f, 1700f, 2300f, dx = -50f, dy = 0f)
        assertEquals(-50f, back.dx, 0.001f)
    }
}

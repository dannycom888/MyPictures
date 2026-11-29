package com.dannycom888.mypictures

import com.dannycom888.mypictures.model.EdgeSwipeAccumulator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.8: at-edge push accumulator behind transformed-state page
 * turning. While a photo is zoomed/rotated, single-finger drags pan
 * it; pushing against an already-reached edge accumulates here and
 * fires ONE page turn at the threshold.
 *
 * The left (next) and right (prev) directions are the whole point of
 * this class — v1.0.7's hand-off worked toward next but not back —
 * so every case exists as a mirrored pair. Threshold is 100px
 * throughout; [atEdge] is the pre-move edge judgement for the move's
 * own direction (left push -> right edge, right push -> left edge).
 */
class EdgeSwipeAccumulatorTest {

    private fun acc() = EdgeSwipeAccumulator(thresholdPx = 100f)

    // ---------- accumulation reaches the threshold ----------

    @Test
    fun leftPushesAtEdgeAccumulateAndFireAtThreshold() {
        val a = acc()
        assertFalse(a.onMove(dx = -40f, atEdge = true))
        assertFalse(a.onMove(dx = -40f, atEdge = true))
        assertTrue(a.onMove(dx = -40f, atEdge = true)) // 120 >= 100
        assertTrue(a.fired)
    }

    @Test
    fun rightPushesAtEdgeAccumulateAndFireAtThreshold() {
        val a = acc()
        assertFalse(a.onMove(dx = 40f, atEdge = true))
        assertFalse(a.onMove(dx = 40f, atEdge = true))
        assertTrue(a.onMove(dx = 40f, atEdge = true)) // 120 >= 100
        assertTrue(a.fired)
    }

    @Test
    fun singleLeftPushExactlyAtThresholdFires() {
        assertTrue(acc().onMove(dx = -100f, atEdge = true))
    }

    @Test
    fun singleRightPushExactlyAtThresholdFires() {
        assertTrue(acc().onMove(dx = 100f, atEdge = true))
    }

    // ---------- below the threshold: no fire ----------

    @Test
    fun leftPushesBelowThresholdDoNotFire() {
        val a = acc()
        assertFalse(a.onMove(dx = -30f, atEdge = true))
        assertFalse(a.onMove(dx = -30f, atEdge = true))
        assertFalse(a.onMove(dx = -30f, atEdge = true)) // 90 < 100
        assertFalse(a.fired)
    }

    @Test
    fun rightPushesBelowThresholdDoNotFire() {
        val a = acc()
        assertFalse(a.onMove(dx = 30f, atEdge = true))
        assertFalse(a.onMove(dx = 30f, atEdge = true))
        assertFalse(a.onMove(dx = 30f, atEdge = true)) // 90 < 100
        assertFalse(a.fired)
    }

    // ---------- direction change zeroes the accumulation ----------

    @Test
    fun leftThenRightDirectionChangeResets() {
        val a = acc()
        assertFalse(a.onMove(dx = -60f, atEdge = true))
        assertFalse(a.onMove(dx = -30f, atEdge = true)) // 90 left
        assertFalse(a.onMove(dx = 60f, atEdge = true))  // change: 60 right, not 150
        assertFalse(a.onMove(dx = 30f, atEdge = true))  // 90 right
        assertTrue(a.onMove(dx = 30f, atEdge = true))   // 120 right -> fires
    }

    @Test
    fun rightThenLeftDirectionChangeResets() {
        val a = acc()
        assertFalse(a.onMove(dx = 60f, atEdge = true))
        assertFalse(a.onMove(dx = 30f, atEdge = true))  // 90 right
        assertFalse(a.onMove(dx = -60f, atEdge = true)) // change: 60 left, not 150
        assertFalse(a.onMove(dx = -30f, atEdge = true)) // 90 left
        assertTrue(a.onMove(dx = -30f, atEdge = true))  // 120 left -> fires
    }

    // ---------- leaving the edge zeroes the accumulation ----------

    @Test
    fun leftPushInterruptedByNonEdgeMoveResets() {
        val a = acc()
        assertFalse(a.onMove(dx = -60f, atEdge = true))
        assertFalse(a.onMove(dx = -30f, atEdge = true))  // 90 at edge
        assertFalse(a.onMove(dx = -50f, atEdge = false)) // panned again: reset
        assertFalse(a.onMove(dx = -60f, atEdge = true))  // 60, not 150
        assertFalse(a.onMove(dx = -30f, atEdge = true))  // 90
        assertTrue(a.onMove(dx = -30f, atEdge = true))   // 120 -> fires
    }

    @Test
    fun rightPushInterruptedByNonEdgeMoveResets() {
        val a = acc()
        assertFalse(a.onMove(dx = 60f, atEdge = true))
        assertFalse(a.onMove(dx = 30f, atEdge = true))   // 90 at edge
        assertFalse(a.onMove(dx = 50f, atEdge = false))  // panned again: reset
        assertFalse(a.onMove(dx = 60f, atEdge = true))   // 60, not 150
        assertFalse(a.onMove(dx = 30f, atEdge = true))   // 90
        assertTrue(a.onMove(dx = 30f, atEdge = true))    // 120 -> fires
    }

    // ---------- fires once per gesture; reset re-arms ----------

    @Test
    fun leftFiresOnlyOnceUntilReset() {
        val a = acc()
        assertTrue(a.onMove(dx = -150f, atEdge = true))
        assertFalse(a.onMove(dx = -150f, atEdge = true))
        assertFalse(a.onMove(dx = -150f, atEdge = true))
        a.reset()
        assertFalse(a.fired)
        assertTrue(a.onMove(dx = -150f, atEdge = true))
    }

    @Test
    fun rightFiresOnlyOnceUntilReset() {
        val a = acc()
        assertTrue(a.onMove(dx = 150f, atEdge = true))
        assertFalse(a.onMove(dx = 150f, atEdge = true))
        assertFalse(a.onMove(dx = 150f, atEdge = true))
        a.reset()
        assertFalse(a.fired)
        assertTrue(a.onMove(dx = 150f, atEdge = true))
    }

    // ---------- zero-dx moves are inert ----------

    @Test
    fun zeroDxNeitherAccumulatesNorResets() {
        val a = acc()
        assertFalse(a.onMove(dx = -60f, atEdge = true))
        assertFalse(a.onMove(dx = 0f, atEdge = false)) // vertical-only move
        assertTrue(a.onMove(dx = -50f, atEdge = true)) // 60 + 50 = 110 -> fires
    }
}

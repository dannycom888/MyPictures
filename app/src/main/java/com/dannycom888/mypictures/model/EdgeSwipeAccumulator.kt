package com.dannycom888.mypictures.model

import kotlin.math.abs

/**
 * Pure "pushing against the edge" accumulator for the viewer's
 * zoomable photo view. No Android imports here so plain JUnit can
 * cover everything.
 *
 * While a photo is zoomed or rotated, single-finger drags pan it
 * (clamped by [PanEdge]). Once the drag direction's edge is reached,
 * further pushing in the same direction cannot pan any more — those
 * pushes accumulate here instead, and when the accumulated at-edge
 * travel reaches [thresholdPx] the gesture should turn the page.
 *
 * The two directions are exact mirrors: pushing left (dx < 0, toward
 * the NEXT page, judged on the box's right edge) and pushing right
 * (dx > 0, toward the PREVIOUS page, judged on the left edge). The
 * caller resolves which edge applies to each move and passes the
 * boolean in, so this class only tracks signed travel.
 *
 * Rules:
 * - Only moves that are at the drag direction's edge accumulate.
 * - A move that is NOT at the edge, or a move in the opposite
 *   direction, zeroes the accumulation (the push must be one
 *   continuous same-direction shove against the edge).
 * - Zero-dx moves are ignored (vertical travel does not disturb a
 *   horizontal accumulation).
 * - Fires exactly once: after firing, [fired] stays true and every
 *   later move returns false until [reset] (called when the gesture
 *   ends), so one gesture can never turn two pages.
 */
class EdgeSwipeAccumulator(private val thresholdPx: Float) {

    /** -1 = pushing left (next), +1 = pushing right (prev), 0 = none yet. */
    private var direction = 0
    private var accumulatedPx = 0f

    /** True once this gesture has fired its single page turn. */
    var fired = false
        private set

    /**
     * Feed one single-finger MOVE.
     *
     * @param dx this move's horizontal delta (sign = drag direction)
     * @param atEdge whether the drag direction's edge was already
     *   reached BEFORE this move (pre-move bounding box judgement)
     * @return true exactly once per gesture: accumulated at-edge
     *   travel has reached the threshold and the page should turn
     *   (direction = sign of the firing move's dx)
     */
    fun onMove(dx: Float, atEdge: Boolean): Boolean {
        if (fired) return false
        if (dx == 0f) return false
        val dir = if (dx < 0f) -1 else 1
        if (!atEdge) {
            accumulatedPx = 0f
            direction = 0
            return false
        }
        if (dir != direction) {
            // First push, or a direction change: start over, then let
            // this move count toward the new direction below.
            accumulatedPx = 0f
            direction = dir
        }
        accumulatedPx += abs(dx)
        if (accumulatedPx >= thresholdPx) {
            fired = true
            return true
        }
        return false
    }

    /** Clear all state; call when a gesture ends (UP / CANCEL / new DOWN). */
    fun reset() {
        direction = 0
        accumulatedPx = 0f
        fired = false
    }
}

package com.dannycom888.mypictures.model

import kotlin.math.roundToInt

/**
 * Pure geometry / alpha math for the crystal-reflection look (v1.0.9),
 * lifted from the approved mock scripts (design/make_mock7.py,
 * design/make_mock5.py) so the numbers live in one testable place.
 *
 * A reflection is the source image flipped vertically, cropped to a
 * band whose height is a fraction of the source height, with alpha
 * ramping linearly from a start alpha down to 0 — exactly what PIL's
 * reflect() did in the mocks. Since v1.0.12 (mock reflect2, plan C)
 * the ramp reaches 0 at [FADE_END_FRACTION] of the band height; the
 * lower third of the band is fully transparent.
 */
object Reflection {

    /** Album-list cover reflection band: ~55% of the cover height. */
    const val LIST_FRACTION = 0.55f

    /** Photo-grid reflection band: ~38% of the photo height. */
    const val GRID_FRACTION = 0.38f

    /** Start alpha of a list cover reflection (mock a0 = 130). */
    const val LIST_START_ALPHA = 130

    /** Start alpha of a grid photo reflection (mock a0 = 125). */
    const val GRID_START_ALPHA = 125

    /** Start alpha of the album-row text reflection (mock a0 = 105). */
    const val TEXT_START_ALPHA = 105

    /**
     * v1.0.12 plan C: the fade reaches alpha 0 at this fraction of
     * the band height (2/3); below that the band is transparent.
     */
    const val FADE_END_FRACTION = 2f / 3f

    /** Height of the reflection band for an image [imageHeightPx] tall. */
    fun bandHeight(imageHeightPx: Int, fraction: Float): Int {
        if (imageHeightPx <= 0) return 0
        return (imageHeightPx * fraction).roundToInt().coerceIn(0, imageHeightPx)
    }

    /**
     * Alpha of the reflection [distancePx] below the floor line:
     * [startAlpha] at the floor, fading linearly to 0 at
     * [FADE_END_FRACTION] of the band height (v1.0.12 plan C) and
     * staying 0 for the rest of the band.
     */
    fun alphaAt(distancePx: Int, bandHeightPx: Int, startAlpha: Int): Int {
        if (bandHeightPx <= 0) return 0
        val fadeEndPx = bandHeightPx * FADE_END_FRACTION
        if (fadeEndPx <= 0f) return 0
        val t = distancePx.toFloat() / fadeEndPx
        return (startAlpha * (1f - t)).roundToInt().coerceIn(0, 255)
    }

    /** Total height of photo + gap + reflection band, all in px. */
    fun totalHeight(photoHeightPx: Int, gapPx: Int, fraction: Float): Int =
        photoHeightPx + gapPx + bandHeight(photoHeightPx, fraction)
}

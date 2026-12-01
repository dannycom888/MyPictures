package com.dannycom888.mypictures.model

import kotlin.math.roundToInt

/**
 * Pure geometry / alpha math for the crystal-reflection look (v1.0.9),
 * lifted from the approved mock scripts (design/make_mock7.py,
 * design/make_mock5.py) so the numbers live in one testable place.
 *
 * A reflection is the source image flipped vertically, cropped to a
 * band whose height is a fraction of the source height, with alpha
 * ramping linearly from a start alpha down to 0 across the band —
 * exactly what PIL's reflect() did in the mocks.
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

    /** Height of the reflection band for an image [imageHeightPx] tall. */
    fun bandHeight(imageHeightPx: Int, fraction: Float): Int {
        if (imageHeightPx <= 0) return 0
        return (imageHeightPx * fraction).roundToInt().coerceIn(0, imageHeightPx)
    }

    /**
     * Alpha of the reflection [distancePx] below the floor line:
     * [startAlpha] at the floor, fading linearly to 0 at the band end.
     */
    fun alphaAt(distancePx: Int, bandHeightPx: Int, startAlpha: Int): Int {
        if (bandHeightPx <= 0) return 0
        val t = distancePx.toFloat() / bandHeightPx.toFloat()
        return (startAlpha * (1f - t)).roundToInt().coerceIn(0, 255)
    }

    /** Total height of photo + gap + reflection band, all in px. */
    fun totalHeight(photoHeightPx: Int, gapPx: Int, fraction: Float): Int =
        photoHeightPx + gapPx + bandHeight(photoHeightPx, fraction)
}

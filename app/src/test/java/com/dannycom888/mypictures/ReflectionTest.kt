package com.dannycom888.mypictures

import com.dannycom888.mypictures.model.Reflection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Geometry/alpha math behind the v1.0.9 crystal reflections. */
class ReflectionTest {

    @Test
    fun bandHeightListFraction() {
        // 84dp cover at 3x = 252px; 55% -> 139px (rounds from 138.6).
        assertEquals(139, Reflection.bandHeight(252, Reflection.LIST_FRACTION))
    }

    @Test
    fun bandHeightGridFraction() {
        // 120dp photo at 3x = 360px; 38% -> 137px (rounds from 136.8).
        assertEquals(137, Reflection.bandHeight(360, Reflection.GRID_FRACTION))
    }

    @Test
    fun bandHeightNeverExceedsImage() {
        assertEquals(100, Reflection.bandHeight(100, 1.5f))
        assertEquals(0, Reflection.bandHeight(0, Reflection.LIST_FRACTION))
        assertEquals(0, Reflection.bandHeight(-5, Reflection.LIST_FRACTION))
    }

    @Test
    fun alphaStartsAtStartAlpha() {
        assertEquals(130, Reflection.alphaAt(0, 139, Reflection.LIST_START_ALPHA))
        assertEquals(125, Reflection.alphaAt(0, 137, Reflection.GRID_START_ALPHA))
        assertEquals(105, Reflection.alphaAt(0, 100, Reflection.TEXT_START_ALPHA))
    }

    @Test
    fun alphaFadesLinearlyToZero() {
        // v1.0.12 plan C: fade reaches 0 at 2/3 of the band (band 99
        // -> fade end exactly 66px), then stays 0 for the lower third.
        val band = 99
        assertEquals(65, Reflection.alphaAt(33, band, 130))
        assertEquals(0, Reflection.alphaAt(66, band, 130))
        assertEquals(0, Reflection.alphaAt(band, band, 130))
        assertEquals(0, Reflection.alphaAt(band + 40, band, 130))
        var prev = Int.MAX_VALUE
        for (d in 0..band step 10) {
            val a = Reflection.alphaAt(d, band, 130)
            assertTrue("alpha must not increase", a <= prev)
            prev = a
        }
    }

    @Test
    fun alphaWithEmptyBandIsZero() {
        assertEquals(0, Reflection.alphaAt(0, 0, 130))
    }

    @Test
    fun totalHeightSumsPhotoGapAndBand() {
        // 252px photo, 18px gap (6dp @3x), list fraction -> 252+18+139.
        assertEquals(409, Reflection.totalHeight(252, 18, Reflection.LIST_FRACTION))
    }
}

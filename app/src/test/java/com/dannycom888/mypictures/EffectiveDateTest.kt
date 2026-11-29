package com.dannycom888.mypictures

import com.dannycom888.mypictures.model.Library
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * v1.0.6: the effective display/sort date of a media item falls back to
 * DATE_MODIFIED when MediaStore has no DATE_TAKEN (copied or downloaded
 * files), so those albums no longer show an empty date.
 */
class EffectiveDateTest {

    @Test
    fun takenWinsWhenPresent() {
        assertEquals(123_000L, Library.effectiveDateMillis(123_000L, 456_000L))
    }

    @Test
    fun modifiedUsedWhenTakenIsZero() {
        assertEquals(456_000L, Library.effectiveDateMillis(0L, 456_000L))
    }

    @Test
    fun zeroWhenBothUnknown() {
        assertEquals(0L, Library.effectiveDateMillis(0L, 0L))
    }
}

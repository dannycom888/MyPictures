package com.dannycom888.mypictures

import com.dannycom888.mypictures.model.ExportLogic
import org.junit.Assert.assertEquals
import org.junit.Test

/** Same-name decision + tally counting behind the v1.0.14 cloud export. */
class ExportLogicTest {

    @Test
    fun decideCopiesWhenNameAbsent() {
        assertEquals(
            ExportLogic.Decision.COPY,
            ExportLogic.decide("IMG_0001.jpg", setOf("IMG_0002.jpg", "VID_0003.mp4")),
        )
    }

    @Test
    fun decideCopiesWhenTargetIsEmpty() {
        assertEquals(
            ExportLogic.Decision.COPY,
            ExportLogic.decide("IMG_0001.jpg", emptySet()),
        )
    }

    @Test
    fun decideSkipsWhenNameExists() {
        assertEquals(
            ExportLogic.Decision.SKIP_EXISTS,
            ExportLogic.decide("IMG_0001.jpg", setOf("IMG_0001.jpg")),
        )
    }

    @Test
    fun decideMatchIsExact() {
        // Case-only or whitespace-only differences are different files.
        assertEquals(
            ExportLogic.Decision.COPY,
            ExportLogic.decide("img_0001.jpg", setOf("IMG_0001.jpg")),
        )
        assertEquals(
            ExportLogic.Decision.COPY,
            ExportLogic.decide("IMG_0001.jpg ", setOf("IMG_0001.jpg")),
        )
    }

    @Test
    fun tallyStartsAtZero() {
        val tally = ExportLogic.Tally()
        assertEquals(0, tally.copied)
        assertEquals(0, tally.skipped)
        assertEquals(0, tally.failed)
        assertEquals(0, tally.done)
    }

    @Test
    fun tallyRecordsCopyAndSkip() {
        val tally = ExportLogic.Tally()
            .record(ExportLogic.Decision.COPY)
            .record(ExportLogic.Decision.COPY)
            .record(ExportLogic.Decision.SKIP_EXISTS)
        assertEquals(2, tally.copied)
        assertEquals(1, tally.skipped)
        assertEquals(0, tally.failed)
        assertEquals(3, tally.done)
    }

    @Test
    fun tallyRecordsFailure() {
        val tally = ExportLogic.Tally().recordFailure().recordFailure()
        assertEquals(0, tally.copied)
        assertEquals(0, tally.skipped)
        assertEquals(2, tally.failed)
        assertEquals(2, tally.done)
    }

    @Test
    fun tallyDoneIsSumOfAllOutcomes() {
        val tally = ExportLogic.Tally(copied = 5, skipped = 3, failed = 2)
        assertEquals(10, tally.done)
    }
}

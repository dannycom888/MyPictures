package com.dannycom888.mypictures.model

/**
 * Pure decision/counting logic behind 「保存到网盘 / 导出到网盘」
 * (v1.0.14). No Android imports, so plain JUnit covers it; the actual
 * byte copying lives in the export package and only ever READS the
 * original photos — exporting writes copies to a user-picked SAF
 * location, it never moves or modifies a source file.
 */
object ExportLogic {

    /** What an album export should do with one source item. */
    enum class Decision {
        /** No file with this name in the target folder yet: copy it. */
        COPY,

        /** A file with the same name already sits in the target folder: leave it alone. */
        SKIP_EXISTS,
    }

    /**
     * Same-name rule for album export: a name that already exists in
     * the target subfolder is skipped, never overwritten. The match is
     * exact — document providers report exact display names, and two
     * names that differ only in case are different files there.
     * [existingNames] is the live set of names in the target folder;
     * the exporter adds each successfully copied name as it goes, so a
     * second same-name item later in the same run is skipped too.
     */
    fun decide(fileName: String, existingNames: Set<String>): Decision =
        if (fileName in existingNames) Decision.SKIP_EXISTS else Decision.COPY

    /** Running counts for the export progress/summary dialogs. */
    data class Tally(
        val copied: Int = 0,
        val skipped: Int = 0,
        val failed: Int = 0,
    ) {
        /** Items fully processed so far (the progress numerator). */
        val done: Int get() = copied + skipped + failed

        fun record(decision: Decision): Tally = when (decision) {
            Decision.COPY -> copy(copied = copied + 1)
            Decision.SKIP_EXISTS -> copy(skipped = skipped + 1)
        }

        fun recordFailure(): Tally = copy(failed = failed + 1)
    }
}

package com.dannycom888.mypictures

import com.dannycom888.mypictures.model.Library
import com.dannycom888.mypictures.model.PhotoItem
import com.dannycom888.mypictures.model.PhotoSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.4 regression tests for the "every album appears twice" bug:
 * MediaStore and SAF items describing the same file must merge into
 * one (MediaStore wins), keyed by folder path + name + size — never
 * by source id (the two id forms never match) and never by date
 * (DATE_TAKEN vs last-modified legitimately differ).
 */
class MergeSourcesTest {

    private fun item(
        id: String, source: PhotoSource, folder: String, name: String,
        size: Long, date: Long, isVideo: Boolean = false, duration: Long = 0,
    ) = PhotoItem(
        id = id, name = name,
        folderKey = folder, folderName = folder.substringAfterLast('/'),
        folderPath = folder, dateTakenMillis = date,
        sizeBytes = size, width = 100, height = 80,
        mimeType = if (isVideo) "video/mp4" else "image/jpeg",
        source = source, isVideo = isVideo, durationMillis = duration,
    )

    private fun ms(id: String, folder: String, name: String, size: Long, date: Long) =
        item("content://media/external/images/media/$id", PhotoSource.MEDIASTORE, folder, name, size, date)

    private fun saf(id: String, folder: String, name: String, size: Long, date: Long) =
        item(
            "content://com.android.externalstorage.documents/tree/1DAF-71C4%3APicture/document/$id",
            PhotoSource.SAF, folder, name, size, date,
        )

    @Test fun sameFileInBothSourcesKeepsOnlyMediaStoreCopy() {
        // Same folder + name + size, but different dates (taken vs modified)
        // and completely different ids — still the same file.
        val fromMs = listOf(ms("11", "Picture/26年费城", "IMG_1.jpg", 2048, 1_700_000_000_000))
        val fromSaf = listOf(saf("doc1", "Picture/26年费城", "IMG_1.jpg", 2048, 1_600_000_000_000))
        val merged = Library.mergeSources(fromMs, fromSaf)
        assertEquals(1, merged.size)
        assertEquals(PhotoSource.MEDIASTORE, merged[0].source)
        assertEquals(1_700_000_000_000, merged[0].dateTakenMillis) // MS metadata wins
    }

    @Test fun safOnlyFilesAreKept() {
        val fromMs = listOf(ms("11", "Picture/26年费城", "IMG_1.jpg", 2048, 1000))
        val fromSaf = listOf(
            saf("doc1", "Picture/26年费城", "IMG_1.jpg", 2048, 900), // dup of MS
            saf("doc2", "SD未索引/旅行", "IMG_2.jpg", 4096, 800),       // SAF only
        )
        val merged = Library.mergeSources(fromMs, fromSaf)
        assertEquals(2, merged.size)
        assertEquals(listOf("IMG_1.jpg", "IMG_2.jpg"), merged.map { it.name })
        assertEquals(PhotoSource.SAF, merged[1].source)
    }

    @Test fun sameNameSameFolderDifferentSizeKeepsBoth() {
        // A resized/re-exported copy is a different file: size differs.
        val fromMs = listOf(ms("11", "Picture/26年费城", "IMG_1.jpg", 2048, 1000))
        val fromSaf = listOf(saf("doc1", "Picture/26年费城", "IMG_1.jpg", 1024, 1000))
        val merged = Library.mergeSources(fromMs, fromSaf)
        assertEquals(2, merged.size)
        assertEquals(listOf(2048L, 1024L), merged.map { it.sizeBytes })
    }

    @Test fun mergedSourcesGroupIntoSingleAlbumPerFolder() {
        val fromMs = listOf(
            ms("11", "Picture/26年费城", "IMG_1.jpg", 2048, 3000),
            ms("12", "Picture/26年费城", "IMG_2.jpg", 2049, 2000),
        )
        val fromSaf = listOf(
            saf("doc1", "Picture/26年费城", "IMG_1.jpg", 2048, 2500), // dup
            saf("doc2", "Picture/26年费城", "IMG_2.jpg", 2049, 1500), // dup
            saf("doc3", "Picture/26年费城", "IMG_3.jpg", 2050, 1000), // SAF only
        )
        val albums = Library.groupAlbums(Library.mergeSources(fromMs, fromSaf))
        assertEquals(1, albums.size)
        assertEquals("26年费城", albums[0].name)
        assertEquals(3, albums[0].count) // not 5: the two duplicates are gone
    }

    @Test fun overlappingSafTreesDoNotDuplicateSafOnlyFiles() {
        val fromSaf = listOf(
            saf("doc1", "Picture/26年费城", "IMG_1.jpg", 2048, 1000),
            saf("doc1b", "Picture/26年费城", "IMG_1.jpg", 2048, 1000),
        )
        val merged = Library.mergeSources(emptyList(), fromSaf)
        assertEquals(1, merged.size)
        assertTrue(merged[0].id.endsWith("doc1"))
    }

    @Test fun trailingSlashOnFolderPathStillDedupes() {
        val fromMs = listOf(ms("11", "Picture/26年费城", "IMG_1.jpg", 2048, 1000))
        val fromSaf = listOf(saf("doc1", "Picture/26年费城/", "IMG_1.jpg", 2048, 1000))
        assertEquals(1, Library.mergeSources(fromMs, fromSaf).size)
    }
}

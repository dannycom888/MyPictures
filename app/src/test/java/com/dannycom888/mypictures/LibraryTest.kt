package com.dannycom888.mypictures

import com.dannycom888.mypictures.model.Library
import com.dannycom888.mypictures.model.PhotoItem
import com.dannycom888.mypictures.model.PhotoSource
import com.dannycom888.mypictures.model.ScanFilter
import com.dannycom888.mypictures.model.SortKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {

    private fun photo(
        id: String, folder: String, name: String, date: Long,
        isVideo: Boolean = false, duration: Long = 0,
    ) = PhotoItem(
        id = id, name = name,
        folderKey = folder, folderName = folder.substringAfterLast('/'),
        folderPath = folder, dateTakenMillis = date,
        sizeBytes = 1000, width = 100, height = 80,
        mimeType = if (isVideo) "video/mp4" else "image/jpeg",
        source = PhotoSource.MEDIASTORE,
        isVideo = isVideo, durationMillis = duration,
    )

    private val photos = listOf(
        photo("a1", "Picture/12年纽约行", "IMG_2.jpg", 2000),
        photo("a2", "Picture/12年纽约行", "IMG_1.jpg", 3000),
        photo("a3", "Picture/12年纽约行", "VID_1.mp4", 4000, isVideo = true, duration = 65_000),
        photo("b1", "Picture/01年拉斯维加斯", "IMG_9.jpg", 1000),
        photo("c1", "Secret/私密", "IMG_0.jpg", 5000),
    )

    @Test fun groupingByFolder() {
        val albums = Library.groupAlbums(photos)
        assertEquals(3, albums.size)
        val ny = albums.first { it.name == "12年纽约行" }
        assertEquals(3, ny.count) // video counts toward the album total
        assertEquals("a3", ny.cover?.id) // latest item is the cover
        assertEquals(4000L, ny.latestDateMillis)
    }

    @Test fun emptyInputGroupsToNothing() {
        assertTrue(Library.groupAlbums(emptyList()).isEmpty())
    }

    @Test fun sortAlbumsByNameAscending() {
        val albums = Library.groupAlbums(photos)
        val sorted = Library.sortAlbums(albums, SortKey.NAME, ascending = true)
        assertEquals(listOf("01年拉斯维加斯", "12年纽约行", "私密"), sorted.map { it.name })
    }

    @Test fun sortAlbumsByDateDescending() {
        val albums = Library.groupAlbums(photos)
        val sorted = Library.sortAlbums(albums, SortKey.DATE, ascending = false)
        assertEquals("私密", sorted.first().name) // latest 5000 first
        assertEquals("01年拉斯维加斯", sorted.last().name)
    }

    @Test fun sortPhotosByNameAndDate() {
        val ny = photos.filter { it.folderKey == "Picture/12年纽约行" }
        assertEquals(
            listOf("IMG_1.jpg", "IMG_2.jpg", "VID_1.mp4"),
            Library.sortPhotos(ny, SortKey.NAME, true).map { it.name },
        )
        assertEquals(
            listOf(4000L, 3000L, 2000L),
            Library.sortPhotos(ny, SortKey.DATE, false).map { it.dateTakenMillis },
        )
    }

    @Test fun manuallyHiddenAlbumsAreFiltered() {
        val albums = Library.groupAlbums(photos)
        val visible = Library.visibleAlbums(albums, setOf("Picture/01年拉斯维加斯"), showHidden = false)
        assertEquals(2, visible.size)
        assertFalse(visible.any { it.name == "01年拉斯维加斯" })
    }

    @Test fun showHiddenBringsThemBack() {
        val albums = Library.groupAlbums(photos)
        val visible = Library.visibleAlbums(albums, setOf("Picture/01年拉斯维加斯"), showHidden = true)
        assertEquals(3, visible.size)
    }

    @Test fun noMediaFoldersAreHiddenByDefault() {
        val albums = Library.groupAlbums(photos, noMediaFolders = setOf("Secret/私密"))
        val secret = albums.first { it.name == "私密" }
        assertTrue(Library.isHidden(secret, emptySet()))
        assertEquals(2, Library.visibleAlbums(albums, emptySet(), showHidden = false).size)
        assertEquals(3, Library.visibleAlbums(albums, emptySet(), showHidden = true).size)
    }

    @Test fun toggleFavoriteAddsAndRemoves() {
        var favs = Library.toggleFavorite(emptySet(), "a1")
        assertEquals(setOf("a1"), favs)
        favs = Library.toggleFavorite(favs, "a2")
        assertEquals(setOf("a1", "a2"), favs)
        favs = Library.toggleFavorite(favs, "a1")
        assertEquals(setOf("a2"), favs)
    }

    @Test fun toggleFavoriteDoesNotMutateInput() {
        val original = setOf("x")
        Library.toggleFavorite(original, "y")
        assertEquals(setOf("x"), original)
    }

    @Test fun favoritePhotosFiltersByMarks() {
        val favs = Library.favoritePhotos(photos, setOf("a2", "c1"))
        assertEquals(listOf("a2", "c1"), favs.map { it.id })
        assertTrue(Library.favoritePhotos(photos, emptySet()).isEmpty())
    }

    @Test fun videoFlagSurvivesGrouping() {
        val albums = Library.groupAlbums(photos)
        val ny = albums.first { it.name == "12年纽约行" }
        assertEquals(1, ny.photos.count { it.isVideo })
        assertEquals(65_000L, ny.photos.first { it.isVideo }.durationMillis)
    }

    // ---- ScanFilter: 包含文件夹 / 排除文件夹 (v1.0.1) ----

    @Test fun normalizePathCanonicalizes() {
        assertEquals("Picture/12年纽约行", ScanFilter.normalizePath("Picture/12年纽约行/"))
        assertEquals("Picture/12年纽约行", ScanFilter.normalizePath("Picture//12年纽约行"))
        assertEquals("Picture", ScanFilter.normalizePath("  Picture  "))
        assertEquals("/", ScanFilter.normalizePath("/"))
    }

    @Test fun isUnderMatchesExactAndChildren() {
        assertTrue(ScanFilter.isUnder("Picture", "Picture"))
        assertTrue(ScanFilter.isUnder("Picture/12年纽约行", "Picture"))
        assertTrue(ScanFilter.isUnder("Picture/12年纽约行/2024", "Picture/12年纽约行"))
        assertTrue(ScanFilter.isUnder("picture/12年纽约行", "Picture")) // case-insensitive
    }

    @Test fun isUnderRejectsSiblingsAndParents() {
        assertFalse(ScanFilter.isUnder("Picture2/截图", "Picture")) // sibling sharing a prefix
        assertFalse(ScanFilter.isUnder("Picture", "Picture/12年纽约行")) // parent is not under child
        assertFalse(ScanFilter.isUnder("DCIM/Camera", "Picture"))
        assertFalse(ScanFilter.isUnder("Picture", ""))
    }

    @Test fun emptyIncludeListMeansWholeDevice() {
        val kept = ScanFilter.filterPhotos(photos, emptySet(), emptySet())
        assertEquals(photos.size, kept.size)
    }

    @Test fun includeListRestrictsToChosenFolders() {
        val kept = ScanFilter.filterPhotos(photos, setOf("Picture"), emptySet())
        assertEquals(listOf("a1", "a2", "a3", "b1"), kept.map { it.id })
        val onlyNy = ScanFilter.filterPhotos(photos, setOf("Picture/12年纽约行"), emptySet())
        assertEquals(listOf("a1", "a2", "a3"), onlyNy.map { it.id })
    }

    @Test fun excludeListSkipsFolderAndSubfolders() {
        val kept = ScanFilter.filterPhotos(photos, emptySet(), setOf("Picture/12年纽约行"))
        assertEquals(listOf("b1", "c1"), kept.map { it.id })
        // excluding the parent skips everything underneath it too
        val kept2 = ScanFilter.filterPhotos(photos, emptySet(), setOf("Picture"))
        assertEquals(listOf("c1"), kept2.map { it.id })
    }

    @Test fun excludeWinsOverInclude() {
        val kept = ScanFilter.filterPhotos(
            photos,
            includeFolders = setOf("Picture"),
            excludeFolders = setOf("Picture/01年拉斯维加斯"),
        )
        assertEquals(listOf("a1", "a2", "a3"), kept.map { it.id })
    }
}

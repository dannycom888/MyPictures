package com.dannycom888.mypictures.model

/**
 * Pure library logic: grouping, sorting, hidden filtering, favorites.
 * No Android imports here so plain JUnit can cover everything.
 *
 * Read-only by design: nothing in this app edits, moves, renames or
 * removes a photo file. Favorites / hidden state are app-internal
 * marks keyed by stable string ids, stored by the caller.
 */

/** Where a photo came from. */
enum class PhotoSource { MEDIASTORE, SAF }

data class PhotoItem(
    /** Stable unique id: MediaStore content uri, or SAF document uri. */
    val id: String,
    val name: String,
    /** Folder identity key (absolute dir path, or SAF tree path). */
    val folderKey: String,
    val folderName: String,
    /** Human readable folder path shown in the album list. */
    val folderPath: String,
    val dateTakenMillis: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val source: PhotoSource,
    /** True for videos (counted in album totals, shown with a duration badge). */
    val isVideo: Boolean = false,
    /** Video duration in ms; 0 for photos. */
    val durationMillis: Long = 0,
)

data class Album(
    val folderKey: String,
    val name: String,
    val path: String,
    val photos: List<PhotoItem>,
    /** Folder contains a .nomedia marker -> treated as hidden by default. */
    val hasNoMedia: Boolean,
) {
    val count: Int get() = photos.size
    val cover: PhotoItem? get() = photos.maxByOrNull { it.dateTakenMillis } ?: photos.firstOrNull()
    val latestDateMillis: Long get() = photos.maxOfOrNull { it.dateTakenMillis } ?: 0L
}

enum class SortKey { NAME, DATE }

object Library {

    /** Group photos into albums by folderKey, keeping first-seen order of folders. */
    fun groupAlbums(photos: List<PhotoItem>, noMediaFolders: Set<String> = emptySet()): List<Album> {
        val byFolder = LinkedHashMap<String, MutableList<PhotoItem>>()
        for (p in photos) byFolder.getOrPut(p.folderKey) { mutableListOf() }.add(p)
        return byFolder.map { (key, list) ->
            val first = list.first()
            Album(
                folderKey = key,
                name = first.folderName,
                path = first.folderPath,
                photos = list.toList(),
                hasNoMedia = key in noMediaFolders,
            )
        }
    }

    fun sortAlbums(albums: List<Album>, key: SortKey, ascending: Boolean): List<Album> {
        val sorted = when (key) {
            SortKey.NAME -> albums.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            SortKey.DATE -> albums.sortedBy { it.latestDateMillis }
        }
        return if (ascending) sorted else sorted.reversed()
    }

    fun sortPhotos(photos: List<PhotoItem>, key: SortKey, ascending: Boolean): List<PhotoItem> {
        val sorted = when (key) {
            SortKey.NAME -> photos.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            SortKey.DATE -> photos.sortedBy { it.dateTakenMillis }
        }
        return if (ascending) sorted else sorted.reversed()
    }

    /**
     * An album is hidden when the user hid it manually OR its folder has
     * a .nomedia marker. Hidden albums are only returned when
     * [showHidden] is on.
     */
    fun isHidden(album: Album, manuallyHiddenKeys: Set<String>): Boolean =
        album.folderKey in manuallyHiddenKeys || album.hasNoMedia

    fun visibleAlbums(
        albums: List<Album>,
        manuallyHiddenKeys: Set<String>,
        showHidden: Boolean,
    ): List<Album> =
        if (showHidden) albums else albums.filterNot { isHidden(it, manuallyHiddenKeys) }

    /** Toggle one id in a favorites set; returns the new set (input not mutated). */
    fun toggleFavorite(favorites: Set<String>, photoId: String): Set<String> =
        if (photoId in favorites) favorites - photoId else favorites + photoId

    fun favoritePhotos(photos: List<PhotoItem>, favorites: Set<String>): List<PhotoItem> =
        photos.filter { it.id in favorites }
}

/**
 * Scan-scope filtering for the 包含文件夹 / 排除文件夹 settings
 * (QuickPic-style). Pure path logic on the folder path of each item
 * (e.g. "Picture/12年纽约行"): an item is in scope when its folder is,
 * or is under, one of the include folders — an empty include list
 * means "whole device". Exclude folders win over includes. Nothing
 * here touches files; it only filters the in-memory index.
 */
object ScanFilter {

    /** Canonical form for comparison: forward slashes, no trailing slash. */
    fun normalizePath(path: String): String {
        var p = path.trim().replace('\\', '/')
        while (p.contains("//")) p = p.replace("//", "/")
        if (p.length > 1) p = p.trimEnd('/')
        return p
    }

    /** True when [path] equals [folder] or lives anywhere underneath it. */
    fun isUnder(path: String, folder: String): Boolean {
        val p = normalizePath(path)
        val f = normalizePath(folder)
        if (f.isEmpty() || p.isEmpty()) return false
        return p.equals(f, ignoreCase = true) || p.startsWith("$f/", ignoreCase = true)
    }

    fun isIncluded(photoFolderPath: String, includeFolders: Set<String>): Boolean =
        includeFolders.isEmpty() || includeFolders.any { isUnder(photoFolderPath, it) }

    fun isExcluded(photoFolderPath: String, excludeFolders: Set<String>): Boolean =
        excludeFolders.any { isUnder(photoFolderPath, it) }

    fun inScope(
        photoFolderPath: String,
        includeFolders: Set<String>,
        excludeFolders: Set<String>,
    ): Boolean =
        isIncluded(photoFolderPath, includeFolders) && !isExcluded(photoFolderPath, excludeFolders)

    fun filterPhotos(
        photos: List<PhotoItem>,
        includeFolders: Set<String>,
        excludeFolders: Set<String>,
    ): List<PhotoItem> =
        photos.filter { inScope(it.folderPath, includeFolders, excludeFolders) }
}

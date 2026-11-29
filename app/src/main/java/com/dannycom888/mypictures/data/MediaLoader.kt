package com.dannycom888.mypictures.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.dannycom888.mypictures.model.PhotoItem
import com.dannycom888.mypictures.model.PhotoSource
import java.io.File

/**
 * Loads the media index: photos AND videos. MediaStore first (indexed
 * queries — never a per-file scan), plus an optional SAF tree the user
 * picked as an extra root (e.g. the Picture folder on the SD card).
 *
 * Read-only: this class only queries / reads metadata. There is no
 * write, move, rename or removal path anywhere in the app.
 */
object MediaLoader {

    /** Returns merged media items + the set of folder keys containing .nomedia. */
    fun loadMediaStore(context: Context): Pair<List<PhotoItem>, Set<String>> {
        val noMediaFolders = mutableSetOf<String>()
        val images = queryCollection(
            context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false, noMediaFolders,
        )
        val videos = queryCollection(
            context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true, noMediaFolders,
        )
        return (images + videos) to noMediaFolders
    }

    private fun queryCollection(
        context: Context,
        collection: Uri,
        isVideo: Boolean,
        noMediaFolders: MutableSet<String>,
    ): List<PhotoItem> {
        val nameCol0 = MediaStore.MediaColumns.DISPLAY_NAME
        val bucketCol0 = MediaStore.MediaColumns.BUCKET_DISPLAY_NAME
        val dateCol0 = MediaStore.MediaColumns.DATE_TAKEN
        val sizeCol0 = MediaStore.MediaColumns.SIZE
        val wCol0 = MediaStore.MediaColumns.WIDTH
        val hCol0 = MediaStore.MediaColumns.HEIGHT
        val mimeCol0 = MediaStore.MediaColumns.MIME_TYPE
        val pathCol0 = if (Build.VERSION.SDK_INT >= 29) MediaStore.MediaColumns.RELATIVE_PATH
            else MediaStore.MediaColumns.DATA
        val projection = mutableListOf(
            MediaStore.MediaColumns._ID, nameCol0, bucketCol0, dateCol0,
            sizeCol0, wCol0, hCol0, mimeCol0, pathCol0,
        )
        if (isVideo) projection.add(MediaStore.Video.Media.DURATION)

        val out = mutableListOf<PhotoItem>()
        context.contentResolver.query(
            collection, projection.toTypedArray(), null, null,
            "$dateCol0 DESC",
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(nameCol0)
            val bucketCol = cursor.getColumnIndexOrThrow(bucketCol0)
            val dateCol = cursor.getColumnIndexOrThrow(dateCol0)
            val sizeCol = cursor.getColumnIndexOrThrow(sizeCol0)
            val wCol = cursor.getColumnIndexOrThrow(wCol0)
            val hCol = cursor.getColumnIndexOrThrow(hCol0)
            val mimeCol = cursor.getColumnIndexOrThrow(mimeCol0)
            val pathCol = cursor.getColumnIndexOrThrow(pathCol0)
            val durCol = if (isVideo) cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION) else -1
            while (cursor.moveToNext()) {
                val rawPath = cursor.getString(pathCol) ?: ""
                val folderPath = if (Build.VERSION.SDK_INT >= 29) {
                    rawPath.trimEnd('/')
                } else {
                    File(rawPath).parent ?: rawPath
                }
                if (folderPath !in noMediaFolders) {
                    val realDir = resolveRealDir(folderPath)
                    if (realDir != null && File(realDir, ".nomedia").exists()) {
                        noMediaFolders.add(folderPath)
                    }
                }
                out.add(
                    PhotoItem(
                        id = ContentUris.withAppendedId(collection, cursor.getLong(idCol)).toString(),
                        name = cursor.getString(nameCol) ?: "",
                        folderKey = folderPath,
                        folderName = cursor.getString(bucketCol)
                            ?: folderPath.substringAfterLast('/'),
                        folderPath = folderPath,
                        dateTakenMillis = cursor.getLong(dateCol),
                        sizeBytes = cursor.getLong(sizeCol),
                        width = cursor.getInt(wCol),
                        height = cursor.getInt(hCol),
                        mimeType = cursor.getString(mimeCol)
                            ?: if (isVideo) "video/*" else "image/*",
                        source = PhotoSource.MEDIASTORE,
                        isVideo = isVideo,
                        durationMillis = if (isVideo) cursor.getLong(durCol) else 0L,
                    )
                )
            }
        }
        return out
    }

    /** Map a MediaStore relative path like "Picture/12年纽约行" to a real dir if possible. */
    private fun resolveRealDir(relativePath: String): File? {
        val storage = File("/storage")
        val volumes = storage.listFiles() ?: return null
        for (vol in volumes) {
            val dir = File(vol, relativePath)
            if (dir.isDirectory) return dir
        }
        return null
    }

    /** Recursively list image and video files under a user-picked SAF tree. */
    fun loadSafTree(context: Context, treeUriString: String): List<PhotoItem> {
        val root = DocumentFile.fromTreeUri(context, Uri.parse(treeUriString)) ?: return emptyList()
        val out = mutableListOf<PhotoItem>()
        fun walk(dir: DocumentFile, pathParts: List<String>) {
            for (child in dir.listFiles()) {
                if (child.isDirectory) {
                    walk(child, pathParts + (child.name ?: ""))
                } else if (child.isFile) {
                    val mime = child.type ?: ""
                    val isVideo = mime.startsWith("video/")
                    if (!isVideo && !mime.startsWith("image/")) continue
                    out.add(
                        PhotoItem(
                            id = child.uri.toString(),
                            name = child.name ?: "",
                            folderKey = "saf:" + pathParts.joinToString("/"),
                            folderName = pathParts.lastOrNull() ?: root.name ?: "",
                            folderPath = pathParts.joinToString("/"),
                            dateTakenMillis = child.lastModified(),
                            sizeBytes = child.length(),
                            width = 0,
                            height = 0,
                            mimeType = mime.ifEmpty { if (isVideo) "video/*" else "image/*" },
                            source = PhotoSource.SAF,
                            isVideo = isVideo,
                            durationMillis = 0L, // SAF exposes no duration metadata
                        )
                    )
                }
            }
        }
        walk(root, listOf(root.name ?: ""))
        return out
    }
}

/** Process-wide in-memory snapshot so activities don't re-query MediaStore. */
object PhotoCache {
    @Volatile var allPhotos: List<PhotoItem> = emptyList()
    @Volatile var noMediaFolders: Set<String> = emptySet()
    @Volatile var loaded: Boolean = false

    fun ensureLoaded(context: Context, prefs: Prefs) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val (ms, noMedia) = MediaLoader.loadMediaStore(context)
            val saf = prefs.safRootUri?.let {
                runCatching { MediaLoader.loadSafTree(context, it) }.getOrDefault(emptyList())
            } ?: emptyList()
            val safKeys = saf.map { it.id }.toSet()
            allPhotos = ms.filterNot { it.id in safKeys } + saf
            noMediaFolders = noMedia
            loaded = true
        }
    }
}

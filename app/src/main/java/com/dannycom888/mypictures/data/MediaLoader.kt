package com.dannycom888.mypictures.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.dannycom888.mypictures.model.PhotoItem
import com.dannycom888.mypictures.model.PhotoSource
import com.dannycom888.mypictures.model.ScanFilter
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

/**
 * The plain folder path a SAF tree corresponds to, derived from its
 * document id ("primary:Picture/旅行" -> "Picture/旅行",
 * "1DAF-71C4:Picture" -> "Picture"). This is the form the scan-scope
 * filter matches MediaStore folder paths against.
 */
fun treeFilterPath(treeUri: Uri): String {
    val docId = DocumentsContract.getTreeDocumentId(treeUri)
    val path = docId.substringAfter(':', docId).trim('/')
    return path.ifEmpty { docId }
}

/** Process-wide in-memory snapshot so activities don't re-query MediaStore. */
object PhotoCache {
    @Volatile var allPhotos: List<PhotoItem> = emptyList()
    /** Same snapshot before scan-scope filtering; the folder-list pages
     *  pick from this so folders outside the current scope stay addable. */
    @Volatile var allPhotosUnfiltered: List<PhotoItem> = emptyList()
    @Volatile var noMediaFolders: Set<String> = emptySet()
    @Volatile var loaded: Boolean = false

    fun ensureLoaded(context: Context, prefs: Prefs) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            // Migrate the v1.0.0 single SAF root into the include list.
            prefs.safRootUri?.let { legacy ->
                runCatching {
                    val uri = Uri.parse(legacy)
                    val entry = TreeRef.encode(legacy, treeFilterPath(uri))
                    if (prefs.includeTrees.none { TreeRef.decode(it)?.uriString == legacy }) {
                        prefs.includeTrees = prefs.includeTrees + entry
                    }
                }
                prefs.safRootUri = null
            }

            val (ms, noMedia) = MediaLoader.loadMediaStore(context)

            // SAF trees are only loaded for include entries; their items
            // cover folders MediaStore may not index (e.g. SD card).
            val includeTreeRefs = prefs.includeTrees.mapNotNull { TreeRef.decode(it) }
            val safAll = includeTreeRefs.flatMap { ref ->
                runCatching { MediaLoader.loadSafTree(context, ref.uriString) }
                    .getOrDefault(emptyList())
            }
            val msIds = ms.map { it.id }.toSet()
            val saf = safAll.filterNot { it.id in msIds }.distinctBy { it.id }
            val merged = ms + saf

            // Scan scope: 包含文件夹 (empty = whole device) minus 排除文件夹.
            val includePaths = prefs.includeFolders + includeTreeRefs.map { it.filterPath }
            val excludePaths = prefs.excludeFolders +
                prefs.excludeTrees.mapNotNull { TreeRef.decode(it)?.filterPath }
            allPhotosUnfiltered = merged
            allPhotos = ScanFilter.filterPhotos(merged, includePaths, excludePaths)
            noMediaFolders = noMedia
            loaded = true
        }
    }
}

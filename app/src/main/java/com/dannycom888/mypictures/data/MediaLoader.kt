package com.dannycom888.mypictures.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.dannycom888.mypictures.model.Library
import com.dannycom888.mypictures.model.PhotoItem
import com.dannycom888.mypictures.model.PhotoSource
import com.dannycom888.mypictures.model.ScanFilter
import java.io.File
import java.security.MessageDigest
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONObject

/**
 * Loads the media index: photos AND videos. MediaStore first (indexed
 * queries — never a per-file scan), plus optional SAF trees the user
 * picked as extra roots (e.g. the Picture folder on the SD card).
 *
 * Read-only with respect to the user's media: this class only queries /
 * reads metadata of photo and video files. There is no write, move,
 * rename or removal path for media anywhere in the app. (The only file
 * writes are the app's own scan-result cache inside its private
 * sandbox — see [SafDiskCache].)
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
        val modCol0 = MediaStore.MediaColumns.DATE_MODIFIED
        val sizeCol0 = MediaStore.MediaColumns.SIZE
        val wCol0 = MediaStore.MediaColumns.WIDTH
        val hCol0 = MediaStore.MediaColumns.HEIGHT
        val mimeCol0 = MediaStore.MediaColumns.MIME_TYPE
        val pathCol0 = if (Build.VERSION.SDK_INT >= 29) MediaStore.MediaColumns.RELATIVE_PATH
            else MediaStore.MediaColumns.DATA
        val projection = mutableListOf(
            MediaStore.MediaColumns._ID, nameCol0, bucketCol0, dateCol0, modCol0,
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
            val modCol = cursor.getColumnIndexOrThrow(modCol0)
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
                        // DATE_MODIFIED is in seconds; DATE_TAKEN is often 0
                        // for copied/downloaded files, so fall back to it.
                        dateTakenMillis = Library.effectiveDateMillis(
                            cursor.getLong(dateCol),
                            if (cursor.isNull(modCol)) 0L else cursor.getLong(modCol) * 1000L,
                        ),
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

    /**
     * List image and video files under a user-picked SAF tree.
     *
     * v1.0.4: enumerates with DocumentsContract child-document queries —
     * one bulk cursor per directory — instead of DocumentFile, whose
     * per-file IPC round trips made large SD-card trees take minutes.
     * Folder paths use the same volume-relative form as MediaStore
     * RELATIVE_PATH ("Picture/26年费城", no "saf:" prefix) so the two
     * sources share folder keys and merge cleanly (see
     * [Library.mergeSources]).
     */
    fun loadSafTree(context: Context, treeUriString: String): List<PhotoItem> {
        val treeUri = Uri.parse(treeUriString)
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }
            .getOrNull() ?: return emptyList()
        // Path of the picked root inside its volume: "primary:Picture/旅行"
        // -> "Picture/旅行"; a whole-volume pick ("1DAF-71C4:") -> "".
        val rootPath = rootDocId.substringAfter(':', "").trim('/')
        val rootName = rootPath.substringAfterLast('/')
            .ifEmpty { queryRootName(context, treeUri, rootDocId) }
            .ifEmpty { rootDocId.substringBefore(':') }
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val out = mutableListOf<PhotoItem>()
        // (document id, volume-relative folder path) pairs still to enumerate.
        val pending = ArrayDeque<Pair<String, String>>()
        pending.addLast(rootDocId to rootPath)
        while (pending.isNotEmpty()) {
            val (parentId, parentPath) = pending.removeLast()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idCol) ?: continue
                    val name = cursor.getString(nameCol) ?: continue
                    val mime = cursor.getString(mimeCol) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        val childPath = if (parentPath.isEmpty()) name else "$parentPath/$name"
                        pending.addLast(docId to childPath)
                    } else {
                        val isVideo = mime.startsWith("video/")
                        if (!isVideo && !mime.startsWith("image/")) continue
                        out.add(
                            PhotoItem(
                                id = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId).toString(),
                                name = name,
                                folderKey = parentPath,
                                folderName = parentPath.substringAfterLast('/').ifEmpty { rootName },
                                folderPath = parentPath,
                                dateTakenMillis = if (cursor.isNull(modCol)) 0L else cursor.getLong(modCol),
                                sizeBytes = if (cursor.isNull(sizeCol)) 0L else cursor.getLong(sizeCol),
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
        }
        return out
    }

    /** Display name of a tree root document (used for whole-volume picks). */
    private fun queryRootName(context: Context, treeUri: Uri, rootDocId: String): String {
        val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
        return runCatching {
            context.contentResolver.query(
                uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: ""
    }
}

/**
 * On-disk cache of SAF tree scan results: one JSON file per picked tree
 * inside the app's private files dir, keyed by a hash of the tree uri.
 * A cold start merges the cached SAF items instantly instead of
 * re-walking the tree; a background rescan then validates the cache
 * and refreshes it when the tree changed. This stores only metadata
 * the app collected itself — never photo data — and writes nothing
 * outside the app sandbox.
 */
object SafDiskCache {

    private const val DIR = "saf_cache"

    private fun fileFor(context: Context, treeUriString: String): File {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(treeUriString.toByteArray(Charsets.UTF_8))
        val key = digest.joinToString("") { "%02x".format(it) }
        return File(dir, "$key.json")
    }

    /** Cached items for one tree, or null when no cache exists / is unreadable. */
    fun read(context: Context, treeUriString: String): List<PhotoItem>? {
        val file = fileFor(context, treeUriString)
        if (!file.isFile) return null
        return runCatching {
            val array = JSONArray(file.readText(Charsets.UTF_8))
            val out = ArrayList<PhotoItem>(array.length())
            for (i in 0 until array.length()) {
                val o = array.getJSONObject(i)
                val folderPath = o.getString("folderPath")
                out.add(
                    PhotoItem(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        folderKey = folderPath,
                        folderName = o.getString("folderName"),
                        folderPath = folderPath,
                        dateTakenMillis = o.optLong("date"),
                        sizeBytes = o.optLong("size"),
                        width = 0,
                        height = 0,
                        mimeType = o.optString("mime"),
                        source = PhotoSource.SAF,
                        isVideo = o.optBoolean("video"),
                        durationMillis = 0L,
                    )
                )
            }
            out
        }.getOrNull()
    }

    fun write(context: Context, treeUriString: String, items: List<PhotoItem>) {
        runCatching {
            val array = JSONArray()
            for (item in items) {
                array.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("name", item.name)
                        .put("folderPath", item.folderPath)
                        .put("folderName", item.folderName)
                        .put("date", item.dateTakenMillis)
                        .put("size", item.sizeBytes)
                        .put("mime", item.mimeType)
                        .put("video", item.isVideo)
                )
            }
            val text = array.toString()
            val file = fileFor(context, treeUriString)
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text, Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                file.writeText(text, Charsets.UTF_8)
                tmp.delete()
            }
        }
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

/**
 * Process-wide snapshot so activities don't re-query MediaStore.
 *
 * v1.0.4 phased loading (fix for the "endless spinner on open" bug —
 * the home page used to wait for the full MediaStore + SAF walk):
 * [ensureLoaded] publishes the MediaStore index (plus any disk-cached
 * SAF items) and flips [loaded] immediately; the SAF trees are then
 * rescanned on a background thread and merged in when done, with
 * [onSafMerged] notifying the UI if the data actually changed.
 */
object PhotoCache {
    @Volatile var allPhotos: List<PhotoItem> = emptyList()
    /** Same snapshot before scan-scope filtering; the folder-list pages
     *  pick from this so folders outside the current scope stay addable. */
    @Volatile var allPhotosUnfiltered: List<PhotoItem> = emptyList()
    @Volatile var noMediaFolders: Set<String> = emptySet()
    /** True once the MediaStore phase has published data — UI is usable. */
    @Volatile var loaded: Boolean = false
    /** True while the background SAF (re)scan is running. */
    @Volatile var safLoading: Boolean = false
    /** True once a fresh SAF scan has been merged in this process. */
    @Volatile var safLoaded: Boolean = false
    /** Invoked on a background thread when a SAF merge changed the data. */
    @Volatile var onSafMerged: (() -> Unit)? = null

    @Volatile private var generation: Int = 0
    @Volatile private var mediaStoreItems: List<PhotoItem> = emptyList()
    @Volatile private var safItems: List<PhotoItem> = emptyList()

    /** Called by the folder-list pages after the scan scope changes. */
    fun invalidate() {
        synchronized(this) {
            generation++
            loaded = false
            safLoaded = false
            safLoading = false
        }
    }

    fun ensureLoaded(context: Context, prefs: Prefs) {
        if (loaded) return
        val appContext = context.applicationContext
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

            // Phase 1: MediaStore only — seconds. Publish right away so
            // the home page shows albums instead of spinning.
            val (ms, noMedia) = MediaLoader.loadMediaStore(appContext)
            mediaStoreItems = ms
            noMediaFolders = noMedia

            // SAF trees are only loaded for include entries; their items
            // cover folders MediaStore may not index (e.g. SD card).
            // Phase 1 merges the on-disk cache of previous scans, which
            // is instant; phase 2 (below) rescans in the background.
            val includeTreeRefs = prefs.includeTrees.mapNotNull { TreeRef.decode(it) }
            safItems = includeTreeRefs.flatMap { ref ->
                SafDiskCache.read(appContext, ref.uriString) ?: emptyList()
            }
            publishLocked(prefs, includeTreeRefs)
            loaded = true

            if (includeTreeRefs.isEmpty()) {
                safLoaded = true
            } else if (!safLoaded) {
                safLoading = true
                startSafRescanLocked(appContext, prefs, includeTreeRefs, generation)
            }
        }
    }

    /** Phase 2: fresh SAF scan on a background thread; merges + notifies on change. */
    private fun startSafRescanLocked(
        appContext: Context,
        prefs: Prefs,
        refs: List<TreeRef>,
        gen: Int,
    ) {
        thread(name = "saf-rescan") {
            val fresh = ArrayList<PhotoItem>()
            for (ref in refs) {
                val items = runCatching { MediaLoader.loadSafTree(appContext, ref.uriString) }
                    .getOrDefault(emptyList())
                SafDiskCache.write(appContext, ref.uriString, items)
                fresh.addAll(items)
            }
            var changed = false
            synchronized(this) {
                // A scope change bumps the generation; a stale scan must
                // not publish over the newer snapshot.
                if (gen == generation) {
                    changed = fresh != safItems
                    if (changed) {
                        safItems = fresh
                        publishLocked(prefs, refs)
                    }
                    safLoading = false
                    safLoaded = true
                }
            }
            if (changed) onSafMerged?.invoke()
        }
    }

    /** Merge the two sources, apply the scan scope, and publish. Lock must be held. */
    private fun publishLocked(prefs: Prefs, includeTreeRefs: List<TreeRef>) {
        val merged = Library.mergeSources(mediaStoreItems, safItems)
        // Scan scope: 包含文件夹 (empty = whole device) minus 排除文件夹.
        val includePaths = prefs.includeFolders + includeTreeRefs.map { it.filterPath }
        val excludePaths = prefs.excludeFolders +
            prefs.excludeTrees.mapNotNull { TreeRef.decode(it)?.filterPath }
        allPhotosUnfiltered = merged
        allPhotos = ScanFilter.filterPhotos(merged, includePaths, excludePaths)
    }
}

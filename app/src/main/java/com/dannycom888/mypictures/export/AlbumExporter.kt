package com.dannycom888.mypictures.export

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.dannycom888.mypictures.model.ExportLogic
import com.dannycom888.mypictures.model.PhotoItem
import java.io.InputStream
import java.io.OutputStream

/**
 * Chunked stream copy shared by the viewer's single-file
 * 「保存到网盘」 and the album export. Sources are opened through the
 * ContentResolver, so MediaStore content uris and SAF document uris
 * (the two id forms a [PhotoItem] carries) both work unchanged.
 * Read-only on the source side: bytes flow out, nothing is written
 * back to an original photo.
 */
internal object ByteCopy {

    enum class Result { DONE, FAILED, ABORTED }

    fun copy(
        resolver: ContentResolver,
        source: Uri,
        dest: Uri,
        isCancelled: () -> Boolean,
    ): Result = try {
        resolver.openInputStream(source)?.use { input ->
            resolver.openOutputStream(dest, "w")?.use { output ->
                transfer(input, output, isCancelled)
            } ?: Result.FAILED
        } ?: Result.FAILED
    } catch (e: Exception) {
        Result.FAILED
    }

    private fun transfer(
        input: InputStream,
        output: OutputStream,
        isCancelled: () -> Boolean,
    ): Result {
        val buffer = ByteArray(128 * 1024)
        while (true) {
            if (isCancelled()) return Result.ABORTED
            val read = input.read(buffer)
            if (read < 0) return Result.DONE
            if (read > 0) output.write(buffer, 0, read)
        }
    }
}

/**
 * Album export engine (v1.0.14 「导出到网盘」): copies a whole album
 * into a same-named subfolder of a user-picked SAF tree, in display
 * order, on the caller's background thread.
 *
 * - The subfolder is created when missing and reused when present.
 * - A name that already exists in the subfolder is SKIPPED, never
 *   overwritten ([ExportLogic.decide]); successfully copied names
 *   join the existing set, so a same-name duplicate later in the
 *   same album is skipped instead of replacing the fresh copy.
 * - [cancel] is cooperative: the loop stops between items and the
 *   chunk copy aborts mid-file; a partial target left by an aborted
 *   or failed copy is removed again, so it is not mistaken for a
 *   finished copy (and skipped) on the next run. Files that copied
 *   completely always stay.
 */
class AlbumExporter(context: Context) {

    private val appContext: Context = context.applicationContext
    private val resolver: ContentResolver = appContext.contentResolver

    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
    }

    /**
     * Run the export synchronously (call from a background thread).
     * [onProgress] fires after every processed item with
     * (done, total), also on that same background thread.
     */
    fun export(
        albumName: String,
        items: List<PhotoItem>,
        treeUri: Uri,
        onProgress: (done: Int, total: Int) -> Unit,
    ): ExportLogic.Tally {
        var tally = ExportLogic.Tally()
        if (items.isEmpty()) return tally
        val root = DocumentFile.fromTreeUri(appContext, treeUri)
        val folder = root?.let { findOrCreateSubfolder(it, albumName) }
            ?: return ExportLogic.Tally(failed = items.size)
        val existingNames = folder.listFiles()
            .mapNotNull { if (it.isFile) it.name else null }
            .toMutableSet()
        for (item in items) {
            if (cancelled) break
            when (ExportLogic.decide(item.name, existingNames)) {
                ExportLogic.Decision.SKIP_EXISTS ->
                    tally = tally.record(ExportLogic.Decision.SKIP_EXISTS)
                ExportLogic.Decision.COPY -> when (copyOne(folder, item)) {
                    ByteCopy.Result.DONE -> {
                        existingNames.add(item.name)
                        tally = tally.record(ExportLogic.Decision.COPY)
                    }
                    // Cancelled mid-file: the partial copy was already
                    // removed; the item counts as neither copied,
                    // skipped nor failed.
                    ByteCopy.Result.ABORTED -> return tally
                    ByteCopy.Result.FAILED -> tally = tally.recordFailure()
                }
            }
            onProgress(tally.done, items.size)
        }
        return tally
    }

    /** The album's subfolder inside the picked tree: reuse or create. */
    private fun findOrCreateSubfolder(root: DocumentFile, name: String): DocumentFile? {
        val found = root.findFile(name)
        return when {
            found != null && found.isDirectory -> found
            found == null -> root.createDirectory(name)
            // A plain file with the album's name blocks the subfolder.
            else -> null
        }
    }

    private fun copyOne(folder: DocumentFile, item: PhotoItem): ByteCopy.Result {
        val target = folder.createFile(
            item.mimeType.ifBlank { "application/octet-stream" },
            item.name,
        ) ?: return ByteCopy.Result.FAILED
        val result = ByteCopy.copy(resolver, Uri.parse(item.id), target.uri) { cancelled }
        if (result != ByteCopy.Result.DONE) {
            // Drop the partial file we just created; a later run must
            // retry this item, not skip it as if it had finished.
            runCatching { target.delete() }
        }
        return result
    }
}

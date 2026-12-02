package com.dannycom888.mypictures.ui

import android.net.Uri
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.dannycom888.mypictures.R
import com.dannycom888.mypictures.export.AlbumExporter
import com.dannycom888.mypictures.model.ExportLogic
import com.dannycom888.mypictures.model.PhotoItem
import kotlin.concurrent.thread

/**
 * Glue between an activity and [AlbumExporter] for 「导出到网盘」
 * (v1.0.14), shared by the album page menu and the home long-press
 * menu. The hosting activity owns the OpenDocumentTree launcher
 * (activity-result registration must live on the activity): it calls
 * [begin] before launching the picker and forwards the picked uri to
 * [onTreePicked].
 *
 * The copy runs on a background thread; a progress dialog shows
 * done/total and can cancel (already-copied files stay). When the run
 * ends — completed or cancelled — a summary dialog reports
 * copied/skipped/failed. [onDestroy] cancels the run and drops the
 * dialogs, so a destroyed activity is never touched again.
 */
class AlbumExportHelper(private val activity: AppCompatActivity) {

    private var pendingName: String? = null
    private var pendingItems: List<PhotoItem> = emptyList()

    private var exporter: AlbumExporter? = null
    private var progressDialog: AlertDialog? = null
    private var progressBar: ProgressBar? = null
    private var progressLabel: TextView? = null

    /** Stash the album about to be exported; call before launching the tree picker. */
    fun begin(albumName: String, items: List<PhotoItem>) {
        pendingName = albumName
        pendingItems = items
    }

    /** Forward the tree picker's result (null when the user backed out). */
    fun onTreePicked(treeUri: Uri?) {
        val name = pendingName
        val items = pendingItems
        pendingName = null
        pendingItems = emptyList()
        if (treeUri == null || name == null || items.isEmpty()) return
        runExport(name, items, treeUri)
    }

    /** Cancel any running export and dismiss its dialog. Call from Activity.onDestroy. */
    fun onDestroy() {
        exporter?.cancel()
        progressDialog?.dismiss()
        progressDialog = null
    }

    private fun runExport(name: String, items: List<PhotoItem>, treeUri: Uri) {
        val exp = AlbumExporter(activity)
        exporter = exp
        showProgress(items.size)
        thread(name = "album-export") {
            val tally = exp.export(name, items, treeUri) { done, total ->
                activity.runOnUiThread { updateProgress(done, total) }
            }
            activity.runOnUiThread {
                progressDialog?.dismiss()
                progressDialog = null
                if (!activity.isFinishing && !activity.isDestroyed) {
                    showSummary(tally)
                }
            }
        }
    }

    private fun showProgress(total: Int) {
        val density = activity.resources.displayMetrics.density
        val padH = (24 * density).toInt()
        val padV = (12 * density).toInt()
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, 0)
        }
        progressLabel = TextView(activity).apply {
            text = activity.getString(R.string.export_progress_count, 0, total)
        }
        progressBar = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = total
            progress = 0
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = padV }
        }
        container.addView(progressLabel)
        container.addView(progressBar)
        progressDialog = AlertDialog.Builder(activity)
            .setTitle(R.string.export_to_cloud)
            .setView(container)
            .setNegativeButton(R.string.cancel) { _, _ -> exporter?.cancel() }
            .create()
        progressDialog?.setOnCancelListener { exporter?.cancel() }
        progressDialog?.show()
    }

    private fun updateProgress(done: Int, total: Int) {
        // The dialog may already be gone (cancel pressed); progress
        // for a dismissed dialog is simply dropped.
        if (progressDialog?.isShowing != true) return
        progressBar?.progress = done
        progressLabel?.text = activity.getString(R.string.export_progress_count, done, total)
    }

    private fun showSummary(tally: ExportLogic.Tally) {
        AlertDialog.Builder(activity)
            .setTitle(R.string.export_summary_title)
            .setMessage(
                activity.getString(
                    R.string.export_summary,
                    tally.copied, tally.skipped, tally.failed,
                )
            )
            .setPositiveButton(R.string.ok_label, null)
            .show()
    }
}

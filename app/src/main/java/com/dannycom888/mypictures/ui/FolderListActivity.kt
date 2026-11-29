package com.dannycom888.mypictures.ui

import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.dannycom888.mypictures.R
import com.dannycom888.mypictures.data.PhotoCache
import com.dannycom888.mypictures.data.Prefs
import com.dannycom888.mypictures.data.TreeRef
import com.dannycom888.mypictures.data.treeFilterPath
import kotlin.concurrent.thread

/**
 * Folder list page for 设置 → 浏览 → 包含文件夹 / 排除文件夹.
 *
 * Entries are plain folder paths (picked from the scanned albums) or
 * SAF tree references (picked with the system folder picker, persisted
 * read permission). Editing this list only changes app configuration
 * in SharedPreferences — it never creates, moves or removes a file.
 */
class FolderListActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_MODE = "mode"
        const val MODE_INCLUDE = "include"
        const val MODE_EXCLUDE = "exclude"
    }

    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout
    private var includeMode: Boolean = true

    private val pickTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (e: SecurityException) { /* usable this session at least */ }
            val path = runCatching { treeFilterPath(uri) }.getOrDefault("")
            if (path.isEmpty()) {
                Toast.makeText(this, R.string.folder_unrecognized, Toast.LENGTH_SHORT).show()
            } else {
                val entry = TreeRef.encode(uri.toString(), path)
                val current = treeEntries()
                if (current.none { TreeRef.decode(it)?.uriString == uri.toString() }) {
                    saveTreeEntries(current + entry)
                }
                markDirtyAndRebuild()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_folder_list)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        includeMode = intent.getStringExtra(EXTRA_MODE) != MODE_EXCLUDE
        title = getString(if (includeMode) R.string.include_folders else R.string.exclude_folders)
        prefs = Prefs(this)
        container = findViewById(R.id.folderListContainer)
        build()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    // ---------- stored entries ----------

    private fun pathEntries(): Set<String> =
        if (includeMode) prefs.includeFolders else prefs.excludeFolders

    private fun savePathEntries(value: Set<String>) {
        if (includeMode) prefs.includeFolders = value else prefs.excludeFolders = value
    }

    private fun treeEntries(): Set<String> =
        if (includeMode) prefs.includeTrees else prefs.excludeTrees

    private fun saveTreeEntries(value: Set<String>) {
        if (includeMode) prefs.includeTrees = value else prefs.excludeTrees = value
    }

    private fun markDirtyAndRebuild() {
        PhotoCache.invalidate() // main page rescans with the new scope
        build()
    }

    // ---------- UI ----------

    private fun build() {
        container.removeAllViews()

        val note = TextView(this).apply {
            text = getString(
                if (includeMode) R.string.include_folders_sub else R.string.exclude_folders_sub
            )
            textSize = 13f
            setTextColor(0xFF777777.toInt())
            setPadding(16, 12, 16, 4)
        }
        container.addView(note)

        val addButton = Button(this).apply {
            text = getString(R.string.add_folder)
            setOnClickListener { showAddDialog() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { setMargins(16, 12, 16, 12) }
        }
        container.addView(addButton)

        val paths = pathEntries().sorted()
        val trees = treeEntries().mapNotNull { TreeRef.decode(it) }
            .sortedBy { it.filterPath }

        if (paths.isEmpty() && trees.isEmpty()) {
            container.addView(TextView(this).apply {
                text = getString(if (includeMode) R.string.empty_include else R.string.empty_exclude)
                textSize = 14f
                setTextColor(0xFF999999.toInt())
                setPadding(16, 16, 16, 16)
            })
            return
        }

        for (path in paths) {
            entryRow(
                name = path.substringAfterLast('/').ifEmpty { path },
                detail = path,
                onRemove = {
                    savePathEntries(pathEntries() - path)
                    markDirtyAndRebuild()
                },
            )
        }
        for (ref in trees) {
            entryRow(
                name = ref.filterPath.substringAfterLast('/').ifEmpty { ref.filterPath },
                detail = getString(R.string.system_picker_suffix, ref.filterPath),
                onRemove = {
                    saveTreeEntries(treeEntries() - TreeRef.encode(ref.uriString, ref.filterPath))
                    markDirtyAndRebuild()
                },
            )
        }
    }

    private fun entryRow(name: String, detail: String, onRemove: () -> Unit) {
        val rowLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 12, 8, 12)
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        texts.addView(TextView(this).apply {
            text = name; textSize = 16f; setTypeface(typeface, Typeface.BOLD)
        })
        texts.addView(TextView(this).apply {
            text = detail; textSize = 12f; setTextColor(0xFF777777.toInt())
        })
        rowLayout.addView(texts)
        rowLayout.addView(Button(this).apply {
            text = getString(R.string.remove)
            setOnClickListener {
                AlertDialog.Builder(this@FolderListActivity)
                    .setMessage(getString(R.string.remove_folder_message, name))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.remove) { _, _ -> onRemove() }
                    .show()
            }
        })
        container.addView(rowLayout)
    }

    private fun showAddDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.add_folder_title)
            .setItems(resources.getStringArray(R.array.add_folder_options)) { _, which ->
                if (which == 0) pickFromScannedAlbums() else pickTreeLauncher.launch(null)
            }
            .show()
    }

    private fun pickFromScannedAlbums() {
        if (!PhotoCache.loaded) {
            Toast.makeText(this, R.string.scanning_wait, Toast.LENGTH_SHORT).show()
            thread(name = "folderlist-prescan") {
                runCatching { PhotoCache.ensureLoaded(applicationContext, prefs) }
            }
            return
        }
        val folders = PhotoCache.allPhotosUnfiltered
            .map { it.folderPath }
            .distinct()
            .sorted()
        if (folders.isEmpty()) {
            Toast.makeText(this, R.string.no_folders_yet, Toast.LENGTH_SHORT).show()
            return
        }
        val already = pathEntries()
        val choices = folders.filterNot { it in already }
        if (choices.isEmpty()) {
            Toast.makeText(this, R.string.all_folders_in_list, Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.select_folder_title)
            .setItems(choices.toTypedArray()) { _, which ->
                savePathEntries(pathEntries() + choices[which])
                markDirtyAndRebuild()
            }
            .show()
    }
}

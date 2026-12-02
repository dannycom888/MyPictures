package com.dannycom888.mypictures.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.dannycom888.mypictures.R
import com.dannycom888.mypictures.data.PhotoCache
import com.dannycom888.mypictures.data.Prefs
import com.dannycom888.mypictures.model.Album
import com.dannycom888.mypictures.model.Library
import kotlin.concurrent.thread

/**
 * Home: album list grouped by folder (QuickPic style), top to bottom
 * just the albums; menu = 模式 / 排序 / 添加 / 显示隐藏项 / 设置.
 * Long-press an album to hide / unhide it (app-internal mark only)
 * or export the whole album to a user-picked cloud-drive folder.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        // Long-press popup item ids (titles are localized, so dispatch on id).
        private const val ID_HIDE_ALBUM = 1
        private const val ID_EXPORT_ALBUM = 2
    }

    private lateinit var prefs: Prefs
    private lateinit var recycler: RecyclerView
    private lateinit var adapter: AlbumAdapter
    private lateinit var glassTitle: GlassTextView
    private var albums: List<Album> = emptyList()

    /** 「导出到网盘」 glue (progress dialog + background copy). */
    private lateinit var exportHelper: AlbumExportHelper

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { loadLibrary() }

    private val exportTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? -> exportHelper.onTreePicked(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        exportHelper = AlbumExportHelper(this)
        // Default UI language is Chinese until the user picks one in the
        // language menu; AppCompat persists the choice across restarts.
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("zh"))
        }
        setContentView(R.layout.activity_main)
        glassTitle = GlassBar.install(this)
        glassTitle.text = getString(R.string.app_name)
        prefs = Prefs(this)
        recycler = findViewById(R.id.albumList)
        adapter = AlbumAdapter(
            onClick = { album ->
                startActivity(
                    Intent(this, AlbumActivity::class.java)
                        .putExtra(AlbumActivity.EXTRA_FOLDER_KEY, album.folderKey)
                        .putExtra(AlbumActivity.EXTRA_TITLE, album.name)
                )
            },
            onLongClick = { album, anchor -> showHideMenu(album, anchor) },
        )
        recycler.adapter = adapter
        applyHomeMode()

        findViewById<View>(R.id.guidePick).setOnClickListener { openIncludeFolders() }
        findViewById<View>(R.id.guideDismiss).setOnClickListener {
            prefs.scanGuideDismissed = true
            updateGuideCard()
        }

        ensurePermissionThenLoad()
    }

    override fun onResume() {
        super.onResume()
        // When the background SAF scan merges new items, refresh once and
        // drop the "scanning" hint. Cleared again in onPause.
        PhotoCache.onSafMerged = {
            runOnUiThread {
                if (!isFinishing) {
                    refresh()
                    updateSafHint()
                }
            }
        }
        if (PhotoCache.loaded) {
            refresh()
        } else if (hasReadPermission()) {
            // Scan scope changed on a folder-list page: rescan.
            loadLibrary()
        }
        updateSafHint()
    }

    override fun onPause() {
        PhotoCache.onSafMerged = null
        super.onPause()
    }

    /** Small bottom hint shown while picked folders rescan in the background. */
    private fun updateSafHint() {
        findViewById<View>(R.id.safHint).visibility =
            if (PhotoCache.safLoading) View.VISIBLE else View.GONE
    }

    private fun hasReadPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            granted(Manifest.permission.READ_MEDIA_IMAGES) || granted(Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            granted(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    private fun openIncludeFolders() {
        startActivity(
            Intent(this, FolderListActivity::class.java)
                .putExtra(FolderListActivity.EXTRA_MODE, FolderListActivity.MODE_INCLUDE)
        )
    }

    /** First-run guide: shown while no include folder is set, until dismissed. */
    private fun updateGuideCard() {
        val show = !prefs.scanGuideDismissed &&
            prefs.includeFolders.isEmpty() && prefs.includeTrees.isEmpty()
        findViewById<View>(R.id.guideCard).visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun ensurePermissionThenLoad() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= 33) {
            if (!granted(Manifest.permission.READ_MEDIA_IMAGES)) needed.add(Manifest.permission.READ_MEDIA_IMAGES)
            if (!granted(Manifest.permission.READ_MEDIA_VIDEO)) needed.add(Manifest.permission.READ_MEDIA_VIDEO)
        } else {
            if (!granted(Manifest.permission.READ_EXTERNAL_STORAGE)) needed.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        if (needed.isEmpty()) loadLibrary() else permissionLauncher.launch(needed.toTypedArray())
    }

    private fun granted(p: String): Boolean =
        ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun loadLibrary() {
        findViewById<View>(R.id.loading).visibility = View.VISIBLE
        thread(name = "load-library") {
            runCatching { PhotoCache.ensureLoaded(applicationContext, prefs) }
            runOnUiThread {
                findViewById<View>(R.id.loading).visibility = View.GONE
                refresh()
            }
        }
    }

    private fun refresh() {
        val all = Library.groupAlbums(PhotoCache.allPhotos, PhotoCache.noMediaFolders)
        albums = Library.visibleAlbums(all, prefs.hiddenAlbums, prefs.showHidden)
            .let { Library.sortAlbums(it, prefs.albumSortKey, prefs.albumSortAscending) }
        adapter.submit(albums, prefs.homeMode == "grid")
        findViewById<View>(R.id.emptyText).visibility =
            if (albums.isEmpty()) View.VISIBLE else View.GONE
        updateGuideCard()
        updateSafHint()
        invalidateOptionsMenu()
    }

    /** Hairline divider between album rows, list mode only. */
    private var listDivider: DividerItemDecoration? = null

    private fun applyHomeMode() {
        val isGrid = prefs.homeMode == "grid"
        recycler.layoutManager = if (isGrid) {
            GridLayoutManager(this, 2)
        } else {
            LinearLayoutManager(this)
        }
        listDivider?.let { recycler.removeItemDecoration(it) }
        listDivider = null
        if (!isGrid) {
            val divider = DividerItemDecoration(this, DividerItemDecoration.VERTICAL)
            ContextCompat.getDrawable(this, R.drawable.divider_hairline)?.let { divider.setDrawable(it) }
            recycler.addItemDecoration(divider)
            listDivider = divider
        }
    }

    private fun showHideMenu(album: Album, anchor: View) {
        val hidden = Library.isHidden(album, prefs.hiddenAlbums)
        val popup = PopupMenu(this, anchor)
        popup.menu.add(
            0, ID_HIDE_ALBUM, 0,
            if (hidden) R.string.unhide_album else R.string.hide_album,
        )
        popup.menu.add(0, ID_EXPORT_ALBUM, 1, R.string.export_to_cloud)
        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                ID_HIDE_ALBUM -> {
                    val set = prefs.hiddenAlbums.toMutableSet()
                    if (hidden) set.remove(album.folderKey) else set.add(album.folderKey)
                    prefs.hiddenAlbums = set
                    refresh()
                }
                ID_EXPORT_ALBUM -> {
                    exportHelper.begin(album.name, album.photos)
                    exportTreeLauncher.launch(null)
                }
            }
            true
        }
        popup.show()
    }

    override fun onDestroy() {
        exportHelper.onDestroy()
        super.onDestroy()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        menu.findItem(R.id.menuShowHidden).isChecked = prefs.showHidden
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        R.id.menuMode -> {
            prefs.homeMode = if (prefs.homeMode == "grid") "list" else "grid"
            applyHomeMode()
            refresh()
            true
        }
        R.id.menuSort -> { showSortDialog(); true }
        R.id.menuLanguage -> { showLanguageDialog(); true }
        R.id.menuAdd -> { openIncludeFolders(); true }
        R.id.menuShowHidden -> {
            prefs.showHidden = !prefs.showHidden
            item.isChecked = prefs.showHidden
            refresh()
            true
        }
        R.id.menuSettings -> {
            startActivity(Intent(this, SettingsActivity::class.java)); true
        }
        else -> super.onOptionsItemSelected(item)
    }

    /** Language picker: 中文 / English, applied app-wide at once. */
    private fun showLanguageDialog() {
        val options = arrayOf(getString(R.string.lang_name_zh), getString(R.string.lang_name_en))
        val current = if (AppCompatDelegate.getApplicationLocales()
                .toLanguageTags().startsWith("en")
        ) 1 else 0
        AlertDialog.Builder(this)
            .setTitle(R.string.menu_language)
            .setSingleChoiceItems(options, current) { dialog, which ->
                val tags = if (which == 1) "en" else "zh"
                AppCompatDelegate.setApplicationLocales(
                    LocaleListCompat.forLanguageTags(tags)
                )
                dialog.dismiss()
            }
            .show()
    }

    private fun showSortDialog() {
        val options = resources.getStringArray(R.array.sort_options)
        AlertDialog.Builder(this)
            .setTitle(R.string.album_sort_title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { prefs.albumSortKey = com.dannycom888.mypictures.model.SortKey.NAME; prefs.albumSortAscending = true }
                    1 -> { prefs.albumSortKey = com.dannycom888.mypictures.model.SortKey.NAME; prefs.albumSortAscending = false }
                    2 -> { prefs.albumSortKey = com.dannycom888.mypictures.model.SortKey.DATE; prefs.albumSortAscending = true }
                    else -> { prefs.albumSortKey = com.dannycom888.mypictures.model.SortKey.DATE; prefs.albumSortAscending = false }
                }
                refresh()
            }
            .show()
    }

    class AlbumAdapter(
        private val onClick: (Album) -> Unit,
        private val onLongClick: (Album, View) -> Unit,
    ) : RecyclerView.Adapter<AlbumAdapter.VH>() {
        private var items: List<Album> = emptyList()
        private var grid = false

        fun submit(list: List<Album>, isGrid: Boolean) {
            items = list
            grid = isGrid
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int = if (grid) 1 else 0

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val layout = if (viewType == 1) R.layout.item_album_grid else R.layout.item_album_list
            val view = LayoutInflater.from(parent.context).inflate(layout, parent, false)
            return VH(view)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val album = items[position]
            val dateTime = Format.dateTimeShort(album.latestDateMillis)
            val meta = if (dateTime.isEmpty()) {
                holder.itemView.context.getString(R.string.album_meta_count_only, album.count)
            } else {
                holder.itemView.context.getString(R.string.album_meta_count, album.count, dateTime)
            }
            // List rows render all three lines as one glass block;
            // home-grid cells render cover + glass name/meta as one
            // crystal unit with a whole-cell reflection.
            val glassText = holder.glassText
            val cell = holder.cell
            if (glassText != null) {
                glassText.nameText = album.name
                glassText.pathText = album.path
                glassText.metaText = meta
            } else if (cell != null) {
                cell.nameText = album.name
                cell.metaText = meta
            }
            val coverUri = album.cover?.let { Uri.parse(it.id) }
            val anchor = holder.crystal ?: cell
            if (coverUri != null && anchor != null) {
                Glide.with(anchor.context)
                    .asBitmap()
                    .load(coverUri)
                    .centerCrop()
                    .into(holder.target)
            } else if (anchor != null) {
                Glide.with(anchor.context).clear(holder.target)
                holder.crystal?.setBitmap(null)
                cell?.setBitmap(null)
            }
            holder.itemView.setOnClickListener { onClick(album) }
            holder.itemView.setOnLongClickListener { onLongClick(album, holder.itemView); true }
        }

        override fun onViewRecycled(holder: VH) {
            val anchor = holder.crystal ?: holder.cell
            if (anchor != null) Glide.with(anchor.context).clear(holder.target)
            super.onViewRecycled(holder)
        }

        class VH(view: View) : RecyclerView.ViewHolder(view) {
            val crystal: CrystalPhotoView? = view.findViewById(R.id.cover)
            val glassText: GlassAlbumTextView? = view.findViewById(R.id.albumText)
            val cell: CrystalAlbumCellView? = view.findViewById(R.id.albumCell)

            /** Glide feeds the cover bitmap into the crystal view. */
            val target = object : CustomTarget<Bitmap>(300, 300) {
                override fun onResourceReady(
                    resource: Bitmap,
                    transition: Transition<in Bitmap>?,
                ) {
                    crystal?.setBitmap(resource)
                    cell?.setBitmap(resource)
                }

                override fun onLoadCleared(placeholder: Drawable?) {
                    crystal?.setBitmap(null)
                    cell?.setBitmap(null)
                }

                override fun onLoadFailed(errorDrawable: Drawable?) {
                    crystal?.setBitmap(null)
                    cell?.setBitmap(null)
                }
            }
        }
    }
}

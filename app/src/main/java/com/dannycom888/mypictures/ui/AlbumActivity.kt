package com.dannycom888.mypictures.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.transition.Transition
import com.dannycom888.mypictures.R
import com.dannycom888.mypictures.data.PhotoCache
import com.dannycom888.mypictures.data.Prefs
import com.dannycom888.mypictures.model.Library
import com.dannycom888.mypictures.model.PhotoItem
import com.dannycom888.mypictures.model.SortKey

/**
 * Inside one album: thumbnail grid (3/4/5 columns), videos carry a
 * "▶ duration" badge. Tap opens the full-screen viewer.
 */
class AlbumActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_FOLDER_KEY = "folder_key"
        const val EXTRA_TITLE = "title"
    }

    private lateinit var prefs: Prefs
    private lateinit var grid: RecyclerView
    private lateinit var adapter: PhotoAdapter
    private lateinit var glassTitle: GlassTextView
    private var photos: List<PhotoItem> = emptyList()

    /** 「导出到网盘」 glue (progress dialog + background copy). */
    private lateinit var exportHelper: AlbumExportHelper

    private val exportTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? -> exportHelper.onTreePicked(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        exportHelper = AlbumExportHelper(this)
        setContentView(R.layout.activity_album)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setHomeAsUpIndicator(R.drawable.ic_glass_back)
        glassTitle = GlassBar.install(this)
        glassTitle.text =
            intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.album_default_title)
        prefs = Prefs(this)
        grid = findViewById(R.id.photoGrid)
        adapter = PhotoAdapter { index -> openViewer(index) }
        grid.adapter = adapter
        applyColumns()
        reload()
    }

    private fun reload() {
        val key = intent.getStringExtra(EXTRA_FOLDER_KEY)
        val base = PhotoCache.allPhotos.filter { it.folderKey == key }
        photos = Library.sortPhotos(base, prefs.photoSortKey, prefs.photoSortAscending)
        adapter.submit(photos)
        glassTitle.text = getString(
            R.string.album_title_with_count,
            intent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.album_default_title),
            photos.size,
        )
    }

    private fun applyColumns() {
        grid.layoutManager = GridLayoutManager(this, prefs.gridColumns)
    }

    private fun openViewer(index: Int) {
        val ids = ArrayList(photos.map { it.id })
        startActivity(
            Intent(this, ViewerActivity::class.java)
                .putStringArrayListExtra(ViewerActivity.EXTRA_IDS, ids)
                .putExtra(ViewerActivity.EXTRA_INDEX, index)
        )
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.album_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
        android.R.id.home -> { finish(); true }
        R.id.menuColumns -> {
            val options = (3..5).map { getString(R.string.columns_option, it) }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle(R.string.grid_columns)
                .setSingleChoiceItems(options, prefs.gridColumns - 3) { dialog, which ->
                    prefs.gridColumns = which + 3
                    applyColumns()
                    dialog.dismiss()
                }
                .show()
            true
        }
        R.id.menuPhotoSort -> {
            val options = resources.getStringArray(R.array.sort_options)
            AlertDialog.Builder(this)
                .setTitle(R.string.photo_sort_title)
                .setItems(options) { _, which ->
                    when (which) {
                        0 -> { prefs.photoSortKey = SortKey.NAME; prefs.photoSortAscending = true }
                        1 -> { prefs.photoSortKey = SortKey.NAME; prefs.photoSortAscending = false }
                        2 -> { prefs.photoSortKey = SortKey.DATE; prefs.photoSortAscending = true }
                        else -> { prefs.photoSortKey = SortKey.DATE; prefs.photoSortAscending = false }
                    }
                    reload()
                }
                .show()
            true
        }
        R.id.menuSlideshow -> {
            if (photos.isNotEmpty()) {
                val ids = ArrayList(photos.map { it.id })
                startActivity(
                    Intent(this, SlideshowActivity::class.java)
                        .putStringArrayListExtra(SlideshowActivity.EXTRA_IDS, ids)
                        .putExtra(SlideshowActivity.EXTRA_INDEX, 0)
                )
            }
            true
        }
        R.id.menuExportCloud -> {
            if (photos.isNotEmpty()) {
                exportHelper.begin(
                    intent.getStringExtra(EXTRA_TITLE)
                        ?: getString(R.string.album_default_title),
                    photos,
                )
                exportTreeLauncher.launch(null)
            }
            true
        }
        else -> super.onOptionsItemSelected(item)
    }

    override fun onDestroy() {
        exportHelper.onDestroy()
        super.onDestroy()
    }

    class PhotoAdapter(
        private val onClick: (Int) -> Unit,
    ) : RecyclerView.Adapter<PhotoAdapter.VH>() {
        private var items: List<PhotoItem> = emptyList()

        fun submit(list: List<PhotoItem>) {
            items = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_photo, parent, false)
            return VH(view)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            // Thumbnails decoded at grid size only; Glide memory+disk
            // cache does the rest. Videos get frame thumbnails too.
            // The bitmap feeds the crystal view (photo + reflection).
            Glide.with(holder.thumb.context)
                .asBitmap()
                .load(Uri.parse(item.id))
                .centerCrop()
                .into(holder.target)
            if (item.isVideo) {
                holder.badge.visibility = View.VISIBLE
                holder.badge.text = if (item.durationMillis > 0) {
                    "▶ ${Format.duration(item.durationMillis)}"
                } else {
                    "▶ " + holder.badge.context.getString(R.string.video_badge)
                }
            } else {
                holder.badge.visibility = View.GONE
            }
            holder.itemView.setOnClickListener { onClick(holder.bindingAdapterPosition) }
        }

        override fun onViewRecycled(holder: VH) {
            Glide.with(holder.thumb.context).clear(holder.target)
            super.onViewRecycled(holder)
        }

        class VH(view: View) : RecyclerView.ViewHolder(view) {
            val thumb: CrystalPhotoView = view.findViewById(R.id.thumb)
            val badge: TextView = view.findViewById(R.id.badge)

            /** Glide feeds the photo bitmap into the crystal view. */
            val target = object : CustomTarget<Bitmap>(360, 360) {
                override fun onResourceReady(
                    resource: Bitmap,
                    transition: Transition<in Bitmap>?,
                ) {
                    thumb.setBitmap(resource)
                }

                override fun onLoadCleared(placeholder: Drawable?) {
                    thumb.setBitmap(null)
                }

                override fun onLoadFailed(errorDrawable: Drawable?) {
                    thumb.setBitmap(null)
                }
            }
        }
    }
}

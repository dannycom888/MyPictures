package com.dannycom888.mypictures.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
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
        const val EXTRA_FAVORITES = "favorites"
        const val EXTRA_TITLE = "title"
    }

    private lateinit var prefs: Prefs
    private lateinit var grid: RecyclerView
    private lateinit var adapter: PhotoAdapter
    private var photos: List<PhotoItem> = emptyList()
    private var favoritesMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_album)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = intent.getStringExtra(EXTRA_TITLE) ?: "相册"
        prefs = Prefs(this)
        favoritesMode = intent.getBooleanExtra(EXTRA_FAVORITES, false)
        grid = findViewById(R.id.photoGrid)
        adapter = PhotoAdapter { index -> openViewer(index) }
        grid.adapter = adapter
        applyColumns()
        reload()
    }

    override fun onResume() {
        super.onResume()
        // Favorites may have changed in the viewer.
        if (favoritesMode) reload()
    }

    private fun reload() {
        val all = PhotoCache.allPhotos
        val base = if (favoritesMode) {
            Library.favoritePhotos(all, prefs.favorites)
        } else {
            val key = intent.getStringExtra(EXTRA_FOLDER_KEY)
            all.filter { it.folderKey == key }
        }
        photos = Library.sortPhotos(base, prefs.photoSortKey, prefs.photoSortAscending)
        adapter.submit(photos)
        title = "${intent.getStringExtra(EXTRA_TITLE) ?: "相册"}（${photos.size}）"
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
            val options = arrayOf("3 列", "4 列", "5 列")
            AlertDialog.Builder(this)
                .setTitle("网格列数")
                .setSingleChoiceItems(options, prefs.gridColumns - 3) { dialog, which ->
                    prefs.gridColumns = which + 3
                    applyColumns()
                    dialog.dismiss()
                }
                .show()
            true
        }
        R.id.menuPhotoSort -> {
            val options = arrayOf("按名称（升序）", "按名称（降序）", "按日期（升序）", "按日期（降序）")
            AlertDialog.Builder(this)
                .setTitle("照片排序")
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
        else -> super.onOptionsItemSelected(item)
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
            Glide.with(holder.thumb.context)
                .load(Uri.parse(item.id))
                .centerCrop()
                .override(360, 360)
                .placeholder(android.R.drawable.ic_menu_gallery)
                .into(holder.thumb)
            if (item.isVideo) {
                holder.badge.visibility = View.VISIBLE
                holder.badge.text = if (item.durationMillis > 0) {
                    "▶ ${Format.duration(item.durationMillis)}"
                } else {
                    "▶ 视频"
                }
            } else {
                holder.badge.visibility = View.GONE
            }
            holder.itemView.setOnClickListener { onClick(holder.bindingAdapterPosition) }
        }

        class VH(view: View) : RecyclerView.ViewHolder(view) {
            val thumb: ImageView = view.findViewById(R.id.thumb)
            val badge: TextView = view.findViewById(R.id.badge)
        }
    }
}

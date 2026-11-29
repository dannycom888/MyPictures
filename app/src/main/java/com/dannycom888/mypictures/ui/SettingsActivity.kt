package com.dannycom888.mypictures.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.dannycom888.mypictures.BuildConfig
import com.dannycom888.mypictures.R
import com.dannycom888.mypictures.data.Prefs
import com.dannycom888.mypictures.model.SortKey
import java.io.File
import kotlin.concurrent.thread

/**
 * Settings, grouped like QuickPic: 常规 / 浏览 / 查看 / 安全 /
 * 幻灯片 / 缓存 / 关于. The only "clear" in the whole app is the
 * thumbnail cache clear — it touches the app cache directory only,
 * never a photo.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var container: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = getString(R.string.settings_title)
        prefs = Prefs(this)
        container = findViewById(R.id.settingsContainer)
        build()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun build() {
        container.removeAllViews()

        section(getString(R.string.section_general))
        row(getString(R.string.album_sort), sortText()) { showAlbumSort() }

        section(getString(R.string.section_browse))
        row(getString(R.string.include_folders), getString(R.string.include_folders_sub)) {
            startActivity(
                android.content.Intent(this, FolderListActivity::class.java)
                    .putExtra(FolderListActivity.EXTRA_MODE, FolderListActivity.MODE_INCLUDE)
            )
        }
        row(getString(R.string.exclude_folders), getString(R.string.exclude_folders_sub)) {
            startActivity(
                android.content.Intent(this, FolderListActivity::class.java)
                    .putExtra(FolderListActivity.EXTRA_MODE, FolderListActivity.MODE_EXCLUDE)
            )
        }
        row(getString(R.string.grid_columns), getString(R.string.columns_option, prefs.gridColumns)) {
            AlertDialog.Builder(this)
                .setTitle(R.string.grid_columns)
                .setSingleChoiceItems(
                    (3..5).map { getString(R.string.columns_option, it) }.toTypedArray(),
                    prefs.gridColumns - 3,
                ) { d, w ->
                    prefs.gridColumns = w + 3; d.dismiss(); build()
                }.show()
        }

        section(getString(R.string.section_view))
        row(
            getString(R.string.home_mode),
            getString(if (prefs.homeMode == "grid") R.string.mode_grid else R.string.mode_list),
        ) {
            prefs.homeMode = if (prefs.homeMode == "grid") "list" else "grid"
            build()
        }

        section(getString(R.string.section_security))
        switchRow(getString(R.string.show_hidden), prefs.showHidden) { checked ->
            prefs.showHidden = checked
        }
        note(getString(R.string.hidden_note))

        section(getString(R.string.section_slideshow))
        row(getString(R.string.slideshow_interval), getString(R.string.seconds_option, prefs.slideshowSeconds)) {
            AlertDialog.Builder(this)
                .setTitle(R.string.slideshow_interval_title)
                .setSingleChoiceItems(
                    listOf(3, 5, 10).map { getString(R.string.seconds_option, it) }.toTypedArray(),
                    listOf(3, 5, 10).indexOf(prefs.slideshowSeconds).coerceAtLeast(0),
                ) { d, w ->
                    prefs.slideshowSeconds = listOf(3, 5, 10)[w]; d.dismiss(); build()
                }.show()
        }
        note(getString(R.string.slideshow_video_note))

        section(getString(R.string.section_cache))
        row(getString(R.string.thumb_cache), getString(R.string.calculating)) { }
        val cacheRow = container.getChildAt(container.childCount - 1) as LinearLayout
        thread(name = "cache-size") {
            val size = dirSize(cacheDir) + dirSize(File(cacheDir, "../code_cache"))
            runOnUiThread {
                (cacheRow.getChildAt(1) as? TextView)?.text =
                    getString(R.string.cache_current_size, Format.size(size))
                cacheRow.setOnClickListener { confirmClearCache() }
            }
        }

        section(getString(R.string.section_about))
        row(getString(R.string.version), "My Pictures ${BuildConfig.VERSION_NAME}") { }
        row(getString(R.string.wechat), getString(R.string.wechat_value)) {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.wechat), "danny441882"))
            Toast.makeText(this, R.string.wechat_copied, Toast.LENGTH_SHORT).show()
        }
        val qr = ImageView(this).apply {
            setImageResource(R.drawable.wechat_qr)
            adjustViewBounds = true
            layoutParams = LinearLayout.LayoutParams(480, 480).apply {
                setMargins(32, 8, 32, 16)
            }
        }
        container.addView(qr)
    }

    private fun confirmClearCache() {
        AlertDialog.Builder(this)
            .setTitle(R.string.clear_cache_title)
            .setMessage(R.string.clear_cache_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.clear) { _, _ ->
                thread(name = "cache-clear") {
                    Glide.get(this).clearDiskCache()
                    runOnUiThread {
                        Glide.get(this).clearMemory()
                        Toast.makeText(this, R.string.cache_cleared, Toast.LENGTH_SHORT).show()
                        build()
                    }
                }
            }
            .show()
    }

    private fun dirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun sortText(): String {
        val key = getString(
            if (prefs.albumSortKey == SortKey.NAME) R.string.sort_word_name else R.string.sort_word_date
        )
        val dir = getString(if (prefs.albumSortAscending) R.string.sort_word_asc else R.string.sort_word_desc)
        return getString(R.string.sort_summary, key, dir)
    }

    private fun showAlbumSort() {
        val options = resources.getStringArray(R.array.sort_options)
        AlertDialog.Builder(this)
            .setTitle(R.string.album_sort_title)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> { prefs.albumSortKey = SortKey.NAME; prefs.albumSortAscending = true }
                    1 -> { prefs.albumSortKey = SortKey.NAME; prefs.albumSortAscending = false }
                    2 -> { prefs.albumSortKey = SortKey.DATE; prefs.albumSortAscending = true }
                    else -> { prefs.albumSortKey = SortKey.DATE; prefs.albumSortAscending = false }
                }
                build()
            }
            .show()
    }

    // ---------- row builders ----------

    private fun section(title: String) {
        val tv = TextView(this).apply {
            text = title
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(0xFFE91E63.toInt())
            setPadding(16, 28, 16, 6)
        }
        container.addView(tv)
    }

    private fun note(text: String) {
        val tv = TextView(this).apply {
            this.text = text
            textSize = 12f
            setTextColor(0xFF777777.toInt())
            setPadding(16, 2, 16, 8)
        }
        container.addView(tv)
    }

    private fun row(title: String, value: String, onClick: () -> Unit) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 12, 16, 12)
            isClickable = true
            setOnClickListener { onClick() }
        }
        layout.addView(TextView(this).apply { text = title; textSize = 16f })
        layout.addView(TextView(this).apply {
            text = value; textSize = 13f; setTextColor(0xFF777777.toInt())
        })
        container.addView(layout)
    }

    private fun switchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 12, 16, 12)
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        layout.addView(TextView(this).apply {
            text = title; textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        val sw = Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, v -> onChange(v) }
        }
        layout.addView(sw)
        container.addView(layout)
    }
}

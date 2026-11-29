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
        title = "设置"
        prefs = Prefs(this)
        container = findViewById(R.id.settingsContainer)
        build()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun build() {
        container.removeAllViews()

        section("常规")
        row("相册排序", sortText()) { showAlbumSort() }

        section("浏览")
        row("包含文件夹", "指定需要扫描的文件夹，否则扫描整个存储设备") {
            startActivity(
                android.content.Intent(this, FolderListActivity::class.java)
                    .putExtra(FolderListActivity.EXTRA_MODE, FolderListActivity.MODE_INCLUDE)
            )
        }
        row("排除文件夹", "指定不需要扫描的文件夹以加快速度") {
            startActivity(
                android.content.Intent(this, FolderListActivity::class.java)
                    .putExtra(FolderListActivity.EXTRA_MODE, FolderListActivity.MODE_EXCLUDE)
            )
        }
        row("网格列数", "${prefs.gridColumns} 列") {
            AlertDialog.Builder(this)
                .setTitle("网格列数")
                .setSingleChoiceItems(arrayOf("3 列", "4 列", "5 列"), prefs.gridColumns - 3) { d, w ->
                    prefs.gridColumns = w + 3; d.dismiss(); build()
                }.show()
        }

        section("查看")
        row("首页模式", if (prefs.homeMode == "grid") "网格" else "列表") {
            prefs.homeMode = if (prefs.homeMode == "grid") "list" else "grid"
            build()
        }

        section("安全")
        switchRow("显示隐藏项", prefs.showHidden) { checked ->
            prefs.showHidden = checked
        }
        note("隐藏相册只是 App 内不显示，不移动、不改名原文件；带 .nomedia 的文件夹默认归入隐藏。无密码。")

        section("幻灯片")
        row("播放间隔", "${prefs.slideshowSeconds} 秒") {
            AlertDialog.Builder(this)
                .setTitle("幻灯片间隔")
                .setSingleChoiceItems(
                    arrayOf("3 秒", "5 秒", "10 秒"),
                    listOf(3, 5, 10).indexOf(prefs.slideshowSeconds).coerceAtLeast(0),
                ) { d, w ->
                    prefs.slideshowSeconds = listOf(3, 5, 10)[w]; d.dismiss(); build()
                }.show()
        }
        note("幻灯片遇到视频时，会把视频播放完再切下一张。")

        section("缓存")
        row("缩略图缓存", "计算中…") { }
        val cacheRow = container.getChildAt(container.childCount - 1) as LinearLayout
        thread(name = "cache-size") {
            val size = dirSize(cacheDir) + dirSize(File(cacheDir, "../code_cache"))
            runOnUiThread {
                (cacheRow.getChildAt(1) as? TextView)?.text = "当前大小：${Format.size(size)}"
                cacheRow.setOnClickListener { confirmClearCache() }
            }
        }

        section("关于")
        row("版本", "My Pictures ${BuildConfig.VERSION_NAME}") { }
        row("微信", "danny441882（点击复制）") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("微信", "danny441882"))
            Toast.makeText(this, "微信号已复制", Toast.LENGTH_SHORT).show()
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
            .setTitle("清理缩略图缓存")
            .setMessage("只清 App 自己的缩略图缓存，不会动任何照片原文件。")
            .setNegativeButton("取消", null)
            .setPositiveButton("清理") { _, _ ->
                thread(name = "cache-clear") {
                    Glide.get(this).clearDiskCache()
                    runOnUiThread {
                        Glide.get(this).clearMemory()
                        Toast.makeText(this, "缓存已清理", Toast.LENGTH_SHORT).show()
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
        val key = if (prefs.albumSortKey == SortKey.NAME) "名称" else "日期"
        val dir = if (prefs.albumSortAscending) "升序" else "降序"
        return "按$key · $dir"
    }

    private fun showAlbumSort() {
        val options = arrayOf("按名称（升序）", "按名称（降序）", "按日期（升序）", "按日期（降序）")
        AlertDialog.Builder(this)
            .setTitle("相册排序")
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

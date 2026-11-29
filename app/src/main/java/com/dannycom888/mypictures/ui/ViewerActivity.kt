package com.dannycom888.mypictures.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.mediarouter.app.MediaRouteButton
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.bumptech.glide.Glide
import com.dannycom888.mypictures.R
import com.dannycom888.mypictures.cast.CastHttpServer
import com.dannycom888.mypictures.data.PhotoCache
import com.dannycom888.mypictures.data.Prefs
import com.dannycom888.mypictures.model.Library
import com.dannycom888.mypictures.model.PhotoItem
import com.dannycom888.mypictures.print.PhotoPrinter
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.framework.CastButtonFactory
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.Session
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.common.images.WebImage

/**
 * Full-screen viewer. Photos: ZoomImageView (pinch zoom + two-finger
 * rotation, view posture only). Videos: VideoView + MediaController
 * (no rotation gestures on video pages). Bottom bar has ONLY
 * 收藏 / 分享 / 更多 — no edit, no delete, anywhere.
 * 更多 (photos): 详情 / 设为壁纸 / 打印 / 从此张开始幻灯片.
 * 更多 (videos): 详情 / 从此张开始幻灯片 (printing is photo-only).
 * Cast button in the top bar casts the current item to a TV via the
 * Default Media Receiver, fed by a local HTTP server on the phone.
 */
class ViewerActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_IDS = "ids"
        const val EXTRA_INDEX = "index"
    }

    private lateinit var prefs: Prefs
    private lateinit var pager: ViewPager2
    private lateinit var adapter: PagerAdapter
    private var items: List<PhotoItem> = emptyList()
    private var barsVisible = true

    private var castContext: CastContext? = null
    private var castServer: CastHttpServer? = null
    private val videoViews = mutableMapOf<Int, VideoView>()

    private val sessionListener = object : SessionManagerListener<Session> {
        override fun onSessionStarted(session: Session, sessionId: String) { castCurrent() }
        override fun onSessionResumed(session: Session, wasSuspended: Boolean) { castCurrent() }
        override fun onSessionEnded(session: Session, error: Int) { /* TV side stopped; local view unaffected */ }
        override fun onSessionStarting(session: Session) {}
        override fun onSessionEnding(session: Session) {}
        override fun onSessionStartFailed(session: Session, error: Int) {
            Toast.makeText(this@ViewerActivity, "投屏连接失败", Toast.LENGTH_SHORT).show()
        }
        override fun onSessionResuming(session: Session, sessionId: String) {}
        override fun onSessionResumeFailed(session: Session, error: Int) {}
        override fun onSessionSuspended(session: Session, reason: Int) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_viewer)
        prefs = Prefs(this)

        val ids = intent.getStringArrayListExtra(EXTRA_IDS) ?: arrayListOf()
        val byId = PhotoCache.allPhotos.associateBy { it.id }
        items = ids.mapNotNull { byId[it] }
        if (items.isEmpty()) { finish(); return }

        pager = findViewById(R.id.pager)
        adapter = PagerAdapter(
            items = items,
            onTap = { toggleBars() },
            registerVideo = { pos, vv -> videoViews[pos] = vv },
        )
        pager.adapter = adapter
        pager.offscreenPageLimit = 2 // preload neighbours on both sides
        val start = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, items.size - 1)
        pager.setCurrentItem(start, false)
        updateBars(start)
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateBars(position)
                // Pause every video except the newly selected page's.
                for ((pos, vv) in videoViews) {
                    if (pos == position) vv.start() else if (vv.isPlaying) vv.pause()
                }
                if (isCasting()) castCurrent()
            }
        })

        findViewById<View>(R.id.favButton).setOnClickListener { toggleFavorite() }
        findViewById<View>(R.id.shareButton).setOnClickListener { shareCurrent() }
        findViewById<View>(R.id.moreButton).setOnClickListener { showMore(it) }

        setupCast()
    }

    // ---------- Cast ----------

    private fun setupCast() {
        val button = findViewById<MediaRouteButton>(R.id.castButton)
        try {
            castContext = CastContext.getSharedInstance(this)
            CastButtonFactory.setUpMediaRouteButton(applicationContext, button)
            castServer = CastHttpServer(applicationContext)
        } catch (e: Exception) {
            // No Google Play services / Cast unavailable on this device:
            // hide the button rather than showing a dead one.
            button.visibility = View.GONE
            castContext = null
        }
    }

    private fun isCasting(): Boolean =
        castContext?.sessionManager?.currentCastSession?.remoteMediaClient != null

    /** Push the currently viewed photo/video to the TV. */
    private fun castCurrent() {
        val session = castContext?.sessionManager?.currentCastSession ?: return
        val client = session.remoteMediaClient ?: return
        val item = items[pager.currentItem]
        val ip = CastHttpServer.lanIpAddress()
        val server = castServer
        if (ip == null || server == null) {
            Toast.makeText(this, "未连接 WiFi，无法投屏", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = Uri.parse(item.id)
        server.serve(uri, item.mimeType)
        val url = "http://$ip:${server.port}/media"
        val metadata = MediaMetadata(
            if (item.isVideo) MediaMetadata.MEDIA_TYPE_MOVIE else MediaMetadata.MEDIA_TYPE_PHOTO
        ).apply {
            putString(MediaMetadata.KEY_TITLE, item.name)
            if (!item.isVideo) addImage(WebImage(Uri.parse(url)))
        }
        val mediaInfo = MediaInfo.Builder(url)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(item.mimeType)
            .setMetadata(metadata)
            .apply { if (item.isVideo && item.durationMillis > 0) setStreamDuration(item.durationMillis) }
            .build()
        client.load(MediaLoadRequestData.Builder().setMediaInfo(mediaInfo).build())
        Toast.makeText(this, "已投到电视：${item.name}", Toast.LENGTH_SHORT).show()
    }

    override fun onResume() {
        super.onResume()
        try {
            castContext?.sessionManager?.addSessionManagerListener(sessionListener, Session::class.java)
        } catch (e: Exception) { /* cast unavailable */ }
    }

    override fun onPause() {
        try {
            castContext?.sessionManager?.removeSessionManagerListener(sessionListener, Session::class.java)
        } catch (e: Exception) { /* cast unavailable */ }
        super.onPause()
    }

    override fun onDestroy() {
        castServer?.stop()
        super.onDestroy()
    }

    // ---------- Bars / actions ----------

    private fun toggleBars() {
        barsVisible = !barsVisible
        val v = if (barsVisible) View.VISIBLE else View.GONE
        findViewById<View>(R.id.topBar).visibility = v
        findViewById<View>(R.id.bottomBar).visibility = v
    }

    private fun current(): PhotoItem = items[pager.currentItem]

    private fun updateBars(position: Int) {
        val item = items[position]
        findViewById<TextView>(R.id.titleText).text = item.name
        findViewById<TextView>(R.id.posText).text = "${position + 1} / ${items.size}"
        val fav = item.id in prefs.favorites
        (findViewById<TextView>(R.id.favButton)).text = if (fav) "♥ 已收藏" else "♡ 收藏"
    }

    private fun toggleFavorite() {
        prefs.favorites = Library.toggleFavorite(prefs.favorites, current().id)
        updateBars(pager.currentItem)
    }

    private fun shareCurrent() {
        val item = current()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, Uri.parse(item.id))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "分享"))
    }

    private fun showMore(anchor: View) {
        val item = current()
        val popup = PopupMenu(this, anchor)
        popup.menu.add("详情")
        if (!item.isVideo) {
            popup.menu.add("设为壁纸")
            popup.menu.add("打印")
        }
        popup.menu.add("从此张开始幻灯片")
        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.title.toString()) {
                "详情" -> showDetails(item)
                "设为壁纸" -> setWallpaper(item)
                "打印" -> PhotoPrinter.print(this, Uri.parse(item.id), item.name)
                "从此张开始幻灯片" -> startSlideshowHere()
            }
            true
        }
        popup.show()
    }

    private fun showDetails(item: PhotoItem) {
        val dims = if (item.width > 0 && item.height > 0) "${item.width} × ${item.height}" else "未知"
        val text = buildString {
            append("文件名：${item.name}\n")
            append("路径：${item.folderPath}\n")
            append("尺寸：$dims\n")
            append("大小：${Format.size(item.sizeBytes)}\n")
            append("日期：${Format.dateTime(item.dateTakenMillis)}")
            if (item.isVideo && item.durationMillis > 0) {
                append("\n时长：${Format.duration(item.durationMillis)}")
            }
        }
        AlertDialog.Builder(this)
            .setTitle("详情")
            .setMessage(text)
            .setPositiveButton("好", null)
            .show()
    }

    /** Hand the photo to the system's wallpaper picker (no extra permission). */
    private fun setWallpaper(item: PhotoItem) {
        val intent = Intent(Intent.ACTION_ATTACH_DATA).apply {
            setDataAndType(Uri.parse(item.id), item.mimeType)
            putExtra("mimeType", item.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(intent, "设为壁纸"))
        } catch (e: Exception) {
            Toast.makeText(this, "系统没有可用的壁纸设置入口", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startSlideshowHere() {
        val ids = ArrayList(items.map { it.id })
        startActivity(
            Intent(this, SlideshowActivity::class.java)
                .putStringArrayListExtra(SlideshowActivity.EXTRA_IDS, ids)
                .putExtra(SlideshowActivity.EXTRA_INDEX, pager.currentItem)
        )
    }

    // ---------- Pager ----------

    class PagerAdapter(
        private val items: List<PhotoItem>,
        private val onTap: () -> Unit,
        private val registerVideo: (Int, VideoView) -> Unit,
    ) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        override fun getItemViewType(position: Int): Int = if (items[position].isVideo) 1 else 0

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val container = FrameLayout(parent.context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                )
            }
            return if (viewType == 1) VideoVH(container) else PhotoVH(container)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val item = items[position]
            when (holder) {
                is PhotoVH -> {
                    Glide.with(holder.zoom.context)
                        .load(Uri.parse(item.id))
                        .fitCenter()
                        .into(holder.zoom)
                    holder.zoom.resetZoom() // fresh page: scale 1, rotation 0
                    holder.zoom.onSingleTap = onTap
                    // Preload the two neighbours on each side at full size.
                    for (offset in listOf(-2, -1, 1, 2)) {
                        val n = position + offset
                        if (n in items.indices && !items[n].isVideo) {
                            Glide.with(holder.zoom.context).load(Uri.parse(items[n].id)).preload()
                        }
                    }
                }
                is VideoVH -> {
                    val vv = holder.video
                    val controller = MediaController(vv.context)
                    controller.setAnchorView(vv)
                    vv.setMediaController(controller)
                    vv.setVideoURI(Uri.parse(item.id))
                    vv.setOnPreparedListener { /* user presses play, or page-select starts it */ }
                    registerVideo(position, vv)
                }
            }
        }

        class PhotoVH(container: FrameLayout) : RecyclerView.ViewHolder(container) {
            val zoom: ZoomImageView = ZoomImageView(container.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                )
                container.addView(this)
            }
        }

        class VideoVH(container: FrameLayout) : RecyclerView.ViewHolder(container) {
            val video: VideoView = VideoView(container.context).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                )
                container.addView(this)
            }
        }
    }
}

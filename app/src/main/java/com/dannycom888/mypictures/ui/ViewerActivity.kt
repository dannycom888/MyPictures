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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.mediarouter.app.MediaRouteButton
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.bumptech.glide.Glide
import com.dannycom888.mypictures.R
import com.dannycom888.mypictures.cast.CastHttpServer
import com.dannycom888.mypictures.data.PhotoCache
import com.dannycom888.mypictures.export.ByteCopy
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
import kotlin.concurrent.thread

/**
 * Full-screen viewer. Photos: ZoomImageView (pinch zoom + two-finger
 * rotation, view posture only). Videos: VideoView + MediaController
 * (no rotation gestures on video pages). Bottom bar has ONLY
 * 分享 / 更多 — no edit, no delete, anywhere.
 * 更多 (photos): 详情 / 设为壁纸 / 打印 / 保存到网盘 / 从此张开始幻灯片.
 * 更多 (videos): 详情 / 保存到网盘 / 从此张开始幻灯片 (printing is photo-only).
 * 保存到网盘 copies the file's bytes to a location the user picks in
 * the system document picker (e.g. Google Drive); the original is
 * only ever read, never touched.
 * Cast button in the top bar casts the current item to a TV via the
 * Default Media Receiver, fed by a local HTTP server on the phone.
 */
class ViewerActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_IDS = "ids"
        const val EXTRA_INDEX = "index"

        // "More" popup item ids (titles are localized, so dispatch on id).
        private const val ID_DETAILS = 1
        private const val ID_WALLPAPER = 2
        private const val ID_PRINT = 3
        private const val ID_SLIDESHOW = 4
        private const val ID_SAVE_CLOUD = 5
    }

    private lateinit var pager: ViewPager2
    private lateinit var adapter: PagerAdapter
    private var items: List<PhotoItem> = emptyList()
    private var barsVisible = true

    /** Item a 「保存到网盘」 create-document request is in flight for. */
    private var pendingCloudSave: PhotoItem? = null

    private val createDocLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val item = pendingCloudSave
        pendingCloudSave = null
        val target = result.data?.data
        if (result.resultCode == RESULT_OK && target != null && item != null) {
            saveToCloud(item, target)
        }
    }

    private var castContext: CastContext? = null
    private var castServer: CastHttpServer? = null
    private val videoViews = mutableMapOf<Int, VideoView>()
    private val photoViews = mutableMapOf<Int, ZoomImageView>()
    /** Page selected before the current one; -1 until the first callback. */
    private var lastSelectedPosition = -1

    private val sessionListener = object : SessionManagerListener<Session> {
        override fun onSessionStarted(session: Session, sessionId: String) { castCurrent() }
        override fun onSessionResumed(session: Session, wasSuspended: Boolean) { castCurrent() }
        override fun onSessionEnded(session: Session, error: Int) { /* TV side stopped; local view unaffected */ }
        override fun onSessionStarting(session: Session) {}
        override fun onSessionEnding(session: Session) {}
        override fun onSessionStartFailed(session: Session, error: Int) {
            Toast.makeText(this@ViewerActivity, R.string.cast_failed, Toast.LENGTH_SHORT).show()
        }
        override fun onSessionResuming(session: Session, sessionId: String) {}
        override fun onSessionResumeFailed(session: Session, error: Int) {}
        override fun onSessionSuspended(session: Session, reason: Int) {}
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_viewer)

        val ids = intent.getStringArrayListExtra(EXTRA_IDS) ?: arrayListOf()
        val byId = PhotoCache.allPhotos.associateBy { it.id }
        items = ids.mapNotNull { byId[it] }
        if (items.isEmpty()) { finish(); return }

        pager = findViewById(R.id.pager)
        adapter = PagerAdapter(
            items = items,
            onTap = { toggleBars() },
            onPageTurn = { next -> turnPage(next) },
            registerPhoto = { pos, zv ->
                // One entry per view: drop any stale position first.
                photoViews.entries.removeAll { it.value === zv }
                photoViews[pos] = zv
            },
            unregisterPhoto = { zv -> photoViews.entries.removeAll { it.value === zv } },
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
                // Reset the page just left. With offscreenPageLimit
                // = 2 the neighbours are NOT rebound when revisited,
                // and resetZoom() otherwise only runs on bind — so
                // without this a rotated/zoomed photo would still be
                // transformed when the user pages back to it.
                val prev = lastSelectedPosition
                if (prev >= 0 && prev != position) {
                    photoViews[prev]?.resetZoom()
                }
                lastSelectedPosition = position
                // Pause every video except the newly selected page's.
                for ((pos, vv) in videoViews) {
                    if (pos == position) vv.start() else if (vv.isPlaying) vv.pause()
                }
                if (isCasting()) castCurrent()
            }
        })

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
            Toast.makeText(this, R.string.cast_no_wifi, Toast.LENGTH_SHORT).show()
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
        Toast.makeText(this, getString(R.string.cast_sent, item.name), Toast.LENGTH_SHORT).show()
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

    /**
     * Page turn requested by a photo page's ZoomImageView (edge push
     * while zoomed/rotated). Out-of-range targets are ignored.
     */
    private fun turnPage(next: Boolean) {
        val target = pager.currentItem + if (next) 1 else -1
        if (target in items.indices) pager.setCurrentItem(target, true)
    }

    private fun updateBars(position: Int) {
        val item = items[position]
        findViewById<TextView>(R.id.titleText).text = item.name
        findViewById<TextView>(R.id.posText).text = "${position + 1} / ${items.size}"
    }

    private fun shareCurrent() {
        val item = current()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, Uri.parse(item.id))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, getString(R.string.share)))
    }

    private fun showMore(anchor: View) {
        val item = current()
        val popup = PopupMenu(this, anchor)
        popup.menu.add(0, ID_DETAILS, 0, R.string.details)
        if (!item.isVideo) {
            popup.menu.add(0, ID_WALLPAPER, 0, R.string.set_wallpaper)
            popup.menu.add(0, ID_PRINT, 0, R.string.print)
        }
        popup.menu.add(0, ID_SAVE_CLOUD, 0, R.string.save_to_cloud)
        popup.menu.add(0, ID_SLIDESHOW, 0, R.string.slideshow_from_here)
        popup.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                ID_DETAILS -> showDetails(item)
                ID_WALLPAPER -> setWallpaper(item)
                ID_PRINT -> PhotoPrinter.print(this, Uri.parse(item.id), item.name)
                ID_SAVE_CLOUD -> launchCloudSave(item)
                ID_SLIDESHOW -> startSlideshowHere()
            }
            true
        }
        popup.show()
    }

    /**
     * 「保存到网盘」: let the user create the destination document in
     * the system picker (a cloud drive, a local folder, …), then copy
     * the current file's bytes into it. No permission is needed for
     * the SAF intent; the source is only read.
     */
    private fun launchCloudSave(item: PhotoItem) {
        pendingCloudSave = item
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = item.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_TITLE, item.name)
        }
        try {
            createDocLauncher.launch(intent)
        } catch (e: Exception) {
            pendingCloudSave = null
            Toast.makeText(this, R.string.cloud_save_failed, Toast.LENGTH_SHORT).show()
        }
    }

    /** Stream-copy on a background thread (videos can be large). */
    private fun saveToCloud(item: PhotoItem, target: Uri) {
        thread(name = "cloud-save") {
            val result = ByteCopy.copy(contentResolver, Uri.parse(item.id), target) { false }
            val ok = result == ByteCopy.Result.DONE
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(
                        this,
                        if (ok) R.string.cloud_saved else R.string.cloud_save_failed,
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    private fun showDetails(item: PhotoItem) {
        val dims = if (item.width > 0 && item.height > 0) {
            "${item.width} × ${item.height}"
        } else {
            getString(R.string.unknown)
        }
        val lines = mutableListOf(
            getString(R.string.detail_name, item.name),
            getString(R.string.detail_path, item.folderPath),
            getString(R.string.detail_dims, dims),
            getString(R.string.detail_size, Format.size(item.sizeBytes)),
            getString(R.string.detail_date, Format.dateTime(item.dateTakenMillis, getString(R.string.unknown))),
        )
        if (item.isVideo && item.durationMillis > 0) {
            lines += getString(R.string.detail_duration, Format.duration(item.durationMillis))
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.details)
            .setMessage(lines.joinToString("\n"))
            .setPositiveButton(R.string.ok_label, null)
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
            startActivity(Intent.createChooser(intent, getString(R.string.set_wallpaper)))
        } catch (e: Exception) {
            Toast.makeText(this, R.string.no_wallpaper_entry, Toast.LENGTH_SHORT).show()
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
        private val onPageTurn: (Boolean) -> Unit,
        private val registerPhoto: (Int, ZoomImageView) -> Unit,
        private val unregisterPhoto: (ZoomImageView) -> Unit,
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
                    holder.zoom.onPageTurn = onPageTurn
                    registerPhoto(position, holder.zoom)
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

        override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
            // Keep the activity's photo registry in step with the
            // live pages (unregisters by view identity, so it does
            // not depend on the holder's adapter position).
            if (holder is PhotoVH) unregisterPhoto(holder.zoom)
            super.onViewRecycled(holder)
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

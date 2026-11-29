package com.dannycom888.mypictures.ui

import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.dannycom888.mypictures.R
import com.dannycom888.mypictures.data.PhotoCache
import com.dannycom888.mypictures.data.Prefs
import com.dannycom888.mypictures.model.PhotoItem

/**
 * Slideshow: photos advance every N seconds (3/5/10 from settings);
 * a VIDEO plays to completion first, then the show moves on.
 * Any tap exits.
 */
class SlideshowActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_IDS = "ids"
        const val EXTRA_INDEX = "index"
    }

    private lateinit var image: ImageView
    private lateinit var video: VideoView
    private var items: List<PhotoItem> = emptyList()
    private var index = 0
    private val handler = Handler(Looper.getMainLooper())
    private val advance = Runnable { show(index + 1) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_slideshow)
        image = findViewById(R.id.slideImage)
        video = findViewById(R.id.slideVideo)
        val ids = intent.getStringArrayListExtra(EXTRA_IDS) ?: arrayListOf()
        val byId = PhotoCache.allPhotos.associateBy { it.id }
        items = ids.mapNotNull { byId[it] }
        if (items.isEmpty()) { finish(); return }
        findViewById<View>(R.id.slideRoot).setOnClickListener { finish() }
        show(intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, items.size - 1))
    }

    private fun show(i: Int) {
        if (i >= items.size) { finish(); return }
        index = i
        val item = items[i]
        handler.removeCallbacks(advance)
        if (item.isVideo) {
            image.visibility = View.GONE
            video.visibility = View.VISIBLE
            video.setVideoURI(Uri.parse(item.id))
            video.setOnCompletionListener { show(index + 1) }
            video.setOnErrorListener { _, _, _ -> show(index + 1); true }
            video.start()
        } else {
            video.stopPlayback()
            video.visibility = View.GONE
            image.visibility = View.VISIBLE
            Glide.with(this).load(Uri.parse(item.id)).fitCenter().into(image)
            // Preload the next photo while this one is on screen.
            val next = items.getOrNull(i + 1)
            if (next != null && !next.isVideo) {
                Glide.with(this).load(Uri.parse(next.id)).preload()
            }
            val seconds = Prefs(this).slideshowSeconds
            handler.postDelayed(advance, seconds * 1000L)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(advance)
        video.stopPlayback()
        super.onDestroy()
    }
}

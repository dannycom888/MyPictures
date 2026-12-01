package com.dannycom888.mypictures.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import androidx.appcompat.app.ActionBar
import androidx.appcompat.app.AppCompatActivity

/**
 * The dark glass top bar of the v1.0.9 design (mock
 * design/make_mock7.py), installed per-activity on the AppCompat
 * action bar — the theme is untouched, so Settings and other pages
 * keep the old bar. Body: vertical gradient
 * (104,122,134) -> (66,86,100) -> (44,60,72) at alpha 246, a white
 * sheen (alpha 85) fading over the top 55%, and a 2px white bright
 * edge (alpha 170) along the bottom. The title is a [GlassTextView];
 * the options-menu overflow button keeps its stock behavior.
 */
object GlassBar {

    /** Installs the glass bar and returns the glass title view. */
    fun install(activity: AppCompatActivity): GlassTextView {
        val bar = activity.supportActionBar
            ?: error("GlassBar needs an AppCompat action bar")
        bar.setBackgroundDrawable(GlassBarDrawable())
        val density = activity.resources.displayMetrics.density
        bar.elevation = 6f * density
        bar.setDisplayShowTitleEnabled(false)
        bar.setDisplayShowCustomEnabled(true)
        val titleView = GlassTextView(activity).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = ActionBar.LayoutParams(
                ActionBar.LayoutParams.WRAP_CONTENT,
                ActionBar.LayoutParams.WRAP_CONTENT,
                Gravity.START or Gravity.CENTER_VERTICAL,
            )
        }
        bar.setCustomView(titleView)
        return titleView
    }
}

private class GlassBarDrawable : Drawable() {

    private val bodyPaint = Paint()
    private val sheenPaint = Paint()
    private val edgePaint = Paint().apply {
        color = Color.argb(170, 255, 255, 255)
    }
    private var shaderHeight = -1

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        if (shaderHeight != b.height()) {
            shaderHeight = b.height()
            bodyPaint.shader = LinearGradient(
                0f, b.top.toFloat(), 0f, b.bottom.toFloat(),
                intArrayOf(
                    Color.argb(246, 104, 122, 134),
                    Color.argb(246, 66, 86, 100),
                    Color.argb(246, 44, 60, 72),
                ),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
            )
            sheenPaint.shader = LinearGradient(
                0f, b.top.toFloat(), 0f, b.top + b.height() * 0.55f,
                Color.argb(85, 255, 255, 255), Color.argb(0, 255, 255, 255),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(b, bodyPaint)
        canvas.drawRect(b, sheenPaint)
        // Bright bottom edge: light catching the glass rim.
        val edgeH = 2f
        canvas.drawRect(
            b.left.toFloat(), b.bottom - edgeH, b.right.toFloat(), b.bottom.toFloat(),
            edgePaint,
        )
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        sheenPaint.alpha = alpha
        edgePaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        sheenPaint.colorFilter = colorFilter
        edgePaint.colorFilter = colorFilter
    }

    @Deprecated("Drawable opacity")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

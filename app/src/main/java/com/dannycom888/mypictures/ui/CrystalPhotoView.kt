package com.dannycom888.mypictures.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import com.dannycom888.mypictures.R
import com.dannycom888.mypictures.model.Reflection
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A photo/cover with the approved crystal look (v1.0.9, mocks
 * design/make_mock7.py + make_mock5.py): rounded corners, a white
 * gloss sheen fading down from the top, a bright white rim, a thin
 * blue-grey "slab" edge under the bottom, a soft drop shadow — and
 * below it, separated by a small gap, its own reflection fading out.
 *
 * The view's height in the layout is photo + gap + reflection band;
 * the photo height is recovered from the reflection fraction.
 * The crystal photo + reflection are rendered into one bitmap when
 * the source bitmap or the size changes, so scrolling only blits.
 */
class CrystalPhotoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    /** Reflection band height as a fraction of the photo height. */
    var reflectionFraction: Float = Reflection.GRID_FRACTION
        set(value) { field = value; rendered = null; invalidate() }

    /** Alpha at the floor line of the reflection. */
    var reflectionStartAlpha: Int = Reflection.GRID_START_ALPHA
        set(value) { field = value; rendered = null; invalidate() }

    /** Gap between photo bottom and reflection top, in px. */
    var gapPx: Float = dp(3f)
        set(value) { field = value; rendered = null; invalidate() }

    private var source: Bitmap? = null
    private var rendered: Bitmap? = null
    private var renderedW = -1
    private var renderedH = -1

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        setShadowLayer(dp(6f), 0f, dp(2f), Color.argb(90, 0, 0, 0))
    }
    private val edgePaint = Paint().apply { color = Color.rgb(158, 168, 178) }

    init {
        // shadowLayer needs a software layer to render reliably.
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        if (attrs != null) {
            val a = context.obtainStyledAttributes(attrs, R.styleable.CrystalPhotoView)
            reflectionFraction = a.getFloat(
                R.styleable.CrystalPhotoView_reflectionFraction, reflectionFraction)
            reflectionStartAlpha = a.getInt(
                R.styleable.CrystalPhotoView_reflectionStartAlpha, reflectionStartAlpha)
            gapPx = a.getDimension(
                R.styleable.CrystalPhotoView_reflectionGap, gapPx)
            a.recycle()
        }
    }

    fun setBitmap(bitmap: Bitmap?) {
        if (source === bitmap) return
        source = bitmap
        rendered = null
        invalidate()
    }

    /** Photo height for the current view height (inverts photo+gap+band). */
    fun photoHeightPx(totalHeight: Int = height): Int {
        if (totalHeight <= 0) return 0
        return ((totalHeight - gapPx) / (1f + reflectionFraction))
            .roundToInt().coerceAtLeast(0)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rendered = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width
        val totalH = height
        if (w <= 0 || totalH <= 0) return
        val photoH = photoHeightPx(totalH)
        if (photoH <= 0) return
        val radius = dp(6f)

        // Soft drop shadow under the photo slab.
        val shadowRect = RectF(0f, 0f, w.toFloat(), photoH.toFloat())
        val path = Path().apply { addRoundRect(shadowRect, radius, radius, Path.Direction.CW) }
        canvas.drawPath(path, shadowPaint)

        val bmp = ensureRendered(w, totalH, photoH)
        if (bmp != null) canvas.drawBitmap(bmp, 0f, 0f, null)

        // Slab edge straddling the photo's bottom edge (~3dp thick).
        canvas.drawRect(0f, photoH - dp(1f), w.toFloat(), photoH + dp(2f), edgePaint)
    }

    private fun ensureRendered(w: Int, totalH: Int, photoH: Int): Bitmap? {
        val cached = rendered
        if (cached != null && renderedW == w && renderedH == totalH) return cached
        val bandH = totalH - gapPx.roundToInt() - photoH
        val out = Bitmap.createBitmap(w, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val crystal = renderCrystal(w, photoH)
        canvas.drawBitmap(crystal, 0f, 0f, null)
        if (source != null && bandH > 0) {
            makeReflectionBitmapFor(crystal, reflectionFraction, reflectionStartAlpha)
                ?.let { reflection ->
                    canvas.drawBitmap(reflection, 0f, (photoH + gapPx), null)
                    reflection.recycle()
                }
        }
        crystal.recycle()
        rendered?.recycle()
        rendered = out
        renderedW = w
        renderedH = totalH
        return out
    }

    /** The photo itself: center-cropped, rounded, glossed, rimmed. */
    private fun renderCrystal(w: Int, h: Int): Bitmap =
        renderCrystalBitmap(source, w, h, dp(6f), dp(1f))

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}

/**
 * The crystal photo rendering shared by [CrystalPhotoView] and
 * [CrystalAlbumCellView]: center-crop into rounded corners, white
 * gloss (alpha 105) fading to 0 by 62% of the height, bright rim.
 */
internal fun renderCrystalBitmap(
    source: Bitmap?,
    w: Int,
    h: Int,
    radiusPx: Float,
    rimWidthPx: Float,
): Bitmap {
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
    val clip = Path().apply { addRoundRect(rect, radiusPx, radiusPx, Path.Direction.CW) }
    canvas.save()
    canvas.clipPath(clip)
    if (source != null && source.width > 0 && source.height > 0) {
        val scale = max(w.toFloat() / source.width, h.toFloat() / source.height)
        val dx = (w - source.width * scale) / 2f
        val dy = (h - source.height * scale) / 2f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
    } else {
        // Placeholder while Glide is in flight: pale crystal slab.
        canvas.drawColor(Color.rgb(216, 221, 226))
    }
    // Crystal gloss: white, alpha 105 at the top fading to 0 by 62%.
    val gloss = Paint().apply {
        shader = LinearGradient(
            0f, 0f, 0f, h * 0.62f,
            Color.argb(105, 255, 255, 255), Color.argb(0, 255, 255, 255),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(rect, gloss)
    canvas.restore()
    // Bright white rim.
    val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = rimWidthPx
        color = Color.argb(220, 255, 255, 255)
    }
    val inset = rim.strokeWidth / 2f
    canvas.drawRoundRect(
        RectF(inset, inset, w - inset, h - inset), radiusPx, radiusPx, rim)
    return out
}

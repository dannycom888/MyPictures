package com.dannycom888.mypictures.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.View
import com.dannycom888.mypictures.model.Reflection
import kotlin.math.roundToInt

/**
 * One home-grid album cell of the v1.0.9 crystal design: crystal
 * cover on top, glass album name (rose face, GOLD wall) and glass
 * count·date line (smoky grey) under it — and the WHOLE cell
 * (cover + text together) mirrored as one reflection below, so the
 * text and cover reflections share one floor line by construction.
 *
 * The cell content is rendered to a bitmap on change; the reflection
 * is derived from that bitmap once (38% band, alpha 125 -> 0, the
 * grid recipe). The view measures its own height:
 * content + 3dp gap + reflection band.
 */
class CrystalAlbumCellView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var nameText: String = ""
        set(value) { if (field != value) { field = value; dirty = true; invalidate() } }
    var metaText: String = ""
        set(value) { if (field != value) { field = value; dirty = true; invalidate() } }

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val namePaint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = 13f * scaledDensity
    }
    private val metaPaint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT
        textSize = 11f * scaledDensity
    }

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        setShadowLayer(6f * density, 0f, 2f * density, Color.argb(90, 0, 0, 0))
    }
    private val edgePaint = Paint().apply { color = Color.rgb(158, 168, 178) }

    private var source: Bitmap? = null
    private var contentBitmap: Bitmap? = null
    private var reflectionBitmap: Bitmap? = null
    private var dirty = true

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    fun setBitmap(bitmap: Bitmap?) {
        if (source === bitmap) return
        source = bitmap
        dirty = true
        invalidate()
    }

    private fun coverHeightPx(): Int = (110f * density).roundToInt()
    private fun gapPx(): Float = 3f * density

    private fun lineHeight(paint: TextPaint): Float =
        paint.fontMetrics.let { it.descent - it.ascent }

    /** Cover + name + meta, the part that gets mirrored as one unit. */
    private fun contentHeightPx(): Int {
        val cover = coverHeightPx()
        val nameTop = cover + 4f * density
        val metaTop = nameTop + lineHeight(namePaint) + 2f * density
        return (metaTop + lineHeight(metaPaint)).roundToInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val content = contentHeightPx()
        val band = Reflection.bandHeight(content, Reflection.GRID_FRACTION)
        setMeasuredDimension(width, content + gapPx().roundToInt() + band)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        dirty = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width
        if (w <= 0 || height <= 0) return
        val coverH = coverHeightPx()
        val radius = 6f * density

        // Soft drop shadow under the cover slab.
        val shadowRect = RectF(0f, 0f, w.toFloat(), coverH.toFloat())
        val path = Path().apply { addRoundRect(shadowRect, radius, radius, Path.Direction.CW) }
        canvas.drawPath(path, shadowPaint)

        if (dirty || contentBitmap == null) rebuild(w)
        val contentH = contentHeightPx()
        contentBitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        // Slab edge straddling the cover's bottom edge (~3dp).
        canvas.drawRect(0f, coverH - density, w.toFloat(), coverH + 2f * density, edgePaint)
        reflectionBitmap?.let { canvas.drawBitmap(it, 0f, contentH + gapPx(), null) }
    }

    private fun rebuild(w: Int) {
        dirty = false
        contentBitmap?.recycle()
        reflectionBitmap?.recycle()
        contentBitmap = null
        reflectionBitmap = null
        if (w <= 0) return
        val coverH = coverHeightPx()
        val contentH = contentHeightPx()
        val content = Bitmap.createBitmap(w, contentH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(content)

        val crystal = renderCrystalBitmap(source, w, coverH, 6f * density, density)
        canvas.drawBitmap(crystal, 0f, 0f, null)
        crystal.recycle()

        val name = ellipsize(nameText, namePaint, w)
        val meta = ellipsize(metaText, metaPaint, w)
        val nameTop = coverH + 4f * density
        GlassText.drawLine(canvas, name, namePaint, top = nameTop,
            faceStops = GlassText.NAME_FACE, wallColor = GlassText.GOLD_WALL,
            density = density)
        val metaTop = nameTop + lineHeight(namePaint) + 2f * density
        GlassText.drawLine(canvas, meta, metaPaint, top = metaTop,
            faceStops = GlassText.SUB_FACE, wallColor = GlassText.SUB_WALL,
            density = density)

        contentBitmap = content
        if (source != null) {
            reflectionBitmap = makeReflectionBitmapFor(
                content, Reflection.GRID_FRACTION, Reflection.GRID_START_ALPHA)
        }
    }

    private fun ellipsize(text: String, paint: TextPaint, width: Int): String {
        if (text.isEmpty() || width <= 0) return text
        return TextUtils.ellipsize(text, paint, width.toFloat(), TextUtils.TruncateAt.END)
            .toString()
    }
}

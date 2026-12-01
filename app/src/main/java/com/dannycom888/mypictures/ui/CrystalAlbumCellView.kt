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
 * One home-grid album cell, v1.0.10 layout (approved sample
 * design/mock-grid-shadowtext4.png): crystal cover on top, the
 * cover's OWN reflection directly under it (band = 38% of the cover
 * height, alpha 125 -> 0 — the album-grid recipe), and the text
 * BELOW the reflection.
 *
 * Grid text is deliberately plain (the user asked for shadow, not
 * glass, in the grid): flat fill with a thin near-black outline
 * around the face and a soft drop shadow — no gradient face, no
 * extrusion wall. The text never appears in any reflection: the
 * reflection bitmap is derived from the crystal cover bitmap alone,
 * before the text is composited.
 *
 * Everything is rendered to one bitmap on change; scrolling only
 * blits. The view measures its own height:
 * cover + gap + reflection band + gap + name + meta (+ shadow room).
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
    private var cellBitmap: Bitmap? = null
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

    /** Cover -> reflection gap: the album-grid recipe (3dp). */
    private fun reflectionGapPx(): Float = 3f * density

    /** Reflection -> text gap (mock: ~3.3dp at sample scale). */
    private fun textGapPx(): Float = 4f * density

    private fun lineHeight(paint: TextPaint): Float =
        paint.fontMetrics.let { it.descent - it.ascent }

    private fun reflectionBandPx(): Int =
        Reflection.bandHeight(coverHeightPx(), Reflection.GRID_FRACTION)

    /** Cover + reflection + text block, the cell's full height. */
    private fun totalHeightPx(): Int {
        val textTop = coverHeightPx() + reflectionGapPx() + reflectionBandPx() + textGapPx()
        val metaTop = textTop + lineHeight(namePaint) + 2f * density
        // +2dp at the bottom so the meta line's drop shadow is not clipped.
        return (metaTop + lineHeight(metaPaint) + 2f * density).roundToInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(width, totalHeightPx())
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

        if (dirty || cellBitmap == null) rebuild(w)
        cellBitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        // Slab edge straddling the cover's bottom edge (~3dp).
        canvas.drawRect(0f, coverH - density, w.toFloat(), coverH + 2f * density, edgePaint)
    }

    private fun rebuild(w: Int) {
        dirty = false
        cellBitmap?.recycle()
        cellBitmap = null
        if (w <= 0) return
        val coverH = coverHeightPx()
        val totalH = totalHeightPx()
        val cell = Bitmap.createBitmap(w, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(cell)

        val crystal = renderCrystalBitmap(source, w, coverH, 6f * density, density)
        canvas.drawBitmap(crystal, 0f, 0f, null)
        // The reflection mirrors the cover ONLY (never the text):
        // derived from the crystal bitmap before text is drawn.
        if (source != null) {
            makeReflectionBitmapFor(
                crystal, Reflection.GRID_FRACTION, Reflection.GRID_START_ALPHA)
                ?.let { reflection ->
                    canvas.drawBitmap(reflection, 0f, coverH + reflectionGapPx(), null)
                    reflection.recycle()
                }
        }
        crystal.recycle()

        // Text below the reflection: flat fill + thin black outline + shadow.
        val nameTop = coverH + reflectionGapPx() + reflectionBandPx() + textGapPx()
        drawGridText(canvas, ellipsize(nameText, namePaint, w), namePaint, top = nameTop,
            fillColor = NAME_COLOR, outlineFraction = NAME_OUTLINE_FRACTION,
            shadowAlpha = NAME_SHADOW_ALPHA)
        val metaTop = nameTop + lineHeight(namePaint) + 2f * density
        drawGridText(canvas, ellipsize(metaText, metaPaint, w), metaPaint, top = metaTop,
            fillColor = META_COLOR, outlineFraction = META_OUTLINE_FRACTION,
            shadowAlpha = META_SHADOW_ALPHA)

        cellBitmap = cell
    }

    /**
     * One line of grid text the v1.0.10 way (mock make_mock11.py
     * shadow_text): a soft shadow (offset ~8% of the text size,
     * blur ~6.5%, colour (35,30,35) at [shadowAlpha]), a thin
     * near-black outline around the face, and a flat fill on top.
     * The stroke pass is drawn at twice the visible width so the
     * half that survives the fill pass matches [outlineFraction]
     * of the text size (mock: name 2px/46px ≈ 4%, meta 1px/36px ≈ 3%).
     */
    private fun drawGridText(
        canvas: Canvas,
        text: String,
        base: TextPaint,
        top: Float,
        fillColor: Int,
        outlineFraction: Float,
        shadowAlpha: Int,
    ) {
        if (text.isEmpty()) return
        val size = base.textSize
        val baseline = top - base.fontMetrics.ascent

        val strokePaint = TextPaint(base).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f * outlineFraction * size
            strokeJoin = Paint.Join.ROUND
            color = OUTLINE_COLOR
        }
        canvas.drawText(text, 0f, baseline, strokePaint)

        val fillPaint = TextPaint(base).apply {
            style = Paint.Style.FILL
            color = fillColor
            setShadowLayer(0.065f * size, 0f, 0.08f * size,
                Color.argb(shadowAlpha, 35, 30, 35))
        }
        canvas.drawText(text, 0f, baseline, fillPaint)
    }

    private fun ellipsize(text: String, paint: TextPaint, width: Int): String {
        if (text.isEmpty() || width <= 0) return text
        return TextUtils.ellipsize(text, paint, width.toFloat(), TextUtils.TruncateAt.END)
            .toString()
    }

    private companion object {
        /** Album name fill (mock rgb (216,27,96)). */
        val NAME_COLOR: Int = Color.rgb(216, 27, 96)

        /** Count·date fill (mock rgb (110,116,122)). */
        val META_COLOR: Int = Color.rgb(110, 116, 122)

        /** Face outline (mock rgb (22,22,26)). */
        val OUTLINE_COLOR: Int = Color.rgb(22, 22, 26)

        const val NAME_OUTLINE_FRACTION = 0.04f
        const val META_OUTLINE_FRACTION = 0.03f
        const val NAME_SHADOW_ALPHA = 120
        const val META_SHADOW_ALPHA = 95
    }
}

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
 * One home-grid album cell: crystal cover on top, the cover's OWN
 * reflection directly under it (band = 38% of the cover height,
 * alpha 125 -> 0 — the album-grid recipe), and the text BELOW the
 * reflection (layout settled in v1.0.10).
 *
 * Since v1.0.11 (approved sample design/mock-crystal-outline.png)
 * the grid text uses the same crystal-glass recipe as the list
 * ([GlassText]). v1.0.12 (design/mock-reflection-inner.png): the
 * name's gold extruded wall is GONE (user rule: no gold edge, just a
 * light shadow) — rose gradient face + a hairline near-black outline
 * INSIDE the glyph (~1% of the text size) + light shadow; the dark
 * count·date line is smoky grey glass with NO outline (user rule:
 * dark text gets only a lighter shadow). The text never appears in any
 * reflection: the reflection bitmap is derived from the crystal
 * cover bitmap alone, before the text is composited.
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
        // Bottom slack so the meta line's glass wall + soft shadow
        // (v1.0.11: deeper than the old flat text's shadow) is not clipped.
        return (metaTop + lineHeight(metaPaint) + 4f * density).roundToInt()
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

        // Text below the reflection: crystal glass, the shared list
        // recipe at grid scale — inner outline on the coloured name
        // only; v1.0.12: name has NO gold wall, just a light shadow
        // in the same tier as the sub-lines.
        val nameTop = coverH + reflectionGapPx() + reflectionBandPx() + textGapPx()
        GlassText.drawLine(canvas, ellipsize(nameText, namePaint, w), namePaint, top = nameTop,
            faceStops = GlassText.NAME_FACE, wallColor = GlassText.NO_WALL,
            density = density, outlineFraction = GlassText.GRID_OUTLINE_FRACTION,
            shadowAlpha = GlassText.SUB_SHADOW_ALPHA,
            shadowLiftDp = GlassText.SUB_SHADOW_LIFT_DP)
        val metaTop = nameTop + lineHeight(namePaint) + 2f * density
        // Dark sub-line: NO outline (user rule), only a lighter shadow.
        GlassText.drawLine(canvas, ellipsize(metaText, metaPaint, w), metaPaint, top = metaTop,
            faceStops = GlassText.SUB_FACE, wallColor = GlassText.SUB_WALL,
            density = density, outlineFraction = GlassText.NO_OUTLINE,
            shadowAlpha = GlassText.SUB_SHADOW_ALPHA,
            shadowLiftDp = GlassText.SUB_SHADOW_LIFT_DP)

        cellBitmap = cell
    }

    private fun ellipsize(text: String, paint: TextPaint, width: Int): String {
        if (text.isEmpty() || width <= 0) return text
        return TextUtils.ellipsize(text, paint, width.toFloat(), TextUtils.TruncateAt.END)
            .toString()
    }
}

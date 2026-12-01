package com.dannycom888.mypictures.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.View
import com.dannycom888.mypictures.model.Reflection
import kotlin.math.roundToInt

/**
 * The album-row text block of the v1.0.9 crystal design (mock
 * design/make_mock7.py): three glass lines spread over the same
 * height as the cover — album name on top, path in the middle,
 * count·date at the bottom — plus their joint reflection below,
 * starting on the same floor line as the cover's reflection.
 *
 * Glass lettering per line (the mock's glass_line): a soft blurred
 * shadow copy, a translucent extruded "wall" under the face (GOLD
 * for the name — the color the user picked — grey for the sub-lines),
 * a vertical-gradient face, a white top rim and a white sheen.
 * The block is rendered to a bitmap on text/size change only.
 */
class GlassAlbumTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var nameText: String = ""
        set(value) { if (field != value) { field = value; dirty = true; invalidate() } }
    var pathText: String = ""
        set(value) { if (field != value) { field = value; dirty = true; invalidate() } }
    var metaText: String = ""
        set(value) { if (field != value) { field = value; dirty = true; invalidate() } }

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val namePaint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = 20f * scaledDensity
    }
    private val subPaint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT
        textSize = 13f * scaledDensity
    }

    private var blockBitmap: Bitmap? = null
    private var reflectionBitmap: Bitmap? = null
    private var dirty = true

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        dirty = true
    }

    /** Text-block height: view height minus gap minus reflection band. */
    fun blockHeightPx(totalHeight: Int = height): Int {
        if (totalHeight <= 0) return 0
        val gap = gapPx()
        return ((totalHeight - gap) / (1f + Reflection.LIST_FRACTION))
            .roundToInt().coerceAtLeast(0)
    }

    private fun gapPx(): Float = 6f * density

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        if (dirty || blockBitmap == null) rebuild()
        val blockH = blockHeightPx()
        blockBitmap?.let { canvas.drawBitmap(it, 0f, 0f, null) }
        reflectionBitmap?.let { canvas.drawBitmap(it, 0f, blockH + gapPx(), null) }
    }

    private fun rebuild() {
        dirty = false
        blockBitmap?.recycle()
        reflectionBitmap?.recycle()
        blockBitmap = null
        reflectionBitmap = null
        val w = width
        val blockH = blockHeightPx()
        if (w <= 0 || blockH <= 0) return
        val block = Bitmap.createBitmap(w, blockH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(block)

        val name = ellipsize(nameText, namePaint, w)
        val path = ellipsize(pathText, subPaint, w)
        val meta = ellipsize(metaText, subPaint, w)

        // Name: top-aligned with the cover top.
        GlassText.drawLine(canvas, name, namePaint, top = 0f,
            faceStops = GlassText.NAME_FACE, wallColor = GlassText.GOLD_WALL,
            density = density, outlineFraction = GlassText.NAME_OUTLINE_FRACTION)
        // Path: mock places it at ~40% of the block height. Dark
        // sub-lines get NO outline (user rule), only a lighter shadow.
        GlassText.drawLine(canvas, path, subPaint, top = blockH * 0.40f,
            faceStops = GlassText.SUB_FACE, wallColor = GlassText.SUB_WALL,
            density = density, outlineFraction = GlassText.NO_OUTLINE,
            shadowAlpha = GlassText.SUB_SHADOW_ALPHA,
            shadowLiftDp = GlassText.SUB_SHADOW_LIFT_DP)
        // Meta: bottom-aligned with the cover bottom.
        val metaHeight = subPaint.fontMetrics.let { it.descent - it.ascent }
        GlassText.drawLine(canvas, meta, subPaint, top = blockH - metaHeight - 2f * density,
            faceStops = GlassText.SUB_FACE, wallColor = GlassText.SUB_WALL,
            density = density, outlineFraction = GlassText.NO_OUTLINE,
            shadowAlpha = GlassText.SUB_SHADOW_ALPHA,
            shadowLiftDp = GlassText.SUB_SHADOW_LIFT_DP)

        blockBitmap = block
        reflectionBitmap = makeReflectionBitmapFor(
            block, Reflection.LIST_FRACTION, Reflection.TEXT_START_ALPHA)
    }

    private fun ellipsize(text: String, paint: TextPaint, width: Int): String {
        if (text.isEmpty() || width <= 0) return text
        return TextUtils.ellipsize(text, paint, width.toFloat(), TextUtils.TruncateAt.END)
            .toString()
    }

}

/**
 * The shared glass-lettering recipe (mock glass_line), used by the
 * album list rows and the home-grid cells: soft shadow copy, bright
 * top rim, translucent extruded wall, gradient face, white sheen.
 * Since v1.0.11 (mock crystal_outlined) the face is also ringed by
 * a thin near-black outline, [drawLine]'s outlineFraction.
 */
internal object GlassText {

    // Mock glass_line stops (alpha included), name: rose glass.
    val NAME_FACE = intArrayOf(
        Color.argb(235, 255, 205, 228),
        Color.argb(225, 244, 110, 165),
        Color.argb(235, 199, 32, 96),
    )
    // Sub-lines: smoky grey glass.
    val SUB_FACE = intArrayOf(
        Color.argb(225, 214, 220, 226),
        Color.argb(220, 146, 154, 163),
        Color.argb(225, 104, 112, 121),
    )
    // The wall color the user picked from the 5-color comparison.
    val GOLD_WALL = Color.argb(150, 178, 124, 24)
    val SUB_WALL = Color.argb(150, 110, 118, 126)

    // v1.0.11: thin near-black outline ringing the face (mock
    // crystal_outlined: a dilated near-black mask peeking out around
    // the glyph, the glass gradient inside it). Visible ring width
    // as a fraction of the text size — name ~3% in the list (mock
    // 2px/62px), ~2% in the grid (1px/46px). Kept deliberately finer
    // than the v1.0.10 grid's rejected 4%.
    // The outline goes on the COLOURED album name ONLY (user rule):
    // the dark sub-lines get no outline, just a lighter shadow
    // (SUB_SHADOW_ALPHA / SUB_SHADOW_LIFT_DP vs the name's 90 / 1.3dp).
    val OUTLINE_COLOR = Color.rgb(22, 22, 26)
    const val NAME_OUTLINE_FRACTION = 0.03f
    const val GRID_OUTLINE_FRACTION = 0.02f
    const val NO_OUTLINE = 0f
    const val NAME_SHADOW_ALPHA = 90
    const val NAME_SHADOW_LIFT_DP = 1.3f
    const val SUB_SHADOW_ALPHA = 45
    const val SUB_SHADOW_LIFT_DP = 0.6f

    /** One glass line with its top at [top]. */
    fun drawLine(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        top: Float,
        faceStops: IntArray,
        wallColor: Int,
        density: Float,
        outlineFraction: Float,
        shadowAlpha: Int = NAME_SHADOW_ALPHA,
        shadowLiftDp: Float = NAME_SHADOW_LIFT_DP,
    ) {
        if (text.isEmpty()) return
        val fm = paint.fontMetrics
        val baseline = top - fm.ascent
        val textTop = baseline + fm.ascent
        val textBottom = baseline + fm.descent
        val depth = (paint.textSize * 0.145f).roundToInt().coerceAtLeast(1)

        val savedShader = paint.shader
        val savedColor = paint.color
        paint.shader = null

        // Soft shadow copy (mock: (40,30,40), blurred, offset down).
        // Sub-lines pass a lower alpha and a smaller lift: visibly
        // lighter than the name's shadow.
        paint.setShadowLayer(
            3f * density, 0.7f * density, depth + shadowLiftDp * density,
            Color.argb(shadowAlpha, 40, 30, 40),
        )
        paint.color = Color.argb(shadowAlpha, 40, 30, 40)
        canvas.drawText(text, 0f, baseline, paint)
        paint.clearShadowLayer()

        // Bright top rim peeking above the face.
        paint.color = Color.argb(200, 255, 255, 255)
        canvas.drawText(text, 0f, baseline - 0.7f * density, paint)

        // Extruded wall (the picked color), translucent.
        paint.color = wallColor
        for (dy in depth downTo 1) {
            canvas.drawText(text, 0f, baseline + dy, paint)
        }

        // Thin black outline ringing the face: a STROKE pass centred
        // on the glyph edge at twice the visible ring width — the
        // gradient face drawn next covers its inner half, leaving a
        // fine near-black ring around the glass face.
        if (outlineFraction > 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * outlineFraction * paint.textSize
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = OUTLINE_COLOR
            canvas.drawText(text, 0f, baseline, paint)
            paint.style = Paint.Style.FILL
            paint.strokeJoin = Paint.Join.MITER
        }

        // Gradient face.
        paint.color = Color.WHITE
        paint.shader = LinearGradient(
            0f, textTop, 0f, textBottom,
            faceStops, floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawText(text, 0f, baseline, paint)

        // White sheen over the upper part of the face.
        paint.shader = LinearGradient(
            0f, textTop, 0f, textBottom,
            intArrayOf(
                Color.argb(140, 255, 255, 255),
                Color.argb(40, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
            ),
            floatArrayOf(0f, 0.4f, 0.65f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawText(text, 0f, baseline, paint)

        paint.shader = savedShader
        paint.color = savedColor
    }
}

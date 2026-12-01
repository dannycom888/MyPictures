package com.dannycom888.mypictures.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView
import kotlin.math.roundToInt

/**
 * Single-line glass lettering for the action-bar title (v1.0.9;
 * mock glass_line in design/make_mock7.py): white glass face with a
 * vertical gradient, a slate wall extruded below, a bright top rim,
 * a white sheen and a soft shadow — drawn by re-drawing the view's
 * own layout with different paints, so ellipsize/wrapping behavior
 * stays exactly TextView's.
 */
class GlassTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : AppCompatTextView(context, attrs) {

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        setTextColor(Color.WHITE)
    }

    override fun onDraw(canvas: Canvas) {
        val layout = layout ?: return
        val paint = paint
        val density = resources.displayMetrics.density
        val depth = (paint.textSize * 0.08f).roundToInt().coerceAtLeast(1)
        val height = layout.height.toFloat()

        val savedShader = paint.shader
        val savedColor = paint.color
        canvas.save()
        canvas.translate(paddingLeft.toFloat(), paddingTop.toFloat())

        // Soft shadow copy.
        paint.shader = null
        paint.setShadowLayer(
            1.3f * density, 0.7f * density, depth + 1.3f * density,
            Color.argb(90, 40, 30, 40),
        )
        paint.color = Color.argb(90, 40, 30, 40)
        layout.draw(canvas)
        paint.clearShadowLayer()

        // Bright top rim.
        canvas.save()
        canvas.translate(0f, -0.7f * density)
        paint.color = Color.argb(200, 255, 255, 255)
        layout.draw(canvas)
        canvas.restore()

        // Slate wall extrusion (mock wall (58,74,86), alpha 150).
        paint.color = Color.argb(150, 58, 74, 86)
        for (dy in depth downTo 1) {
            canvas.save()
            canvas.translate(0f, dy.toFloat())
            layout.draw(canvas)
            canvas.restore()
        }

        // White glass face: (255,255,255) -> (216,230,238) -> (165,186,199).
        paint.color = Color.WHITE
        paint.shader = LinearGradient(
            0f, 0f, 0f, height,
            intArrayOf(
                Color.argb(255, 255, 255, 255),
                Color.argb(245, 216, 230, 238),
                Color.argb(245, 165, 186, 199),
            ),
            floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        layout.draw(canvas)

        // Sheen over the upper part.
        paint.shader = LinearGradient(
            0f, 0f, 0f, height,
            intArrayOf(
                Color.argb(140, 255, 255, 255),
                Color.argb(40, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
                Color.argb(0, 255, 255, 255),
            ),
            floatArrayOf(0f, 0.4f, 0.65f, 1f), Shader.TileMode.CLAMP,
        )
        layout.draw(canvas)

        paint.shader = savedShader
        paint.color = savedColor
        canvas.restore()
    }
}

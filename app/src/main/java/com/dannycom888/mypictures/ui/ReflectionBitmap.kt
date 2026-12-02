package com.dannycom888.mypictures.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import com.dannycom888.mypictures.model.Reflection

/**
 * Builds a reflection bitmap from [source]: the source flipped
 * vertically, cropped to the reflection band (height = [fraction] of
 * the source height, see [Reflection]), with alpha fading linearly
 * from [startAlpha] at the floor line to 0 at
 * [Reflection.FADE_END_FRACTION] of the band height (v1.0.12 plan C,
 * mock reflect2: the band's lower third stays fully transparent) —
 * the band height and start alpha are unchanged.
 * Rendered once per bitmap/text change, never per frame.
 */
internal fun makeReflectionBitmapFor(source: Bitmap, fraction: Float, startAlpha: Int): Bitmap? {
    val w = source.width
    val bandH = Reflection.bandHeight(source.height, fraction)
    if (w <= 0 || bandH <= 0) return null
    val out = Bitmap.createBitmap(w, bandH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val matrix = Matrix().apply {
        setScale(1f, -1f)
        postTranslate(0f, source.height.toFloat())
    }
    canvas.drawBitmap(source, matrix, null)
    val fade = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        // Gradient end at FADE_END_FRACTION of the band; CLAMP keeps
        // alpha 0 from there to the bottom of the band.
        shader = LinearGradient(
            0f, 0f, 0f, bandH * Reflection.FADE_END_FRACTION,
            Color.argb(startAlpha, 0, 0, 0), Color.argb(0, 0, 0, 0),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, w.toFloat(), bandH.toFloat(), fade)
    return out
}

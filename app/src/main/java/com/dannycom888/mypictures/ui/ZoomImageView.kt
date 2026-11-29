package com.dannycom888.mypictures.ui

import android.content.Context
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.RectF
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView
import com.dannycom888.mypictures.model.PanEdge
import kotlin.math.max
import kotlin.math.min

/**
 * Full-screen photo view: pinch to zoom, TWO-FINGER ROTATION to view
 * the photo at any angle, double-tap to toggle zoom, drag to pan when
 * zoomed/rotated, single tap toggles the viewer's toolbars.
 *
 * Rotation and zoom are VIEW POSTURE ONLY — they live in this view's
 * image matrix, nothing is ever written back to the photo file.
 * Reset rule: resetZoom() (double-tap, page change via a fresh bind,
 * leaving the viewer) zeroes BOTH the scale and the rotation angle.
 *
 * Gesture conflict rule: in the untouched fit state, horizontal
 * drags page photos via ViewPager2. While zoomed or rotated,
 * single-finger drags pan the photo — clamped by [PanEdge] so the
 * (possibly rotated) bounding box stops exactly at the viewport
 * edges — and once the drag direction's edge is reached, the rest
 * of the gesture is handed back to ViewPager2
 * (requestDisallowInterceptTouchEvent(false)) so a continued
 * horizontal swipe still turns the page. Hand-off is sticky for
 * the rest of that gesture; the new page rebinds via resetZoom()
 * and starts from the fit state as usual.
 */
class ZoomImageView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null,
) : AppCompatImageView(context, attrs) {

    var onSingleTap: (() -> Unit)? = null

    private var scale = 1f
    /** Accumulated two-finger rotation in degrees (view posture only). */
    private var rotationDeg = 0f
    private val gestureMatrix = Matrix()
    private val baseMatrix = Matrix()
    private var lastPan = PointF()
    private var panning = false
    /**
     * True once this gesture's remaining drags have been handed back
     * to ViewPager2 at a pan edge; the view must not re-grab them.
     * Reset on ACTION_DOWN / ACTION_UP / ACTION_CANCEL.
     */
    private var handedOff = false
    // Two-pointer tracking for rotation + two-finger pan.
    private var lastTwoFingerAngle = 0f
    private var lastTwoFingerMid = PointF()
    private var twoFingerActive = false

    private val scaleDetector = ScaleGestureDetector(context, object :
        ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val factor = detector.scaleFactor
            val newScale = (scale * factor).coerceIn(1f, 5f)
            val applied = newScale / scale
            scale = newScale
            gestureMatrix.postScale(applied, applied, detector.focusX, detector.focusY)
            applyMatrix()
            return true
        }
    })

    private val tapDetector = GestureDetector(context, object :
        GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            onSingleTap?.invoke()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (scale > 1.01f || kotlin.math.abs(rotationDeg) > 0.5f) {
                // Double-tap reset clears rotation as well as zoom.
                resetZoom()
            } else {
                val target = 2.5f
                gestureMatrix.postScale(target / scale, target / scale, e.x, e.y)
                scale = target
                applyMatrix()
            }
            return true
        }
    })

    init {
        scaleType = ScaleType.MATRIX
    }

    override fun setImageDrawable(drawable: android.graphics.drawable.Drawable?) {
        super.setImageDrawable(drawable)
        resetZoom()
    }

    /** Full reset: scale back to 1 AND rotation angle back to 0. */
    fun resetZoom() {
        scale = 1f
        rotationDeg = 0f
        gestureMatrix.reset()
        computeBase()
        applyMatrix()
    }

    /** True while the photo is zoomed or rotated away from the fit state. */
    fun isTransformed(): Boolean = scale > 1.01f || kotlin.math.abs(rotationDeg) > 0.5f

    private fun computeBase() {
        baseMatrix.reset()
        val d = drawable ?: return
        if (d.intrinsicWidth <= 0 || width <= 0) return
        val scaleFit = min(
            width.toFloat() / d.intrinsicWidth,
            height.toFloat() / d.intrinsicHeight,
        )
        val dx = (width - d.intrinsicWidth * scaleFit) / 2f
        val dy = (height - d.intrinsicHeight * scaleFit) / 2f
        baseMatrix.setScale(scaleFit, scaleFit)
        baseMatrix.postTranslate(dx, dy)
    }

    private fun applyMatrix() {
        val m = Matrix(baseMatrix)
        m.postConcat(gestureMatrix)
        imageMatrix = m
        // Zoomed or rotated: consume pans ourselves (no paging yet).
        // Untouched fit state: let ViewPager2 page to next/prev photo.
        // After an edge hand-off the pager owns this gesture — never
        // re-grab it from a matrix update.
        if (!handedOff) {
            parent?.requestDisallowInterceptTouchEvent(isTransformed())
        }
    }

    /**
     * The drawable's on-screen bounding box under the current matrix
     * (base fit + gesture). Rotation included: Matrix.mapRect returns
     * the axis-aligned box of the rotated corners, which is exactly
     * what the edge hand-off math works on.
     */
    private fun displayRect(): RectF {
        val d = drawable ?: return RectF()
        val rect = RectF(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        val m = Matrix(baseMatrix)
        m.postConcat(gestureMatrix)
        m.mapRect(rect)
        return rect
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeBase()
        applyMatrix()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        tapDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastPan = PointF(event.x, event.y)
                panning = true
                handedOff = false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount == 2) {
                    twoFingerActive = true
                    lastTwoFingerAngle = angleBetween(event)
                    lastTwoFingerMid = midPoint(event)
                    // Two fingers down means transform, not paging.
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (twoFingerActive && event.pointerCount == 2) {
                    // Rotation: angle delta of the two-finger line,
                    // rotated about the moving two-finger midpoint.
                    val angle = angleBetween(event)
                    var delta = angle - lastTwoFingerAngle
                    if (delta > 180f) delta -= 360f
                    if (delta < -180f) delta += 360f
                    val mid = midPoint(event)
                    if (kotlin.math.abs(delta) > 0.1f) {
                        gestureMatrix.postRotate(delta, mid.x, mid.y)
                        rotationDeg += delta
                    }
                    // Two-finger pan follows the midpoint.
                    gestureMatrix.postTranslate(mid.x - lastTwoFingerMid.x, mid.y - lastTwoFingerMid.y)
                    lastTwoFingerAngle = angle
                    lastTwoFingerMid = mid
                    applyMatrix()
                } else if (panning && event.pointerCount == 1) {
                    val dx = event.x - lastPan.x
                    val dy = event.y - lastPan.y
                    lastPan = PointF(event.x, event.y)
                    if (isTransformed() && !handedOff) {
                        val rect = displayRect()
                        val r = PanEdge.clamp(
                            rect.left, rect.top, rect.right, rect.bottom,
                            width.toFloat(), height.toFloat(), dx, dy,
                        )
                        // Edge hand-off, judged on the pre-move box:
                        // dragging left (toward next) with the right
                        // edge already reached — or the mirror image —
                        // means this direction can pan no further, so
                        // give the rest of the gesture to ViewPager2.
                        // The pager then intercepts a following MOVE
                        // and this view receives ACTION_CANCEL.
                        if ((dx < 0f && r.atRightEdge) || (dx > 0f && r.atLeftEdge)) {
                            handedOff = true
                            parent?.requestDisallowInterceptTouchEvent(false)
                        } else if (r.dx != 0f || r.dy != 0f) {
                            // Pan, clamped so the box lands exactly on
                            // an edge — the at-edge state above is
                            // therefore always reachable mid-swipe.
                            gestureMatrix.postTranslate(r.dx, r.dy)
                            applyMatrix()
                        }
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (event.pointerCount <= 2) {
                    twoFingerActive = false
                    // Re-anchor single-finger pan on the remaining finger.
                    val remaining = if (event.actionIndex == 0) 1 else 0
                    if (remaining < event.pointerCount) {
                        lastPan = PointF(event.getX(remaining), event.getY(remaining))
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                panning = false
                twoFingerActive = false
                handedOff = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }

    private fun angleBetween(event: MotionEvent): Float {
        val dx = event.getX(1) - event.getX(0)
        val dy = event.getY(1) - event.getY(0)
        return Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
    }

    private fun midPoint(event: MotionEvent): PointF =
        PointF((event.getX(0) + event.getX(1)) / 2f, (event.getY(0) + event.getY(1)) / 2f)

    /** Current zoom factor (1 = fit). */
    fun currentScale(): Float = max(1f, scale)
}

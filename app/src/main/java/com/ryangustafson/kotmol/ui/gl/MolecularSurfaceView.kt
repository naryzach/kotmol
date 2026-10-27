package com.ryangustafson.kotmol.ui.gl

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import kotlin.math.sqrt

class MolecularSurfaceView(context: Context) : GLSurfaceView(context) {

    val renderer = MolecularRenderer()

    var onSingleTapListener: (() -> Unit)? = null
    var onAtomFocusedListener: ((com.ryangustafson.kotmol.data.model.Atom?) -> Unit)? = null
    var onFocusedHBondsUpdatedListener: ((List<FocusedHBond>) -> Unit)? = null

    var isAutoSpinning: Boolean
        get() = renderer.isAutoSpinning
        set(value) {
            renderer.isAutoSpinning = value
            renderMode = if (value) RENDERMODE_CONTINUOUSLY else RENDERMODE_WHEN_DIRTY
            if (!value) requestRender()
        }

    private var lastSingleTouchX = 0f
    private var lastSingleTouchY = 0f
    private var lastFocusX = 0f
    private var lastFocusY = 0f
    private var lastSpan = 0f
    private var isMultiTouch = false

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            val picked = renderer.pickAtom(e.x, e.y)
            if (picked != null) {
                renderer.focusOnAtom(picked)
                onAtomFocusedListener?.invoke(picked)
            } else {
                if (renderer.focusedAtom != null) {
                    renderer.restoreOverview()
                    onAtomFocusedListener?.invoke(null)
                } else {
                    onSingleTapListener?.invoke()
                }
            }
            requestRender()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            renderer.restoreOverview()
            renderer.resetCamera()
            onAtomFocusedListener?.invoke(null)
            requestRender()
            return true
        }
    })

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY

        renderer.onAnimationStep = {
            requestRender()
        }
        renderer.onAtomFocused = { atom ->
            post { onAtomFocusedListener?.invoke(atom) }
        }
        renderer.onFocusedHBondsUpdated = { bonds ->
            post { onFocusedHBondsUpdatedListener?.invoke(bonds) }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isMultiTouch = false
                lastSingleTouchX = event.x
                lastSingleTouchY = event.y
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    isMultiTouch = true
                    val x0 = event.getX(0)
                    val y0 = event.getY(0)
                    val x1 = event.getX(1)
                    val y1 = event.getY(1)

                    lastFocusX = (x0 + x1) * 0.5f
                    lastFocusY = (y0 + y1) * 0.5f

                    val dx = x0 - x1
                    val dy = y0 - y1
                    lastSpan = sqrt(dx * dx + dy * dy).coerceAtLeast(1.0f)
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2 && isMultiTouch) {
                    val x0 = event.getX(0)
                    val y0 = event.getY(0)
                    val x1 = event.getX(1)
                    val y1 = event.getY(1)

                    val curFocusX = (x0 + x1) * 0.5f
                    val curFocusY = (y0 + y1) * 0.5f

                    // 1:1 Translation Tracking (Exact physical pixel matching)
                    val panDx = curFocusX - lastFocusX
                    val panDy = curFocusY - lastFocusY

                    val unitsPerPixel = renderer.getWorldUnitsPerPixel()
                    renderer.panX += panDx * unitsPerPixel
                    renderer.panY -= panDy * unitsPerPixel

                    // Continuous Pinch Zoom without artificial OS min-span thresholds
                    val dx = x0 - x1
                    val dy = y0 - y1
                    val curSpan = sqrt(dx * dx + dy * dy).coerceAtLeast(1.0f)

                    if (lastSpan > 5.0f && curSpan > 5.0f) {
                        val ratio = curSpan / lastSpan
                        if (ratio > 0f) {
                            val factor = if (ratio < 1.0f) {
                                // Boost inward travel so zooming out is rapid and doesn't stall
                                1.0f - (1.0f - ratio) * 1.6f
                            } else {
                                1.0f + (ratio - 1.0f) * 1.3f
                            }.coerceIn(0.1f, 3.0f)

                            renderer.zoom = (renderer.zoom * factor).coerceIn(0.01f, 80.0f)
                        }
                    }

                    lastFocusX = curFocusX
                    lastFocusY = curFocusY
                    lastSpan = curSpan
                    requestRender()

                } else if (event.pointerCount == 1 && !isMultiTouch) {
                    // Single finger: 3D orbit rotate
                    val dx = event.x - lastSingleTouchX
                    val dy = event.y - lastSingleTouchY

                    renderer.rotY += dx * 0.35f
                    renderer.rotX += dy * 0.35f
                    requestRender()

                    lastSingleTouchX = event.x
                    lastSingleTouchY = event.y
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                // One finger lifted: anchor remaining finger to prevent orbit jumping
                val liftingIndex = event.actionIndex
                val remainingIndex = if (liftingIndex == 0) 1 else 0
                if (event.pointerCount > 1) {
                    lastSingleTouchX = event.getX(remainingIndex)
                    lastSingleTouchY = event.getY(remainingIndex)
                }
                isMultiTouch = false
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isMultiTouch = false
            }
        }

        return true
    }
}

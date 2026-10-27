package com.ryangustafson.kotmol.ui.gl

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector

class MolecularSurfaceView(context: Context) : GLSurfaceView(context) {

    val renderer = MolecularRenderer()

    var onSingleTapListener: (() -> Unit)? = null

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
    private var isPinching = false

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            isPinching = true
            lastFocusX = detector.focusX
            lastFocusY = detector.focusY
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val focusX = detector.focusX
            val focusY = detector.focusY

            // 1:1 exact pixel translation matching finger movement
            val dx = focusX - lastFocusX
            val dy = focusY - lastFocusY

            val unitsPerPixel = renderer.getWorldUnitsPerPixel()
            renderer.panX += dx * unitsPerPixel
            renderer.panY -= dy * unitsPerPixel

            // Smooth pinch zoom scaling: boost inward pinch travel so zooming out doesn't stop
            val factor = detector.scaleFactor
            if (factor > 0f) {
                val adjustedFactor = if (factor < 1.0f) {
                    1.0f - (1.0f - factor) * 1.75f
                } else {
                    1.0f + (factor - 1.0f) * 1.25f
                }.coerceIn(0.1f, 3.0f)

                renderer.zoom = (renderer.zoom * adjustedFactor).coerceIn(0.015f, 60.0f)
            }

            lastFocusX = focusX
            lastFocusY = focusY

            requestRender()
            return true
        }

        override fun onScaleEnd(detector: ScaleGestureDetector) {
            isPinching = false
        }
    })

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            onSingleTapListener?.invoke()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            renderer.resetCamera()
            requestRender()
            return true
        }
    })

    init {
        setEGLContextClientVersion(2)
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        scaleDetector.onTouchEvent(event)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastSingleTouchX = event.x
                lastSingleTouchY = event.y
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    lastFocusX = (event.getX(0) + event.getX(1)) * 0.5f
                    lastFocusY = (event.getY(0) + event.getY(1)) * 0.5f
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount == 1 && !isPinching) {
                    // Single finger: 3D orbit rotate
                    val dx = event.x - lastSingleTouchX
                    val dy = event.y - lastSingleTouchY

                    renderer.rotY += dx * 0.35f
                    renderer.rotX += dy * 0.35f
                    requestRender()

                    lastSingleTouchX = event.x
                    lastSingleTouchY = event.y
                } else if (event.pointerCount >= 2 && !isPinching) {
                    // Two fingers before scale threshold or after scale: 1:1 translation
                    val curFocusX = (event.getX(0) + event.getX(1)) * 0.5f
                    val curFocusY = (event.getY(0) + event.getY(1)) * 0.5f

                    val dx = curFocusX - lastFocusX
                    val dy = curFocusY - lastFocusY

                    val unitsPerPixel = renderer.getWorldUnitsPerPixel()
                    renderer.panX += dx * unitsPerPixel
                    renderer.panY -= dy * unitsPerPixel
                    requestRender()

                    lastFocusX = curFocusX
                    lastFocusY = curFocusY
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                val liftingIndex = event.actionIndex
                val remainingIndex = if (liftingIndex == 0) 1 else 0
                if (event.pointerCount > 1) {
                    lastSingleTouchX = event.getX(remainingIndex)
                    lastSingleTouchY = event.getY(remainingIndex)
                }
            }
        }

        return true
    }
}

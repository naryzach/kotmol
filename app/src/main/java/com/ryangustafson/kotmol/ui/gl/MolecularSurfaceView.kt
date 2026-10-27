package com.ryangustafson.kotmol.ui.gl

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector

class MolecularSurfaceView(context: Context) : GLSurfaceView(context) {

    val renderer = MolecularRenderer()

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

            // Simultaneous 2-finger pan
            val dx = focusX - lastFocusX
            val dy = focusY - lastFocusY

            val panSensitivity = 0.05f / (renderer.zoom.coerceAtLeast(0.3f))
            renderer.panX += dx * panSensitivity
            renderer.panY -= dy * panSensitivity

            // Zoom scaling
            renderer.zoom = (renderer.zoom * detector.scaleFactor).coerceIn(0.1f, 35.0f)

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
                // Second finger placed down: anchor multi-touch focal point
                if (event.pointerCount >= 2) {
                    lastFocusX = (event.getX(0) + event.getX(1)) * 0.5f
                    lastFocusY = (event.getY(0) + event.getY(1)) * 0.5f
                }
            }

            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount == 1 && !isPinching) {
                    // Single Finger Drag: 3D Orbit Rotate
                    val dx = event.x - lastSingleTouchX
                    val dy = event.y - lastSingleTouchY

                    renderer.rotY += dx * 0.35f
                    renderer.rotX += dy * 0.35f
                    requestRender()

                    lastSingleTouchX = event.x
                    lastSingleTouchY = event.y
                } else if (event.pointerCount >= 2 && !isPinching) {
                    // Two fingers moving before scale begins
                    val curFocusX = (event.getX(0) + event.getX(1)) * 0.5f
                    val curFocusY = (event.getY(0) + event.getY(1)) * 0.5f

                    val dx = curFocusX - lastFocusX
                    val dy = curFocusY - lastFocusY

                    val panSensitivity = 0.05f / (renderer.zoom.coerceAtLeast(0.3f))
                    renderer.panX += dx * panSensitivity
                    renderer.panY -= dy * panSensitivity
                    requestRender()

                    lastFocusX = curFocusX
                    lastFocusY = curFocusY
                }
            }

            MotionEvent.ACTION_POINTER_UP -> {
                // One finger lifted: re-anchor the remaining finger so single-finger orbit doesn't jump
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

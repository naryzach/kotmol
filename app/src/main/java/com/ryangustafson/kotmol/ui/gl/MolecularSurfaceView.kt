package com.ryangustafson.kotmol.ui.gl

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import kotlin.math.sqrt

class MolecularSurfaceView(context: Context) : GLSurfaceView(context) {

    val renderer = MolecularRenderer()

    private var previousX = 0f
    private var previousY = 0f
    private var isScaling = false

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            isScaling = true
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            renderer.zoom = (renderer.zoom * detector.scaleFactor).coerceIn(0.2f, 15.0f)
            requestRender()
            return true
        }

        override fun onScaleEnd(detector: ScaleGestureDetector) {
            isScaling = false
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

        val pointerCount = event.pointerCount

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                previousX = event.x
                previousY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isScaling) {
                    if (pointerCount == 1) {
                        // 1 Finger Drag: Orbit Rotate
                        val dx = event.x - previousX
                        val dy = event.y - previousY

                        renderer.rotY += dx * 0.4f
                        renderer.rotX += dy * 0.4f
                        requestRender()
                    } else if (pointerCount == 2) {
                        // 2 Finger Drag: 2D Viewport Pan
                        val x = (event.getX(0) + event.getX(1)) * 0.5f
                        val y = (event.getY(0) + event.getY(1)) * 0.5f

                        val dx = x - previousX
                        val dy = y - previousY

                        val panFactor = 0.02f / renderer.zoom
                        renderer.panX += dx * panFactor
                        renderer.panY -= dy * panFactor
                        requestRender()
                    }
                }
                previousX = if (pointerCount == 2) (event.getX(0) + event.getX(1)) * 0.5f else event.x
                previousY = if (pointerCount == 2) (event.getY(0) + event.getY(1)) * 0.5f else event.y
            }
        }
        return true
    }
}

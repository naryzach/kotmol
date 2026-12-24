package com.ryangustafson.kotmol

import com.ryangustafson.kotmol.ui.gl.Frame
import com.ryangustafson.kotmol.ui.gl.Projection
import com.ryangustafson.kotmol.ui.gl.Scene
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Draws a frame without a graphics chip, with the same arithmetic as the shaders, so that tests can look at the result. */
class Painter(private val frame: Frame, private val width: Int, private val height: Int) {
    private val view = Projection(frame.camera, frame.scene.molecule.maxExtent, width, height, frame.coveredLeft, frame.coveredBottom)
    private val turn = view.modelView()
    private val depths = FloatArray(width * height) { Float.MAX_VALUE }

    /** The picture, row after row, as 0xAARRGGBB. */
    val pixels = IntArray(width * height) { 0xFF000000.toInt() or frame.background }

    /** How many pixels show the structure. */
    val drawn: Int get() = depths.count { it < Float.MAX_VALUE }

    fun paint(): Painter {
        ribbon(frame.scene.ribbon)
        sticks(frame.scene.sticks)
        spheres(frame.scene.spheres)
        return this
    }

    private fun turned(v: FloatArray, at: Int, w: Float) = FloatArray(3) { r -> turn[r] * v[at] + turn[4 + r] * v[at + 1] + turn[8 + r] * v[at + 2] + turn[12 + r] * w }

    private fun unit(v: FloatArray): FloatArray {
        val length = max(sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]), 1e-4f)
        return floatArrayOf(v[0] / length, v[1] / length, v[2] / length)
    }

    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])

    private fun put(x: Int, y: Int, z: Float, v: FloatArray, color: Int, nx: Float, ny: Float, nz: Float, shine: Float) {
        val at = y * width + x
        if (-z < view.near || -z >= depths[at]) return
        depths[at] = -z
        val light = 1f / sqrt(0.577f * 0.577f * 2 + 0.64f)
        val diffuse = max(0f, (nx * 0.577f + ny * 0.577f + nz * 0.8f) * light)
        val half = unit(floatArrayOf(0.577f * light, 0.577f * light, 0.8f * light + 1f))
        val specular = max(0f, nx * half[0] + ny * half[1] + nz * half[2]).pow(32) * shine
        val fog = if (frame.hasFog) ((-z - view.fogNear) / (view.fogFar - view.fogNear)).coerceIn(0f, 0.7f) else 0f
        var argb = 0xFF
        for (c in 0..2) {
            val behind = (frame.background shr (16 - 8 * c) and 0xFF) / 255f
            val lit = min(1f, v[color + c] * (0.35f + 0.65f * diffuse) + specular)
            argb = (argb shl 8) or ((lit + (behind - lit) * fog) * 255f + 0.5f).toInt().coerceIn(0, 255)
        }
        pixels[at] = argb
    }

    private fun spheres(v: FloatArray) {
        for (i in v.indices step Scene.SPHERE_SIZE) {
            val eye = turned(v, i, 1f)
            if (-eye[2] < view.near) continue
            val radius = v[i + 3] * view.camera.zoom
            val size = max(radius * view.focal / -eye[2], 0.75f)
            val cx = view.centerX + view.focal * eye[0] / -eye[2]
            val cy = view.centerY - view.focal * eye[1] / -eye[2]
            for (y in max(0, floor(cy - size).toInt())..min(height - 1, ceil(cy + size).toInt())) {
                for (x in max(0, floor(cx - size).toInt())..min(width - 1, ceil(cx + size).toInt())) {
                    val dx = (x + 0.5f - cx) / size
                    val dy = (y + 0.5f - cy) / size
                    val up = 1f - dx * dx - dy * dy
                    if (up >= 0f) put(x, y, eye[2] + sqrt(up) * radius, v, i + 4, dx, -dy, sqrt(up), 0.45f)
                }
            }
        }
    }

    /** A corner on the screen, with values that change from corner to corner. */
    private class Corner(val x: Float, val y: Float, val z: Float, val values: FloatArray)

    private fun corner(eye: FloatArray, values: FloatArray) = Corner(view.centerX + view.focal * eye[0] / -eye[2], view.centerY - view.focal * eye[1] / -eye[2], eye[2], values)

    private fun triangle(a: Corner, b: Corner, c: Corner, pixel: (Int, Int, Float, FloatArray) -> Unit) {
        if (-max(a.z, max(b.z, c.z)) < view.near) return
        val area = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
        if (area == 0f) return
        for (y in max(0, floor(min(a.y, min(b.y, c.y))).toInt())..min(height - 1, ceil(max(a.y, max(b.y, c.y))).toInt())) {
            for (x in max(0, floor(min(a.x, min(b.x, c.x))).toInt())..min(width - 1, ceil(max(a.x, max(b.x, c.x))).toInt())) {
                val px = x + 0.5f
                val py = y + 0.5f
                val wb = ((px - a.x) * (c.y - a.y) - (py - a.y) * (c.x - a.x)) / area
                val wc = ((b.x - a.x) * (py - a.y) - (b.y - a.y) * (px - a.x)) / area
                val wa = 1f - wb - wc
                if (wa < 0f || wb < 0f || wc < 0f) continue
                pixel(x, y, a.z * wa + b.z * wb + c.z * wc, FloatArray(a.values.size) { a.values[it] * wa + b.values[it] * wb + c.values[it] * wc })
            }
        }
    }

    private fun sticks(v: FloatArray) {
        for (i in v.indices step Scene.STICK_SIZE * 3) {
            val corners = List(3) { k ->
                val at = i + k * Scene.STICK_SIZE
                val eye = turned(v, at, 1f)
                val axis = unit(turned(v, at + 3, 0f))
                val side = unit(cross(axis, unit(floatArrayOf(-eye[0], -eye[1], -eye[2]))))
                val radius = max(kotlin.math.abs(v[at + 6]) * view.camera.zoom, 0.75f / view.focal * -eye[2])
                val across = if (v[at + 6] < 0f) -1f else 1f
                corner(FloatArray(3) { eye[it] + side[it] * radius * across }, floatArrayOf(across, radius) + side + cross(side, axis))
            }
            triangle(corners[0], corners[1], corners[2]) { x, y, z, w ->
                val up = sqrt(max(0f, 1f - w[0] * w[0]))
                val n = unit(FloatArray(3) { w[2 + it] * w[0] + w[5 + it] * up })
                put(x, y, z + w[7] * up * w[1], v, i + 7, n[0], n[1], n[2], 0.3f)
            }
        }
    }

    private fun ribbon(v: FloatArray) {
        val size = Scene.RIBBON_SIZE
        for (k in 0 until v.size / size - 2) {
            val corners = List(3) { corner(turned(v, (k + it) * size, 1f), turned(v, (k + it) * size + 3, 0f)) }
            triangle(corners[0], corners[1], corners[2]) { x, y, z, w ->
                val n = unit(w)
                put(x, y, z, v, k * size + 6, n[0], n[1], n[2], 0.2f)
            }
        }
    }
}

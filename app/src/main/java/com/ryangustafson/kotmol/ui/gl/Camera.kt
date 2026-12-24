package com.ryangustafson.kotmol.ui.gl

import com.ryangustafson.kotmol.data.model.Atom
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Where the structure is looked at from. A camera never changes, a movement makes a new one: so the screen and the drawing
 * thread always see the same picture.
 *
 * The structure is turned around the target. The pan is measured in Å at the distance of the target.
 */
data class Camera(
    val rotX: Float = 15f,
    val rotY: Float = 25f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val zoom: Float = 1f,
    val targetX: Float = 0f,
    val targetY: Float = 0f,
    val targetZ: Float = 0f
) {
    /** Close to an atom, which then is in the middle and the point that everything turns around. */
    fun focusedOn(atom: Atom, extent: Float) = copy(
        panX = 0f, panY = 0f, zoom = max(zoom, (extent + 2f) / POCKET), targetX = atom.x, targetY = atom.y, targetZ = atom.z
    )

    /** The way from here to [other], at [part] of it. */
    fun towards(other: Camera, part: Float): Camera {
        fun mix(a: Float, b: Float) = a + (b - a) * part
        return Camera(
            mix(rotX, other.rotX), mix(rotY, other.rotY), mix(panX, other.panX), mix(panY, other.panY),
            zoom * (other.zoom / zoom).pow(part),
            mix(targetX, other.targetX), mix(targetY, other.targetY), mix(targetZ, other.targetZ)
        )
    }

    companion object {
        const val MIN_ZOOM = 0.2f
        const val MAX_ZOOM = 80f

        /** How much is seen around an atom, in Å. */
        private const val POCKET = 9f
    }
}

/**
 * Turns places of the structure into places on a screen of [width] x [height] pixels. The left and the lower edge may be covered
 * by a panel: the structure is shown in the middle of what is left, and at zoom 1 it just fits there.
 */
class Projection(val camera: Camera, val extent: Float, val width: Int, val height: Int, coveredLeft: Int = 0, coveredBottom: Int = 0) {
    private val left = coveredLeft.coerceIn(0, width / 2)
    private val bottom = coveredBottom.coerceIn(0, height * 2 / 3)

    val centerX = left + (width - left) / 2f
    val centerY = (height - bottom) / 2f

    /** How many pixels an Å at the distance of 1 Å is. */
    val focal = height / 2f / HALF_ANGLE

    /** From the eye to the target. */
    val distance = (extent + 2f) * 1.03f / sin(atan(min(width - left, height - bottom).coerceAtLeast(1) / 2f / focal))

    /** How large a pixel is at the distance of the target. */
    val unitsPerPixel = distance / focal

    private val cosX = cos(Math.toRadians(camera.rotX.toDouble())).toFloat()
    private val sinX = sin(Math.toRadians(camera.rotX.toDouble())).toFloat()
    private val cosY = cos(Math.toRadians(camera.rotY.toDouble())).toFloat()
    private val sinY = sin(Math.toRadians(camera.rotY.toDouble())).toFloat()

    private val reach = camera.zoom * (extent + 4f + length(camera.targetX, camera.targetY, camera.targetZ))
    val near = max(1f, distance - reach)
    val far = distance + reach

    val fogNear = max(1f, distance - extent * camera.zoom * 0.7f)
    val fogFar = max(fogNear + 5f, distance + extent * camera.zoom * 1.5f)

    /** Seen from the eye, which looks along -z. */
    fun eyeX(x: Float, z: Float) = camera.zoom * (cosY * (x - camera.targetX) + sinY * (z - camera.targetZ)) + camera.panX

    fun eyeY(x: Float, y: Float, z: Float) =
        camera.zoom * (cosX * (y - camera.targetY) - sinX * turnedZ(x, z)) + camera.panY

    fun eyeZ(x: Float, y: Float, z: Float) = camera.zoom * (sinX * (y - camera.targetY) + cosX * turnedZ(x, z)) - distance

    private fun turnedZ(x: Float, z: Float) = -sinY * (x - camera.targetX) + cosY * (z - camera.targetZ)

    /** The place on the screen and how far away it is, or null when it is behind the eye. */
    fun project(x: Float, y: Float, z: Float): Spot? {
        val depth = -eyeZ(x, y, z)
        if (depth < near) return null
        return Spot(centerX + focal * eyeX(x, z) / depth, centerY - focal * eyeY(x, y, z) / depth, depth)
    }

    fun project(atom: Atom) = project(atom.x, atom.y, atom.z)

    /** The movement from the structure to the eye, in the order of OpenGL: column after column. */
    fun modelView(): FloatArray {
        val c = camera
        val s = c.zoom
        val m = FloatArray(16)
        m[0] = s * cosY; m[1] = s * sinX * sinY; m[2] = -s * cosX * sinY
        m[4] = 0f; m[5] = s * cosX; m[6] = s * sinX
        m[8] = s * sinY; m[9] = -s * sinX * cosY; m[10] = s * cosX * cosY
        for (row in 0..2) m[12 + row] = -(m[row] * c.targetX + m[4 + row] * c.targetY + m[8 + row] * c.targetZ)
        m[12] += c.panX; m[13] += c.panY; m[14] -= distance
        m[15] = 1f
        return m
    }

    fun perspective(): FloatArray {
        val m = FloatArray(16)
        m[0] = focal * 2f / width
        m[5] = focal * 2f / height
        m[8] = -(centerX * 2f / width - 1f)
        m[9] = -(1f - centerY * 2f / height)
        m[10] = (far + near) / (near - far)
        m[11] = -1f
        m[14] = 2f * far * near / (near - far)
        return m
    }

    /** The camera after the fingers moved by ([dx], [dy]) and spread by [spread] around the place ([x], [y]), which stays under them. */
    fun moved(dx: Float, dy: Float, spread: Float = 1f, x: Float = centerX, y: Float = centerY): Camera {
        val zoom = (camera.zoom * spread).coerceIn(Camera.MIN_ZOOM, Camera.MAX_ZOOM)
        val factor = zoom / camera.zoom
        val atX = (x - centerX) * unitsPerPixel
        val atY = -(y - centerY) * unitsPerPixel
        return camera.copy(
            zoom = zoom,
            panX = atX + (camera.panX - atX) * factor + dx * unitsPerPixel,
            panY = atY + (camera.panY - atY) * factor - dy * unitsPerPixel
        )
    }

    companion object {
        /** The view is 45 degrees high. */
        private val HALF_ANGLE = tan(Math.toRadians(22.5)).toFloat()

        private fun length(x: Float, y: Float, z: Float) = sqrt(x * x + y * y + z * z)
    }
}

/** A place on the screen, and how far it is from the eye. */
class Spot(val x: Float, val y: Float, val depth: Float)

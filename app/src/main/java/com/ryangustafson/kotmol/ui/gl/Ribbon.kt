package com.ryangustafson.kotmol.ui.gl

import com.ryangustafson.kotmol.data.model.Atom
import com.ryangustafson.kotmol.data.model.Molecule
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The course of the chains: a flat band for helices, an arrow for strands, and a thin tube for the rest. The band lies the way the
 * backbone does: its broad side follows the oxygen atoms, which point along the axis of a helix and across to the next strand.
 */
internal object Ribbon {
    private const val TUBE = 0.25f

    private class Vector(val x: Float, val y: Float, val z: Float) {
        operator fun plus(o: Vector) = Vector(x + o.x, y + o.y, z + o.z)
        operator fun minus(o: Vector) = Vector(x - o.x, y - o.y, z - o.z)
        operator fun times(f: Float) = Vector(x * f, y * f, z * f)
        fun dot(o: Vector) = x * o.x + y * o.y + z * o.z
        fun cross(o: Vector) = Vector(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
        fun unit(): Vector? = sqrt(dot(this)).let { if (it < 1e-3f) null else this * (1f / it) }

        /** The part of this that is at a right angle to [axis]. */
        fun across(axis: Vector) = (this - axis * dot(axis)).unit()
    }

    /** One outline of the band. */
    private class Ring(val center: Vector, val side: Vector, val up: Vector, val width: Float, val height: Float, val color: Int, val end: Vector? = null)

    fun of(molecule: Molecule, colors: Colors): FloatArray {
        val count = molecule.segments.sumOf { it.size }
        // Large structures are drawn small, so they need fewer corners.
        val steps = if (count <= 1500) 6 else if (count <= 5000) 4 else 3
        val corners = if (count <= 1500) 8 else if (count <= 5000) 6 else 4
        val out = Floats(1 shl 16)
        for (segment in molecule.segments) strip(rings(molecule, colors, segment, steps), corners, out)
        return out.toArray()
    }

    private fun place(a: Atom) = Vector(a.x, a.y, a.z)

    private fun rings(molecule: Molecule, colors: Colors, segment: IntArray, steps: Int): List<Ring> {
        val atoms = molecule.atoms
        val residues = segment.map { molecule.residues[it] }
        val traces = residues.map { atoms[it.trace] }
        val points = traces.map(::place)
        val n = points.size
        val axes = List(n) { i -> (points[minOf(i + 1, n - 1)] - points[maxOf(i - 1, 0)]).unit() ?: Vector(0f, 0f, 1f) }

        val sides = ArrayList<Vector>(n)
        for (i in 0 until n) {
            val oxygen = if (traces[i].isAlphaCarbon) (residues[i].first..residues[i].last).firstOrNull { atoms[it].name == "O" } else null
            val bend = i.coerceIn(1, maxOf(1, n - 2)).let { k -> if (n < 3) null else (points[k] - points[k - 1]).cross(points[k + 1] - points[k]) }
            val side = oxygen?.let { (place(atoms[it]) - points[i]).across(axes[i]) }
                ?: bend?.across(axes[i])
                ?: sides.lastOrNull()?.across(axes[i])
                ?: Vector(0f, 1f, 0f).across(axes[i])
                ?: Vector(1f, 0f, 0f).across(axes[i])!!
            // Oxygen atoms of a strand point to one side and the other. The band must not turn over each time.
            sides += if (sides.isNotEmpty() && sides.last().dot(side) < 0f) side * -1f else side
        }

        fun isTip(i: Int) = traces[i].isSheet && (i == n - 1 || !traces[i + 1].isSheet) && i > 0 && traces[i - 1].isSheet
        fun width(i: Int) = if (traces[i].isHelix) 1.2f else if (traces[i].isSheet && !isTip(i)) 1.1f else if (traces[i].isAlphaCarbon) TUBE else 0.6f
        fun height(i: Int) = if (traces[i].isHelix || traces[i].isSheet && !isTip(i)) 0.18f else TUBE

        val rings = ArrayList<Ring>(n * steps + 4)
        fun ring(i: Int, t: Float, width: Float) {
            val j = minOf(i + 1, n - 1)
            val p0 = points[maxOf(i - 1, 0)]
            val p1 = points[i]
            val p2 = points[j]
            val p3 = points[minOf(i + 2, n - 1)]
            val center = (p1 * 2f + (p2 - p0) * t + (p0 * 2f - p1 * 5f + p2 * 4f - p3) * (t * t) + (p1 * 3f - p0 - p2 * 3f + p3) * (t * t * t)) * 0.5f
            val axis = (p2 - p0 + (p0 * 2f - p1 * 5f + p2 * 4f - p3) * (2f * t) + (p1 * 3f - p0 - p2 * 3f + p3) * (3f * t * t)).unit() ?: axes[i]
            val side = (sides[i] * (1f - t) + sides[j] * t).across(axis) ?: rings.lastOrNull()?.side ?: sides[i]
            val color = colors.of(residues[if (t < 0.5f) i else j].trace)
            rings += Ring(center, side, axis.cross(side), width, height(i) + (height(j) - height(i)) * t, color)
        }
        for (i in 0 until n - 1) {
            val isArrow = isTip(i + 1)
            if (isArrow) ring(i, 0f, width(i))
            for (s in 0 until steps) {
                val t = s / steps.toFloat()
                ring(i, t, if (isArrow) 1.9f + (TUBE - 1.9f) * t else width(i) + (width(i + 1) - width(i)) * (t * t * (3f - 2f * t)))
            }
        }
        ring(n - 1, 0f, width(n - 1))

        fun closed(r: Ring, end: Vector) = Ring(r.center, r.side, r.up, 0f, 0f, r.color, end)
        return listOf(closed(rings.first(), axes.first() * -1f)) + rings + closed(rings.last(), axes.last())
    }

    /** Joins the rings: one strip along the band for each of its [corners], all connected by triangles without a size. */
    private fun strip(rings: List<Ring>, corners: Int, out: Floats) {
        fun corner(r: Ring, c: Int) {
            val angle = 2.0 * PI * c / corners
            val x = cos(angle).toFloat()
            val y = sin(angle).toFloat()
            val at = r.center + r.side * (x * r.width) + r.up * (y * r.height)
            val normal = r.end ?: (r.side * (x * r.height) + r.up * (y * r.width)).unit() ?: r.up
            out.add(at.x, at.y, at.z)
            out.add(normal.x, normal.y, normal.z)
            out.addColor(r.color)
        }
        for (c in 0 until corners) {
            if (out.size > 0) {
                out.repeat(out.size - Scene.RIBBON_SIZE, Scene.RIBBON_SIZE)
                corner(rings.first(), c)
            }
            for (r in rings) {
                corner(r, c)
                corner(r, c + 1)
            }
        }
    }
}

package com.ryangustafson.kotmol.ui.gl

import com.ryangustafson.kotmol.data.model.Atom
import com.ryangustafson.kotmol.data.model.Contact
import com.ryangustafson.kotmol.data.model.Look
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.model.Representation
import com.ryangustafson.kotmol.data.model.Residue
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** A list of numbers that grows, without a box around every number. */
class Floats(capacity: Int = 1024) {
    private var values = FloatArray(capacity)
    var size = 0
        private set

    fun add(value: Float) {
        if (size == values.size) values = values.copyOf(size * 2)
        values[size++] = value
    }

    fun add(a: Float, b: Float, c: Float) {
        add(a); add(b); add(c)
    }

    fun addColor(rgb: Int) = add((rgb shr 16 and 0xFF) / 255f, (rgb shr 8 and 0xFF) / 255f, (rgb and 0xFF) / 255f)

    /** Repeats the numbers from [start] on. */
    fun repeat(start: Int, count: Int) {
        for (i in start until start + count) add(values[i])
    }

    fun toArray(): FloatArray = values.copyOf(size)
}

/**
 * Everything that is to be drawn, ready for the graphics chip:
 * - spheres: place, radius, color
 * - sticks: 6 corners of a rectangle that is turned to the eye. Place, direction, half width to one or the other side, color
 * - ribbon: a strip of triangles. Place, normal, color
 */
class Scene(
    val molecule: Molecule,
    val look: Look,
    /** The atom that is looked at closely, or -1. */
    val focus: Int,
    val spheres: FloatArray,
    val sticks: FloatArray,
    val ribbon: FloatArray,
    /** For every atom the radius that it is drawn with, or -1 when it cannot be seen. */
    private val shown: FloatArray
) {
    fun isShown(atom: Int) = shown[atom] >= 0f

    /** The atom at a place on the screen: the front one of those that are hit, else the closest one within [reach] pixels, else -1. */
    fun pick(view: Projection, x: Float, y: Float, reach: Float): Int {
        var hit = -1
        var hitDepth = Float.MAX_VALUE
        var close = -1
        var closeGap = reach
        for (i in shown.indices) {
            if (shown[i] < 0f) continue
            val a = molecule.atoms[i]
            val spot = view.project(a) ?: continue
            val radius = shown[i] * view.camera.zoom
            val gap = sqrt((spot.x - x) * (spot.x - x) + (spot.y - y) * (spot.y - y)) - radius * view.focal / spot.depth
            if (gap <= 0f && spot.depth - radius < hitDepth) {
                hit = i
                hitDepth = spot.depth - radius
            }
            if (gap < closeGap) {
                close = i
                closeGap = gap
            }
        }
        return if (hit >= 0) hit else close
    }

    companion object {
        const val SPHERE_SIZE = 7
        const val STICK_SIZE = 10
        const val RIBBON_SIZE = 9
        private const val GOLD = 0xFAD11F

        val EMPTY = Scene(Molecule.EMPTY, Look(), -1, FloatArray(0), FloatArray(0), FloatArray(0), FloatArray(0))

        /** With [focus], the atom that is looked at closely, its residue and the partners of its hydrogen [bonds] are always shown. */
        fun of(molecule: Molecule, look: Look, focus: Int = -1, bonds: List<Contact> = emptyList()): Scene {
            val atoms = molecule.atoms
            if (atoms.isEmpty()) return EMPTY
            val colors = Colors(molecule, look)
            val ball = FloatArray(atoms.size) { -1f } // radius of the sphere, or -1 for none
            val stick = FloatArray(atoms.size) { -1f } // radius of the bonds, or -1 for none
            val shown = FloatArray(atoms.size) { -1f }

            val inChain = BooleanArray(molecule.residues.size)
            molecule.segments.forEach { s -> s.forEach { inChain[it] = true } }
            // Ribbon and backbone are made for chains. Something else would be invisible.
            val representation = look.representation.takeUnless {
                molecule.segments.isEmpty() && (it == Representation.RIBBON || it == Representation.BACKBONE)
            } ?: Representation.BALL_AND_STICK
            val isTrace = representation == Representation.RIBBON || representation == Representation.BACKBONE
            val hasBond = BooleanArray(atoms.size)
            molecule.bonds.forEach { hasBond[it.atom1Index] = true; hasBond[it.atom2Index] = true }

            fun isHidden(a: Atom) = look.hideWaters && a.isWater || look.hideHydrogens && a.element.isHydrogen ||
                look.hideLigands && a.isHetero && !a.isWater || look.hideSideChains && a.isSideChain

            molecule.residues.forEachIndexed { r, residue ->
                for (i in residue.first..residue.last) {
                    val a = atoms[i]
                    if (isHidden(a)) continue
                    if (isTrace && inChain[r]) {
                        val isStart = i == residue.trace || a.name.endsWith('\'') || a.name == "N" && a.resName == "PRO"
                        if (representation == Representation.BACKBONE) {
                            if (i == residue.trace) ball[i] = 0.45f
                        } else if (!look.hideSideChains && (a.isSideChain || isStart)) {
                            stick[i] = SIDE_CHAIN
                            if (a.isSideChain) ball[i] = SIDE_CHAIN
                        }
                        if (i == residue.trace) shown[i] = max(ball[i], 0.4f)
                        continue
                    }
                    when (representation) {
                        Representation.SPACEFILL -> ball[i] = a.element.vdwRadius
                        Representation.STICKS -> {
                            ball[i] = 0.22f
                            stick[i] = 0.22f
                        }
                        Representation.WIREFRAME -> {
                            if (!hasBond[i]) ball[i] = 0.25f
                            stick[i] = 0.03f
                        }
                        else -> {
                            ball[i] = a.element.vdwRadius * BALL
                            stick[i] = 0.13f
                        }
                    }
                }
            }
            if (focus in atoms.indices) {
                val pocket = (bonds.flatMap { listOf(it.atom1Index, it.atom2Index) } + focus).mapNotNullTo(LinkedHashSet<Residue>()) { molecule.residueOf(it) }
                for (residue in pocket) for (i in residue.first..residue.last) {
                    if (look.hideHydrogens && atoms[i].element.isHydrogen && i != focus) continue
                    ball[i] = max(ball[i], atoms[i].element.vdwRadius * BALL)
                    stick[i] = max(stick[i], 0.13f)
                }
            }

            val spheres = Floats()
            for (i in atoms.indices) {
                if (ball[i] > 0f || stick[i] > 0f) shown[i] = max(shown[i], max(ball[i], 0f))
                if (ball[i] <= 0f) continue
                spheres.add(atoms[i].x, atoms[i].y, atoms[i].z)
                spheres.add(ball[i])
                spheres.addColor(colors.of(i))
            }

            val sticks = Floats()
            val bridges = if (look.highlightDisulfides) molecule.disulfideBonds.mapTo(HashSet()) { it.atom1Index to it.atom2Index } else emptySet()
            for (bond in molecule.bonds) {
                val radius = min(stick[bond.atom1Index], stick[bond.atom2Index])
                if (radius <= 0f) continue
                if (bond.atom1Index to bond.atom2Index in bridges) {
                    stick(sticks, atoms[bond.atom1Index], atoms[bond.atom2Index], max(radius * 1.4f, 0.08f), GOLD, GOLD)
                } else {
                    stick(sticks, atoms[bond.atom1Index], atoms[bond.atom2Index], radius, colors.of(bond.atom1Index), colors.of(bond.atom2Index))
                }
            }
            if (representation == Representation.BACKBONE) {
                for (segment in molecule.segments) for (k in 1 until segment.size) {
                    val a = molecule.residues[segment[k - 1]].trace
                    val b = molecule.residues[segment[k]].trace
                    stick(sticks, atoms[a], atoms[b], 0.25f, colors.of(a), colors.of(b))
                }
            }

            val ribbon = if (representation == Representation.RIBBON) Ribbon.of(molecule, colors) else FloatArray(0)
            return Scene(molecule, look, focus, spheres.toArray(), sticks.toArray(), ribbon, shown)
        }

        private const val BALL = 0.24f
        private const val SIDE_CHAIN = 0.12f

        /** Each half has the color of its atom. */
        private fun stick(out: Floats, a: Atom, b: Atom, radius: Float, colorA: Int, colorB: Int) {
            if (colorA == colorB) return half(out, a.x, a.y, a.z, b.x, b.y, b.z, radius, colorA)
            val x = (a.x + b.x) / 2f
            val y = (a.y + b.y) / 2f
            val z = (a.z + b.z) / 2f
            half(out, a.x, a.y, a.z, x, y, z, radius, colorA)
            half(out, x, y, z, b.x, b.y, b.z, radius, colorB)
        }

        private fun half(out: Floats, x1: Float, y1: Float, z1: Float, x2: Float, y2: Float, z2: Float, radius: Float, color: Int) {
            for (corner in intArrayOf(0, 1, 2, 2, 1, 3)) {
                if (corner < 2) out.add(x1, y1, z1) else out.add(x2, y2, z2)
                out.add(x2 - x1, y2 - y1, z2 - z1)
                out.add(if (corner % 2 == 0) -radius else radius)
                out.addColor(color)
            }
        }
    }
}

/** One picture: what to draw, and from where. It never changes, so it can be handed from the screen to the drawing thread. */
class Frame(
    val scene: Scene = Scene.EMPTY,
    val camera: Camera = Camera(),
    val coveredLeft: Int = 0,
    val coveredBottom: Int = 0,
    val background: Int = 0,
    val hasFog: Boolean = true
)

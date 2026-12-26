package com.ryangustafson.kotmol.data.model

import kotlin.math.floor
import kotlin.math.sqrt

/** Finds the atoms near another one without looking at all of them. */
class AtomGrid(private val atoms: List<Atom>, private val reach: Float, include: (Atom) -> Boolean = { true }) {
    private val last = HashMap<Long, Int>()
    private val previous = IntArray(atoms.size) { -1 }

    init {
        for (i in atoms.indices) {
            val a = atoms[i]
            if (!include(a)) continue
            previous[i] = last.put(key(cell(a.x), cell(a.y), cell(a.z)), i) ?: -1
        }
    }

    private fun cell(value: Float) = floor(value / reach).toInt()

    private fun key(x: Int, y: Int, z: Int) =
        ((x.toLong() and 0x1FFFFF) shl 42) or ((y.toLong() and 0x1FFFFF) shl 21) or (z.toLong() and 0x1FFFFF)

    /** Calls [found] with every other atom that is at most [reach] away, and how far. */
    fun near(index: Int, found: (other: Int, distance: Float) -> Unit) {
        val a = atoms[index]
        val x = cell(a.x)
        val y = cell(a.y)
        val z = cell(a.z)
        for (dx in -1..1) for (dy in -1..1) for (dz in -1..1) {
            var other = last[key(x + dx, y + dy, z + dz)] ?: -1
            while (other >= 0) {
                if (other != index) {
                    val b = atoms[other]
                    val square = (a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) + (a.z - b.z) * (a.z - b.z)
                    if (square <= reach * reach) found(other, sqrt(square))
                }
                other = previous[other]
            }
        }
    }
}

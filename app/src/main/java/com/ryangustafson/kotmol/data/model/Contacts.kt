package com.ryangustafson.kotmol.data.model

import kotlin.math.abs

object Contacts {
    private val POLAR = setOf("N", "O", "S")
    private val DONORS_AND_ACCEPTORS = POLAR + "F"

    /** Bridges between two cysteines. */
    fun disulfides(atoms: List<Atom>): List<Contact> {
        fun isSulfur(a: Atom) = a.name == "SG" && a.resName == "CYS"
        val grid = AtomGrid(atoms, 2.5f, ::isSulfur)
        val found = mutableListOf<Contact>()
        for (i in atoms.indices) {
            if (isSulfur(atoms[i])) grid.near(i) { j, distance -> if (j > i && distance >= 1.8f) found += Contact(i, j, distance) }
        }
        return found
    }

    /** How many pairs of polar atoms are 2.4 to 3.3 Å apart, without water and without direct neighbors in the chain. */
    fun countPolar(atoms: List<Atom>): Int {
        fun isPolar(a: Atom) = !a.isWater && a.element.symbol in POLAR
        val grid = AtomGrid(atoms, 3.3f, ::isPolar)
        var count = 0
        for (i in atoms.indices) {
            val a = atoms[i]
            if (isPolar(a)) grid.near(i) { j, distance ->
                val b = atoms[j]
                if (j > i && distance >= 2.4f && (a.chainId != b.chainId || abs(a.resSeq - b.resSeq) >= 2)) count++
            }
        }
        return count
    }

    /** Hydrogen bonds between the residue of the atom [index] and everything around it, the shortest first. */
    fun hydrogenBonds(molecule: Molecule, index: Int, withWater: Boolean): List<Contact> {
        val atoms = molecule.atoms
        val residue = molecule.residueOf(index) ?: return emptyList()
        fun counts(a: Atom) = a.element.symbol in DONORS_AND_ACCEPTORS && (withWater || !a.isWater)

        val found = mutableListOf<Contact>()
        for (i in residue.first..residue.last) {
            val a = atoms[i]
            if (!counts(a)) continue
            for (j in atoms.indices) {
                val b = atoms[j]
                if (j in residue.first..residue.last || abs(a.x - b.x) > 3.6f || abs(a.y - b.y) > 3.6f || !counts(b)) continue
                // The backbones of neighbors are always this close.
                if (a.isBackbone && b.isBackbone && a.chainId == b.chainId && abs(a.resSeq - b.resSeq) < 2) continue
                val distance = a.distanceTo(b)
                if (distance in 2.1f..3.6f) found += Contact(i, j, distance)
            }
        }
        return found.sortedBy { it.distance }
    }
}

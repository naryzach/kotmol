package com.ryangustafson.kotmol.ui.gl

import com.ryangustafson.kotmol.data.model.CustomAnnotation
import com.ryangustafson.kotmol.data.model.LabelMode
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.model.Residue

/** A text that is attached to a place of the structure. */
data class Label(val x: Float, val y: Float, val z: Float, val text: String, val detail: String? = null, val color: Long, val isImportant: Boolean = false)

object Labels {
    private const val CYAN = 0xFF22D3EE
    private const val GOLD = 0xFFEAB308

    fun of(molecule: Molecule, mode: LabelMode, pins: List<CustomAnnotation>): List<Label> {
        val atoms = molecule.atoms
        val hasChains = molecule.totalChains > 1

        fun label(residue: Residue): Label {
            val a = atoms[if (residue.trace >= 0) residue.trace else (residue.first + residue.last) / 2]
            val isBridge = a.resName == "CYS" && molecule.disulfideBonds.any { it.atom1Index in residue.first..residue.last || it.atom2Index in residue.first..residue.last }
            return Label(a.x, a.y, a.z, if (hasChains) "${a.residueLabel} ${a.chainId}" else a.residueLabel, color = if (isBridge) GOLD else CYAN)
        }

        val traced = molecule.residues.filter { it.trace >= 0 }
        val residues = when (mode) {
            LabelMode.NONE -> emptyList()
            LabelMode.KEY_SITES -> molecule.disulfideBonds.flatMap { listOf(it.atom1Index, it.atom2Index) }.distinct().mapNotNull(molecule::residueOf)
            LabelMode.EVERY_5 -> traced.filter { r -> atoms[r.trace].let { it.resSeq % 5 == 0 || it.resSeq == molecule.chainRanges[it.chainId]?.first } }
            LabelMode.ALL_RESIDUES -> traced
            LabelMode.LIGANDS -> molecule.residues.filter { r -> r.trace < 0 && atoms[r.first].let { it.isHetero && !it.isWater } }
        }
        // The atoms of a small molecule have names of their own.
        val automatic = if (mode == LabelMode.LIGANDS && traced.isEmpty()) {
            residues.flatMap { it.first..it.last }.map { i -> atoms[i].let { Label(it.x, it.y, it.z, it.name, color = CYAN) } }
        } else {
            residues.map(::label)
        }
        return pins.mapNotNull { pin ->
            molecule.atomOf(pin.chainId, pin.resSeq, pin.insCode)?.let { Label(it.x, it.y, it.z, pin.text, it.residueLabel, pin.colorHex, isImportant = true) }
        } + automatic
    }
}

/** A box on the screen, in pixels. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun touches(o: Box) = left < o.right && o.left < right && top < o.bottom && o.top < bottom
}

/** Finds room for texts, so that none covers another one. What comes first has the choice. */
class Room(private val width: Float, private val height: Float, private val most: Int = 60) {
    private val taken = ArrayList<Box>()
    val isFull: Boolean get() = taken.size >= most

    fun place(centerX: Float, centerY: Float, textWidth: Float, textHeight: Float): Box? {
        if (isFull) return null
        val box = Box(centerX - textWidth / 2f, centerY - textHeight / 2f, centerX + textWidth / 2f, centerY + textHeight / 2f)
        if (box.right < 0f || box.bottom < 0f || box.left > width || box.top > height || taken.any { it.touches(box) }) return null
        taken += box
        return box
    }
}

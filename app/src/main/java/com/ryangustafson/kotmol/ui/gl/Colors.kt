package com.ryangustafson.kotmol.ui.gl

import com.ryangustafson.kotmol.data.model.Atom
import com.ryangustafson.kotmol.data.model.ColorScheme
import com.ryangustafson.kotmol.data.model.Element
import com.ryangustafson.kotmol.data.model.Look
import com.ryangustafson.kotmol.data.model.Molecule
import kotlin.math.roundToInt

/** The color of every atom, as 0xRRGGBB. */
class Colors(private val molecule: Molecule, private val look: Look) {
    private val chains = molecule.chains.withIndex().associate { (i, chain) -> chain.id to CHAINS[i % CHAINS.size] }

    fun of(index: Int): Int {
        val a = molecule.atoms[index]
        return when (look.colorScheme) {
            ColorScheme.CPK -> element(a)
            ColorScheme.RAINBOW -> {
                val range = molecule.chainRanges[a.chainId]
                if (range == null || a.isHetero) element(a) else blend(RAINBOW, part(a.resSeq.toFloat(), range.first.toFloat(), range.last.toFloat()))
            }
            ColorScheme.SECONDARY_STRUCTURE -> when {
                a.isHelix -> 0xF43F5E // Rose
                a.isSheet -> 0xF59E0B // Amber
                a.isHetero -> element(a)
                else -> 0x14B8A6 // Teal
            }
            ColorScheme.HYDROPHOBICITY -> when (a.resName) {
                in HYDROPHOBIC -> 0xF59E0B // Amber
                in POLAR -> 0x1FC7B3 // Teal
                in ACIDIC -> 0xF43F5E // Rose
                in BASIC -> 0x3373F2 // Blue
                else -> if (a.isHetero) element(a) else NEUTRAL
            }
            ColorScheme.CHAIN -> chains.getValue(a.chainId)
            ColorScheme.BFACTOR -> blend(HEAT, part(a.tempFactor, molecule.minB, molecule.maxB))
            ColorScheme.RESIDUE -> when (a.resName) {
                in HYDROPHOBIC -> 0xFB923C
                in POLAR -> 0x34D399
                in ACIDIC -> 0xF87171
                in BASIC -> 0x60A5FA
                else -> if (a.isHetero) element(a) else 0xCBD5E1
            }
        }
    }

    private fun element(a: Atom) = if (a.element == Element.CARBON && look.background.isDark) LIGHT_CARBON else a.element.color

    private fun part(value: Float, from: Float, to: Float) = if (to > from) ((value - from) / (to - from)).coerceIn(0f, 1f) else 0.5f

    companion object {
        private const val NEUTRAL = 0x99A6B8

        /** The usual dark gray of carbon cannot be made out on a dark background. */
        private const val LIGHT_CARBON = 0x8494AC

        private val CHAINS = intArrayOf(
            0x06B6D4, 0x8B5CF6, 0xF59E0B, 0xF43F5E, 0x10B981, 0x3B82F6, 0xF97316, 0xD946EF, 0x84CC16, 0xE2E8F0, 0xFB7185, 0x0D9488
        )
        private val RAINBOW = intArrayOf(0x2659F2, 0x00D9F2, 0x26D959, 0xFABF1A, 0xF23333)
        private val HEAT = intArrayOf(0x0000FF, 0x00FFFF, 0x00FF00, 0xFFFF00, 0xFF0000)

        private val HYDROPHOBIC = setOf("ALA", "VAL", "LEU", "ILE", "MET", "PHE", "TRP", "PRO", "MSE")
        private val POLAR = setOf("SER", "THR", "CYS", "ASN", "GLN", "TYR")
        private val ACIDIC = setOf("ASP", "GLU")
        private val BASIC = setOf("LYS", "ARG", "HIS")

        /** The color at [part] of the way through [stops]. */
        fun blend(stops: IntArray, part: Float): Int {
            val at = part * (stops.size - 1)
            val i = at.toInt().coerceAtMost(stops.size - 2)
            fun mix(shift: Int): Int {
                val a = stops[i] shr shift and 0xFF
                val b = stops[i + 1] shr shift and 0xFF
                return (a + (b - a) * (at - i)).roundToInt() shl shift
            }
            return mix(16) or mix(8) or mix(0)
        }
    }
}

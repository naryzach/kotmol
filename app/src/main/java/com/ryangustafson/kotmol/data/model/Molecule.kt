package com.ryangustafson.kotmol.data.model

data class Atom(
    val serial: Int,
    val name: String,
    val element: Element,
    val resName: String,
    val chainId: String,
    val resSeq: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val occupancy: Float = 1.0f,
    val tempFactor: Float = 0.0f,
    val isHetero: Boolean = false,
    val isHelix: Boolean = false,
    val isSheet: Boolean = false
) {
    val isWater: Boolean get() = resName.equals("HOH", ignoreCase = true) || resName.equals("WAT", ignoreCase = true)
    val isBackbone: Boolean get() = name in listOf("CA", "N", "C", "O")
    val isAlphaCarbon: Boolean get() = name == "CA"
}

data class Bond(
    val atom1Index: Int,
    val atom2Index: Int,
    val order: Int = 1
)

data class Chain(
    val id: String,
    val atomCount: Int,
    val residueCount: Int
)

data class Molecule(
    val id: String,
    val title: String,
    val atoms: List<Atom>,
    val bonds: List<Bond>,
    val chains: List<Chain>,
    val center: FloatArray, // [cx, cy, cz]
    val maxExtent: Float,   // radius of bounding sphere
    val formula: String,
    val molecularWeight: Float
) {
    val totalAtoms: Int get() = atoms.size
    val totalBonds: Int get() = bonds.size
    val totalChains: Int get() = chains.size

    val minB: Float = atoms.minOfOrNull { it.tempFactor } ?: 0.0f
    val maxB: Float = atoms.maxOfOrNull { it.tempFactor } ?: 100.0f

    val minResSeq: Int = atoms.filter { !it.isHetero }.minOfOrNull { it.resSeq } ?: 1
    val maxResSeq: Int = atoms.filter { !it.isHetero }.maxOfOrNull { it.resSeq } ?: 100

    companion object {
        val EMPTY = Molecule(
            id = "EMPTY",
            title = "No Molecule Loaded",
            atoms = emptyList(),
            bonds = emptyList(),
            chains = emptyList(),
            center = floatArrayOf(0f, 0f, 0f),
            maxExtent = 10f,
            formula = "",
            molecularWeight = 0f
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as Molecule
        return id == other.id && atoms.size == other.atoms.size && bonds.size == other.bonds.size
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + atoms.size
        result = 31 * result + bonds.size
        return result
    }
}

enum class Representation(val displayName: String) {
    BALL_AND_STICK("Ball & Stick"),
    SPACEFILL("Spacefill (vdW)"),
    STICKS("Sticks"),
    BACKBONE("Backbone Trace"),
    WIREFRAME("Wireframe")
}

enum class ColorScheme(val displayName: String) {
    CPK("Element (CPK)"),
    RAINBOW("Rainbow (N→C)"),
    SECONDARY_STRUCTURE("Secondary Struct"),
    CHAIN("By Chain"),
    BFACTOR("B-Factor Heat"),
    RESIDUE("Residue Type")
}

enum class BackgroundTheme(val displayName: String, val r: Float, val g: Float, val b: Float, val isDark: Boolean) {
    DARK_SLATE("Dark Slate", 0.043f, 0.059f, 0.098f, true),
    DEEP_BLACK("Deep Black", 0.0f, 0.0f, 0.0f, true),
    NAVY("Navy Blueprint", 0.039f, 0.098f, 0.184f, true),
    WHITE("Publication Light", 0.965f, 0.973f, 0.980f, false)
}

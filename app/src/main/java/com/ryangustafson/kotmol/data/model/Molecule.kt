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
    val isSheet: Boolean = false,
    /** Tells apart residues of the same number, as in 52 and 52A. Mostly empty. */
    val insCode: String = ""
) {
    val isWater: Boolean get() = resName in WATERS
    val isNucleotide: Boolean get() = resName in NUCLEOTIDES
    val isBackbone: Boolean get() = !isHetero && if (isNucleotide) name in PHOSPHATE || name.endsWith('\'') || name.endsWith('*') else name in PEPTIDE
    val isSideChain: Boolean get() = !isHetero && !isWater && !isBackbone

    /** The calcium ion has the same name, "CA". */
    val isAlphaCarbon: Boolean get() = name == "CA" && element.atomicNumber == 6

    /** For example "LYS 52A". */
    val residueLabel: String get() = "$resName $resSeq$insCode"

    fun isSameResidue(other: Atom) = resSeq == other.resSeq && chainId == other.chainId && insCode == other.insCode

    fun distanceTo(other: Atom): Float {
        val dx = x - other.x
        val dy = y - other.y
        val dz = z - other.z
        return kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
    }

    private companion object {
        val WATERS = setOf("HOH", "WAT", "DOD", "H2O", "SOL", "TIP", "TIP3")
        val NUCLEOTIDES = setOf("A", "C", "G", "U", "I", "N", "DA", "DC", "DG", "DT", "DU", "DI", "DN")
        val PHOSPHATE = setOf("P", "OP1", "OP2", "OP3", "O1P", "O2P", "O3P")
        val PEPTIDE = setOf("CA", "N", "C", "O", "OXT", "H", "HN", "HA", "HA2", "HA3", "H1", "H2", "H3")
    }
}

data class Bond(val atom1Index: Int, val atom2Index: Int)

/** Two atoms at a distance worth showing: a disulfide bridge or a hydrogen bond. */
data class Contact(val atom1Index: Int, val atom2Index: Int, val distance: Float)

/** The atoms from [first] to [last]. [trace] is the atom that the ribbon goes through, or -1. */
data class Residue(val first: Int, val last: Int, val trace: Int)

data class Chain(
    val id: String,
    val atomCount: Int,
    val residueCount: Int
)

/** A label that the user pinned to a residue. */
data class CustomAnnotation(
    val id: String = java.util.UUID.randomUUID().toString(),
    val chainId: String,
    val resSeq: Int,
    val insCode: String = "",
    val resName: String = "",
    val text: String,
    val colorHex: Long = 0xFF38BDF8 // Default Cyan
) {
    val residueLabel: String get() = "$resName $resSeq$insCode"
}

/** A structure as it was read. Two of them are never "equal": a changed file may have the same name and size. */
class Molecule(
    val id: String,
    val title: String,
    val atoms: List<Atom>,
    val bonds: List<Bond>,
    val chains: List<Chain>,
    val residues: List<Residue>,
    /** Unbroken pieces of the chains, as indices of [residues]. */
    val segments: List<IntArray>,
    val disulfideBonds: List<Contact>,
    val polarContactCount: Int,
    val maxExtent: Float, // radius of bounding sphere
    val formula: String,
    val molecularWeight: Float,
    /** Files from NMR hold many models. Only the first one is shown. */
    val modelCount: Int = 1
) {
    val totalAtoms: Int get() = atoms.size
    val totalBonds: Int get() = bonds.size
    val totalChains: Int get() = chains.size

    val minB: Float = atoms.minOfOrNull { it.tempFactor } ?: 0.0f
    val maxB: Float = atoms.maxOfOrNull { it.tempFactor } ?: 100.0f

    private val traced = residues.filter { it.trace >= 0 }.map { atoms[it.trace] }

    /** First and last residue number of every chain. */
    val chainRanges: Map<String, IntRange> = traced.groupBy { it.chainId }.mapValues { (_, all) -> all.minOf { it.resSeq }..all.maxOf { it.resSeq } }

    val helixResidueCount: Int = traced.count { it.isHelix }
    val sheetResidueCount: Int = traced.count { it.isSheet }
    val totalResidues: Int = traced.size

    /** The residue that the atom [index] belongs to. */
    fun residueOf(index: Int): Residue? {
        val at = residues.binarySearch { if (it.last < index) -1 else if (it.first > index) 1 else 0 }
        return residues.getOrNull(at)
    }

    /** The atom that stands for a residue: where its label goes. */
    fun atomOf(chainId: String, resSeq: Int, insCode: String = ""): Atom? {
        val residue = residues.firstOrNull { r -> atoms[r.first].let { it.resSeq == resSeq && it.chainId == chainId && it.insCode == insCode } } ?: return null
        return atoms[if (residue.trace >= 0) residue.trace else residue.first]
    }

    companion object {
        val EMPTY = Molecule("", "", emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), 0, 10f, "", 0f)
    }
}

enum class Representation(val displayName: String) {
    RIBBON("Ribbon (Cartoon)"),
    BALL_AND_STICK("Ball & Stick"),
    SPACEFILL("Spacefill (vdW)"),
    STICKS("Sticks"),
    BACKBONE("Backbone Trace"),
    WIREFRAME("Wireframe")
}

enum class ColorScheme(val displayName: String) {
    CPK("Element (CPK)"),
    RAINBOW("Rainbow (N→C)"),
    SECONDARY_STRUCTURE("Secondary Structure"),
    HYDROPHOBICITY("Hydrophobicity"),
    CHAIN("By Chain"),
    BFACTOR("B-Factor Heat"),
    RESIDUE("Residue Type")
}

enum class LabelMode(val displayName: String) {
    NONE("No Labels"),
    KEY_SITES("Key Sites (S-S)"),
    EVERY_5("Every 5th Residue"),
    ALL_RESIDUES("All Residues"),
    LIGANDS("Ligands & Hetero")
}

enum class BackgroundTheme(val displayName: String, val color: Int, val isDark: Boolean) {
    DARK_SLATE("Dark Slate", 0x0B0F19, true),
    DEEP_BLACK("Deep Black", 0x000000, true),
    NAVY("Navy Blueprint", 0x0A192F, true),
    WHITE("Publication Light", 0xF6F8FA, false)
}

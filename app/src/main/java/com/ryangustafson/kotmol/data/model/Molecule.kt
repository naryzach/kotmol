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
    val isBackbone: Boolean get() = name in listOf("CA", "N", "C", "O", "OXT")
    val isAlphaCarbon: Boolean get() = name == "CA"
    val isSideChain: Boolean get() = !isBackbone && !isWater && !isHetero
}

data class DisulfideBond(
    val cys1Seq: Int,
    val cys2Seq: Int,
    val distance: Float
)

data class PolarContact(
    val atom1Name: String,
    val res1Name: String,
    val res1Seq: Int,
    val atom2Name: String,
    val res2Name: String,
    val res2Seq: Int,
    val distance: Float,
    val x1: Float, val y1: Float, val z1: Float,
    val x2: Float, val y2: Float, val z2: Float
)

data class CustomAnnotation(
    val id: String = java.util.UUID.randomUUID().toString(),
    val resSeq: Int,
    val resName: String = "",
    val text: String,
    val colorHex: Long = 0xFF38BDF8 // Default Cyan
)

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

    val disulfideBonds: List<DisulfideBond> by lazy {
        val cysSgAtoms = atoms.filter { it.resName.equals("CYS", ignoreCase = true) && it.name == "SG" }
        val results = mutableListOf<DisulfideBond>()
        for (i in 0 until cysSgAtoms.size) {
            for (j in i + 1 until cysSgAtoms.size) {
                val a1 = cysSgAtoms[i]
                val a2 = cysSgAtoms[j]
                val dx = a1.x - a2.x
                val dy = a1.y - a2.y
                val dz = a1.z - a2.z
                val dist = kotlin.math.sqrt(dx * dx + dy * dy + dz * dz)
                if (dist in 1.8f..2.5f) {
                    results.add(DisulfideBond(a1.resSeq, a2.resSeq, dist))
                }
            }
        }
        results
    }

    val polarContacts: List<PolarContact> by lazy {
        val polarElements = setOf(Element.NITROGEN, Element.OXYGEN, Element.SULFUR)
        val polarAtoms = atoms.filter {
            !it.isWater && (it.element in polarElements || it.element.symbol in listOf("N", "O", "S"))
        }
        val results = mutableListOf<PolarContact>()
        val maxContacts = 200
        for (i in 0 until polarAtoms.size) {
            val a1 = polarAtoms[i]
            for (j in i + 1 until polarAtoms.size) {
                val a2 = polarAtoms[j]
                if (a1.chainId == a2.chainId && kotlin.math.abs(a1.resSeq - a2.resSeq) < 2) continue
                val dx = a1.x - a2.x
                val dy = a1.y - a2.y
                val dz = a1.z - a2.z
                val distSq = dx * dx + dy * dy + dz * dz
                if (distSq in (2.4f * 2.4f)..(3.3f * 3.3f)) {
                    results.add(
                        PolarContact(
                            atom1Name = a1.name,
                            res1Name = a1.resName,
                            res1Seq = a1.resSeq,
                            atom2Name = a2.name,
                            res2Name = a2.resName,
                            res2Seq = a2.resSeq,
                            distance = kotlin.math.sqrt(distSq),
                            x1 = a1.x, y1 = a1.y, z1 = a1.z,
                            x2 = a2.x, y2 = a2.y, z2 = a2.z
                        )
                    )
                    if (results.size >= maxContacts) break
                }
            }
            if (results.size >= maxContacts) break
        }
        results
    }

    val helixResidueCount: Int get() = atoms.filter { it.isAlphaCarbon && it.isHelix }.size
    val sheetResidueCount: Int get() = atoms.filter { it.isAlphaCarbon && it.isSheet }.size
    val totalResidues: Int get() = atoms.filter { it.isAlphaCarbon }.size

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
    SECONDARY_STRUCTURE("Secondary Struct"),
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

enum class BackgroundTheme(val displayName: String, val r: Float, val g: Float, val b: Float, val isDark: Boolean) {
    DARK_SLATE("Dark Slate", 0.043f, 0.059f, 0.098f, true),
    DEEP_BLACK("Deep Black", 0.0f, 0.0f, 0.0f, true),
    NAVY("Navy Blueprint", 0.039f, 0.098f, 0.184f, true),
    WHITE("Publication Light", 0.965f, 0.973f, 0.980f, false)
}

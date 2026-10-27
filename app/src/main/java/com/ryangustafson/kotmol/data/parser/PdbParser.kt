package com.ryangustafson.kotmol.data.parser

import com.ryangustafson.kotmol.data.model.Atom
import com.ryangustafson.kotmol.data.model.Bond
import com.ryangustafson.kotmol.data.model.Chain
import com.ryangustafson.kotmol.data.model.Element
import com.ryangustafson.kotmol.data.model.Molecule
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object PdbParser {

    private data class SecStructRange(val chain: String, val start: Int, val end: Int)

    fun parse(content: String, defaultId: String = "Structure"): Molecule {
        val atoms = mutableListOf<Atom>()
        val explicitBonds = mutableListOf<Pair<Int, Int>>()
        val helices = mutableListOf<SecStructRange>()
        val sheets = mutableListOf<SecStructRange>()
        var title = defaultId
        val chainResidueSet = mutableMapOf<String, MutableSet<Int>>()
        val serialToIndex = mutableMapOf<Int, Int>()

        content.lineSequence().forEach { line ->
            if (line.startsWith("TITLE")) {
                val t = line.substring(10).trim()
                if (title == defaultId || title.isEmpty()) {
                    title = t
                } else if (title.length < 100) {
                    title += " $t"
                }
            } else if (line.startsWith("HELIX ")) {
                try {
                    // HELIX rec: chain 19/20, start 22..25, end 34..37
                    val chain = if (line.length >= 20) line.substring(19, 20).trim() else "A"
                    val startSeq = if (line.length >= 25) line.substring(21, 25).trim().toIntOrNull() ?: 0 else 0
                    val endSeq = if (line.length >= 37) line.substring(33, 37).trim().toIntOrNull() ?: 0 else 0
                    if (startSeq > 0 && endSeq >= startSeq) {
                        helices.add(SecStructRange(chain.ifEmpty { "A" }, startSeq, endSeq))
                    }
                } catch (_: Exception) {}
            } else if (line.startsWith("SHEET ")) {
                try {
                    // SHEET rec: chain 22, start 23..26, end 34..37
                    val chain = if (line.length >= 22) line.substring(21, 22).trim() else "A"
                    val startSeq = if (line.length >= 26) line.substring(22, 26).trim().toIntOrNull() ?: 0 else 0
                    val endSeq = if (line.length >= 37) line.substring(33, 37).trim().toIntOrNull() ?: 0 else 0
                    if (startSeq > 0 && endSeq >= startSeq) {
                        sheets.add(SecStructRange(chain.ifEmpty { "A" }, startSeq, endSeq))
                    }
                } catch (_: Exception) {}
            } else if (line.startsWith("ATOM  ") || line.startsWith("HETATM")) {
                val isHetero = line.startsWith("HETATM")
                try {
                    val serial = line.substring(6, min(11, line.length)).trim().toIntOrNull() ?: (atoms.size + 1)
                    val name = if (line.length >= 16) line.substring(12, 16).trim() else ""
                    val resName = if (line.length >= 20) line.substring(17, 20).trim() else ""
                    val chainId = if (line.length >= 22) line.substring(21, 22).trim().ifEmpty { "A" } else "A"
                    val resSeq = if (line.length >= 26) line.substring(22, 26).trim().toIntOrNull() ?: 1 else 1

                    val x = if (line.length >= 38) line.substring(30, 38).trim().toFloatOrNull() ?: 0f else 0f
                    val y = if (line.length >= 46) line.substring(38, 46).trim().toFloatOrNull() ?: 0f else 0f
                    val z = if (line.length >= 54) line.substring(46, 54).trim().toFloatOrNull() ?: 0f else 0f

                    val occ = if (line.length >= 60) line.substring(54, 60).trim().toFloatOrNull() ?: 1.0f else 1.0f
                    val bFactor = if (line.length >= 66) line.substring(60, 66).trim().toFloatOrNull() ?: 0.0f else 0.0f

                    val sym = if (line.length >= 78) {
                        line.substring(76, 78).trim()
                    } else ""

                    val elementSym = if (sym.isNotEmpty()) {
                        sym
                    } else {
                        extractElementFromAtomName(name)
                    }

                    val inHelix = helices.any { it.chain == chainId && resSeq in it.start..it.end }
                    val inSheet = sheets.any { it.chain == chainId && resSeq in it.start..it.end }

                    val element = Element.fromSymbol(elementSym)
                    val atom = Atom(
                        serial = serial,
                        name = name,
                        element = element,
                        resName = resName,
                        chainId = chainId,
                        resSeq = resSeq,
                        x = x,
                        y = y,
                        z = z,
                        occupancy = occ,
                        tempFactor = bFactor,
                        isHetero = isHetero,
                        isHelix = inHelix,
                        isSheet = inSheet
                    )
                    serialToIndex[serial] = atoms.size
                    atoms.add(atom)

                    chainResidueSet.getOrPut(chainId) { mutableSetOf() }.add(resSeq)
                } catch (_: Exception) {}
            } else if (line.startsWith("CONECT")) {
                try {
                    val parts = line.split("\\s+".toRegex()).filter { it.isNotEmpty() }
                    if (parts.size >= 3) {
                        val srcSerial = parts[1].toIntOrNull()
                        if (srcSerial != null) {
                            for (i in 2 until parts.size) {
                                val dstSerial = parts[i].toIntOrNull()
                                if (dstSerial != null && srcSerial < dstSerial) {
                                    explicitBonds.add(srcSerial to dstSerial)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        if (atoms.isEmpty()) {
            return Molecule.EMPTY.copy(id = defaultId, title = "Empty Molecule")
        }

        // Geometric Center
        var sumX = 0.0
        var sumY = 0.0
        var sumZ = 0.0
        for (a in atoms) {
            sumX += a.x
            sumY += a.y
            sumZ += a.z
        }
        val cx = (sumX / atoms.size).toFloat()
        val cy = (sumY / atoms.size).toFloat()
        val cz = (sumZ / atoms.size).toFloat()

        // Center atoms at origin
        val centeredAtoms = atoms.map {
            it.copy(x = it.x - cx, y = it.y - cy, z = it.z - cz)
        }

        // Bounding Extent
        var maxDistSq = 0f
        for (a in centeredAtoms) {
            val dSq = a.x * a.x + a.y * a.y + a.z * a.z
            if (dSq > maxDistSq) maxDistSq = dSq
        }
        val maxExtent = max(sqrt(maxDistSq), 5.0f)

        // Generate Covalent Bonds
        val bonds = computeBonds(centeredAtoms, explicitBonds, serialToIndex)

        // Chains
        val chains = chainResidueSet.map { (cid, residues) ->
            val atomCount = centeredAtoms.count { it.chainId == cid }
            Chain(id = cid, atomCount = atomCount, residueCount = residues.size)
        }.sortedBy { it.id }

        // Chemical Formula & Mass
        val counts = mutableMapOf<String, Int>()
        var mw = 0f
        for (a in centeredAtoms) {
            counts[a.element.symbol] = (counts[a.element.symbol] ?: 0) + 1
            mw += a.element.mass
        }
        val formula = buildString {
            val c = counts["C"]
            if (c != null) append("C").append(if (c > 1) c else "")
            val h = counts["H"]
            if (h != null) append("H").append(if (h > 1) h else "")
            counts.keys.filter { it != "C" && it != "H" }.sorted().forEach { sym ->
                val cnt = counts[sym] ?: 0
                append(sym).append(if (cnt > 1) cnt else "")
            }
        }

        return Molecule(
            id = defaultId,
            title = if (title.isBlank()) defaultId else title,
            atoms = centeredAtoms,
            bonds = bonds,
            chains = chains,
            center = floatArrayOf(cx, cy, cz),
            maxExtent = maxExtent,
            formula = formula,
            molecularWeight = mw
        )
    }

    private fun extractElementFromAtomName(name: String): String {
        val trimmed = name.trim().uppercase()
        if (trimmed.isEmpty()) return "C"
        if (trimmed.length >= 2 && trimmed[0].isLetter() && trimmed[1].isLowerCase()) {
            return trimmed.substring(0, 2)
        }
        val firstChar = trimmed.first { it.isLetter() }
        return firstChar.toString()
    }

    private fun computeBonds(
        atoms: List<Atom>,
        explicitBonds: List<Pair<Int, Int>>,
        serialToIndex: Map<Int, Int>
    ): List<Bond> {
        val result = mutableListOf<Bond>()
        val bondSet = mutableSetOf<Long>()

        fun addBond(i: Int, j: Int) {
            val a = min(i, j)
            val b = max(i, j)
            val key = (a.toLong() shl 32) or (b.toLong() and 0xFFFFFFFFL)
            if (bondSet.add(key)) {
                result.add(Bond(a, b))
            }
        }

        for ((s1, s2) in explicitBonds) {
            val i1 = serialToIndex[s1]
            val i2 = serialToIndex[s2]
            if (i1 != null && i2 != null && i1 != i2) {
                addBond(i1, i2)
            }
        }

        val maxAtomsForBondDetection = 8000
        val count = min(atoms.size, maxAtomsForBondDetection)
        val cellSize = 2.4f
        val grid = mutableMapOf<Long, MutableList<Int>>()

        fun cellKey(x: Float, y: Float, z: Float): Long {
            val xi = (x / cellSize).toInt()
            val yi = (y / cellSize).toInt()
            val zi = (z / cellSize).toInt()
            return (xi.toLong() and 0x1FFFFFL shl 42) or
                    (yi.toLong() and 0x1FFFFFL shl 21) or
                    (zi.toLong() and 0x1FFFFFL)
        }

        for (i in 0 until count) {
            val a = atoms[i]
            if (a.isWater) continue
            val key = cellKey(a.x, a.y, a.z)
            grid.getOrPut(key) { mutableListOf() }.add(i)
        }

        for (i in 0 until count) {
            val a1 = atoms[i]
            if (a1.isWater) continue

            val xi = (a1.x / cellSize).toInt()
            val yi = (a1.y / cellSize).toInt()
            val zi = (a1.z / cellSize).toInt()

            for (dx in -1..1) {
                for (dy in -1..1) {
                    for (dz in -1..1) {
                        val neighborKey = ((xi + dx).toLong() and 0x1FFFFFL shl 42) or
                                ((yi + dy).toLong() and 0x1FFFFFL shl 21) or
                                ((zi + dz).toLong() and 0x1FFFFFL)
                        val neighborAtoms = grid[neighborKey] ?: continue

                        for (j in neighborAtoms) {
                            if (i >= j) continue
                            val a2 = atoms[j]
                            val dxVal = a1.x - a2.x
                            val dyVal = a1.y - a2.y
                            val dzVal = a1.z - a2.z
                            val distSq = dxVal * dxVal + dyVal * dyVal + dzVal * dzVal

                            if (distSq < 0.25f) continue

                            val maxDist = a1.element.covRadius + a2.element.covRadius + 0.45f
                            if (distSq <= maxDist * maxDist) {
                                addBond(i, j)
                            }
                        }
                    }
                }
            }
        }

        return result
    }
}

package com.ryangustafson.kotmol.data.parser

import com.ryangustafson.kotmol.data.model.Atom
import com.ryangustafson.kotmol.data.model.AtomGrid
import com.ryangustafson.kotmol.data.model.Bond
import com.ryangustafson.kotmol.data.model.Chain
import com.ryangustafson.kotmol.data.model.Contacts
import com.ryangustafson.kotmol.data.model.Element
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.model.Residue
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The file cannot be shown. The message says why, in words for the person who opened it. */
class UnreadableStructure(message: String) : Exception(message)

/**
 * Reads files in the PDB format, where every value has its fixed columns.
 *
 * Of a file with many models only the first one is read, and of an atom with several possible places only the most likely one.
 */
object PdbParser {
    const val MAX_ATOMS = 250_000

    /** No file starts with more remarks than this. */
    private const val MAX_LINES_BEFORE_ATOMS = 200_000

    private val STANDARD_RESIDUES = setOf(
        "ALA", "ARG", "ASN", "ASP", "CYS", "GLN", "GLU", "GLY", "HIS", "ILE", "LEU", "LYS", "MET", "PHE", "PRO", "SER", "THR", "TRP", "TYR", "VAL",
        "A", "C", "G", "U", "DA", "DC", "DG", "DT"
    )

    fun parse(content: String, defaultId: String = "Structure"): Molecule = parse(content.lineSequence(), defaultId)

    fun parse(lines: Sequence<String>, defaultId: String): Molecule = File(defaultId).apply { read(lines) }.build()

    private class Range(val chain: String, val start: Int, val end: Int)

    private class File(private val id: String) {
        private val atoms = ArrayList<Atom>()
        private val places = StringBuilder() // for every atom the letter of its alternate place, or a space
        private val connections = ArrayList<IntArray>()
        private val helices = ArrayList<Range>()
        private val sheets = ArrayList<Range>()
        private val title = StringBuilder()
        private var models = 0
        private var isOtherModel = false
        private var isCif = false

        fun read(lines: Sequence<String>) {
            var count = 0
            for (line in lines) {
                if (++count > MAX_LINES_BEFORE_ATOMS && atoms.isEmpty()) break
                when {
                    line.startsWith("ATOM  ") || line.startsWith("HETATM") -> if (!isOtherModel) readAtom(line)
                    line.startsWith("MODEL ") -> {
                        models++
                        isOtherModel = atoms.isNotEmpty()
                    }
                    line.startsWith("CONECT") -> connections += readConnection(line)
                    line.startsWith("TITLE") -> if (title.length < 200) title.append(' ').append(line.drop(10).trim())
                    line.startsWith("HELIX ") -> readRange(line, 19, 21)?.let { helices += it }
                    line.startsWith("SHEET ") -> readRange(line, 21, 22)?.let { sheets += it }
                    line.startsWith("_atom_site.") -> isCif = true
                }
                if (isCif) break
            }
        }

        private fun String.columns(from: Int, to: Int) = if (length <= from) "" else substring(from, min(to, length)).trim()

        private fun String.number(from: Int, to: Int) = columns(from, to).toFloatOrNull()?.takeIf { it.isFinite() }

        /** Numbers that have become too long for their columns go on with letters: after 9999 comes A000. */
        private fun String.count(from: Int, to: Int): Int? {
            val text = columns(from, to)
            text.toIntOrNull()?.let { return it }
            if (text.length != to - from || !text[0].isLetter()) return null
            val value = text.toLongOrNull(36) ?: return null
            var first = 10L
            var decimal = 10L
            repeat(text.length - 1) {
                first *= 36
                decimal *= 10
            }
            return (value - first + decimal).takeIf { it in 0..Int.MAX_VALUE }?.toInt()
        }

        private fun readRange(line: String, chainAt: Int, startAt: Int): Range? {
            val start = line.count(startAt, startAt + 4) ?: return null
            val end = line.count(33, 37) ?: return null
            return Range(line.columns(chainAt, chainAt + 1).ifEmpty { "A" }, start, end)
        }

        private fun readConnection(line: String): IntArray {
            val inColumns = (6 until line.trimEnd().length step 5).map { line.columns(it, it + 5) }.filter { it.isNotEmpty() }
            val parts = if (inColumns.all { it.toIntOrNull() != null }) inColumns else line.drop(6).trim().split(' ')
            return parts.mapNotNull { it.toIntOrNull() }.toIntArray()
        }

        private fun readAtom(line: String) {
            // An atom without a place cannot be drawn.
            val x = line.number(30, 38) ?: return
            val y = line.number(38, 46) ?: return
            val z = line.number(46, 54) ?: return
            if (atoms.size == MAX_ATOMS) throw UnreadableStructure("This structure has more than $MAX_ATOMS atoms. That is too much for this app.")

            val isHetero = line.startsWith("HETATM")
            val residue = line.columns(17, 21).uppercase()
            atoms += Atom(
                serial = line.count(6, 11) ?: -1,
                name = line.columns(12, 16),
                element = Element.ofSymbol(line.columns(76, 78)) ?: elementOf(line, residue, isHetero),
                resName = residue,
                chainId = line.columns(21, 22).ifEmpty { "A" },
                resSeq = line.count(22, 26) ?: 1,
                insCode = line.columns(26, 27),
                x = x, y = y, z = z,
                occupancy = line.number(54, 60) ?: 1f,
                tempFactor = line.number(60, 66) ?: 0f,
                isHetero = isHetero
            )
            places.append(line[16])
        }

        /** The element from the name of the atom: " CA " is a carbon atom, "CA  " is calcium. */
        private fun elementOf(line: String, residue: String, isHetero: Boolean): Element {
            val columns = line.substring(12, 16)
            val name = columns.trim()
            if (name.equals(residue, ignoreCase = true)) Element.ofSymbol(name)?.let { return it }
            val isLong = columns[0].isLetter() && !(name.length == 4 && name[0] == 'H')
            if (isLong && isHetero && residue !in STANDARD_RESIDUES) Element.ofSymbol(columns.take(2))?.let { return it }
            return name.firstOrNull { it.isLetter() }?.let { Element.ofSymbol(it.toString()) } ?: Element.UNKNOWN
        }

        fun build(): Molecule {
            if (isCif) throw UnreadableStructure("This is an mmCIF file. KotMol can only read files in the PDB format.")
            if (atoms.isEmpty()) throw UnreadableStructure("There are no atoms in this file. KotMol reads files in the PDB format.")

            val kept = mostLikelyPlaces()
            val runs = residues(kept)
            val segments = segments(kept, runs)
            val inChain = BooleanArray(runs.size).also { is_ -> segments.forEach { s -> s.forEach { is_[it] = true } } }
            val residues = runs.mapIndexed { i, r -> if (kept[r.first].isHetero && !inChain[i]) r.copy(trace = -1) else r }

            val cx = kept.sumOf { it.x.toDouble() } / kept.size
            val cy = kept.sumOf { it.y.toDouble() } / kept.size
            val cz = kept.sumOf { it.z.toDouble() } / kept.size
            val placed = ArrayList<Atom>(kept.size)
            residues.forEachIndexed { i, r ->
                val first = kept[r.first]
                fun isIn(ranges: List<Range>) = r.trace >= 0 && ranges.any { it.chain == first.chainId && first.resSeq in it.start..it.end }
                val isHelix = isIn(helices)
                val isSheet = !isHelix && isIn(sheets)
                for (a in r.first..r.last) {
                    val atom = kept[a]
                    placed += atom.copy(
                        x = (atom.x - cx).toFloat(), y = (atom.y - cy).toFloat(), z = (atom.z - cz).toFloat(),
                        isHelix = isHelix, isSheet = isSheet,
                        // Changed amino acids are listed like ligands, but they are part of the chain.
                        isHetero = atom.isHetero && !inChain[i]
                    )
                }
            }

            return Molecule(
                id = id,
                title = title.trim().replace(Regex("\\s+"), " ").ifEmpty { id },
                atoms = placed,
                bonds = bonds(placed),
                chains = placed.indices.groupBy { placed[it].chainId }.toSortedMap().map { (chain, all) ->
                    Chain(chain, all.size, residues.count { placed[it.first].chainId == chain })
                },
                residues = residues,
                segments = segments,
                disulfideBonds = Contacts.disulfides(placed),
                polarContactCount = Contacts.countPolar(placed),
                maxExtent = max(5f, sqrt(placed.maxOf { it.x * it.x + it.y * it.y + it.z * it.z })),
                formula = formula(placed),
                molecularWeight = placed.sumOf { it.element.mass.toDouble() }.toFloat(),
                modelCount = max(1, models)
            )
        }

        private fun residues(atoms: List<Atom>): List<Residue> {
            val found = ArrayList<Residue>()
            var first = 0
            for (i in 1..atoms.size) {
                if (i < atoms.size && atoms[i].isSameResidue(atoms[first])) continue
                val all = first until i
                val trace = all.firstOrNull { atoms[it].isAlphaCarbon } ?: all.firstOrNull { atoms[it].name == "C4'" || atoms[it].name == "C4*" }
                found += Residue(first, i - 1, trace ?: -1)
                first = i
            }
            return found
        }

        /** An atom, or a whole side chain, may be listed at several places. Together they would be a tangle. */
        private fun mostLikelyPlaces(): List<Atom> {
            if (places.all { it == ' ' }) return atoms
            val kept = ArrayList<Atom>(atoms.size)
            for (r in residues(atoms)) {
                val all = r.first..r.last
                val best = all.filter { places[it] != ' ' }.maxByOrNull { atoms[it].occupancy }
                for (i in all) {
                    if (best == null || places[i] == ' ' && atoms[i].resName == atoms[best].resName || places[i] == places[best]) kept += atoms[i]
                }
            }
            return kept
        }

        /** Chains without their gaps: neighbors are as far apart as the bond between them allows. */
        private fun segments(atoms: List<Atom>, residues: List<Residue>): List<IntArray> {
            val found = ArrayList<IntArray>()
            val current = ArrayList<Int>()
            fun finish() {
                if (current.size >= 2) found += current.toIntArray()
                current.clear()
            }
            residues.forEachIndexed { i, r ->
                val before = current.lastOrNull()?.let { atoms[residues[it].trace] }
                val here = atoms.getOrNull(r.trace)
                val isNext = before != null && here != null && before.chainId == here.chainId && before.name == here.name &&
                    before.distanceTo(here) < if (here.isAlphaCarbon) 4.6f else 8f
                if (!isNext) finish()
                if (here != null) current += i
            }
            finish()
            return found
        }

        private fun bonds(atoms: List<Atom>): List<Bond> {
            val found = LinkedHashSet<Bond>()
            val bySerial = HashMap<Int, Int>()
            atoms.forEachIndexed { i, a -> bySerial[a.serial] = if (a.serial in bySerial) -1 else i } // -1: the number is not unique
            for (serials in connections) {
                val from = bySerial[serials.firstOrNull() ?: continue] ?: continue
                for (n in 1 until serials.size) {
                    val to = bySerial[serials[n]] ?: continue
                    if (from >= 0 && to >= 0 && from != to) found += Bond(min(from, to), max(from, to))
                }
            }

            // Ions have no bonds, metals only have those with carbon that are listed, and a water molecule only has those of its own.
            fun canBond(a: Atom) = !a.element.isIon
            fun isOrganic(a: Atom) = a.element == Element.CARBON || a.element.isHydrogen
            val grid = AtomGrid(atoms, 3.6f, ::canBond)
            for (i in atoms.indices) {
                val a = atoms[i]
                if (canBond(a)) grid.near(i) { j, distance ->
                    val b = atoms[j]
                    if (j > i && distance > 0.5f && distance <= a.element.covRadius + b.element.covRadius + 0.45f &&
                        (!a.isWater && !b.isWater || a.isSameResidue(b)) && !(a.element.isHydrogen && b.element.isHydrogen) &&
                        !(a.element.isMetal && isOrganic(b)) && !(b.element.isMetal && isOrganic(a))
                    ) found += Bond(i, j)
                }
            }
            return found.toList()
        }

        /** Carbon first, then hydrogen, then the rest by the alphabet. Without carbon, all by the alphabet. */
        private fun formula(atoms: List<Atom>): String {
            val counts = atoms.filter { it.element != Element.UNKNOWN }.groupingBy { it.element.symbol }.eachCount().toSortedMap()
            val first = if ("C" in counts) listOf("C", "H").filter { it in counts } else emptyList()
            return (first + (counts.keys - first.toSet())).joinToString("") { it + if (counts.getValue(it) > 1) counts[it] else "" }
        }
    }
}

package com.ryangustafson.kotmol

import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.parser.PdbParser
import java.io.File
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Writes files in the PDB format, to have something to read. */
object Pdb {
    fun atom(
        serial: Int, name: String, residue: String, number: Int, x: Double, y: Double, z: Double, element: String = "",
        chain: String = "A", alternate: String = " ", insertion: String = " ", occupancy: Double = 1.0, isHetero: Boolean = false
    ): String = String.format(
        Locale.US, "%-6s%5d %-4s%s%3s %s%4d%s   %8.3f%8.3f%8.3f%6.2f%6.2f          %2s",
        if (isHetero) "HETATM" else "ATOM", serial, if (name.length < 4 && element.length < 2) " $name" else name, alternate, residue, chain, number, insertion,
        x, y, z, occupancy, 10.0, element
    )

    fun file(vararg lines: String) = lines.joinToString("\n")

    /** Helices next to each other. Every residue has 8 atoms. */
    fun protein(residues: Int, perChain: Int = 200): String = buildString {
        var serial = 1
        for (r in 0 until residues) {
            val chain = r / perChain
            val i = r % perChain
            val angle = Math.toRadians(100.0 * i)
            fun add(name: String, radius: Double, height: Double) = appendLine(
                atom(
                    serial++ % 100_000, name, "ASN", i + 1, chain % 8 * 16.0 + radius * cos(angle), chain / 8 * 16.0 + radius * sin(angle), 1.5 * i + height,
                    name.take(1), ('A' + chain % 26).toString()
                )
            )
            add("N", 1.5, -0.9); add("CA", 2.3, 0.0); add("C", 1.6, 1.0); add("O", 2.0, 2.1)
            add("CB", 3.3, -0.5); add("CG", 4.5, 0.2); add("OD1", 5.3, -0.5); add("ND2", 4.7, 1.5)
        }
    }

    fun parse(vararg lines: String): Molecule = PdbParser.parse(file(*lines), "TEST")

    /** One of the structures that come with the app. */
    fun sample(name: String, id: String): Molecule = PdbParser.parse(
        listOf("src/main/assets", "app/src/main/assets").map { File(it, name) }.first { it.exists() }.readText(), id
    )

    val crambin: Molecule by lazy { sample("1crn.pdb", "1CRN") }
    val caffeine: Molecule by lazy { sample("caffeine.pdb", "CAFF") }
    val water: Molecule by lazy { sample("water_box.pdb", "H2O") }
}

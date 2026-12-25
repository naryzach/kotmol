package com.ryangustafson.kotmol

import com.ryangustafson.kotmol.Pdb.atom
import com.ryangustafson.kotmol.data.parser.PdbParser
import com.ryangustafson.kotmol.data.parser.UnreadableStructure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PdbParserTest {

    @Test
    fun testParseSimpleMolecule() {
        val pdb = """
            HEADER    TEST                                    01-OCT-26   TEST
            TITLE     WATER MOLECULE
            HETATM    1  O   HOH W   1       0.000   0.000   0.000  1.00 10.00           O
            HETATM    2  H1  HOH W   1      -0.757   0.586   0.000  1.00 10.00           H
            HETATM    3  H2  HOH W   1       0.757   0.586   0.000  1.00 10.00           H
            CONECT    1    2    3
            END
        """.trimIndent()

        val mol = PdbParser.parse(pdb, "TEST")
        assertEquals("TEST", mol.id)
        assertEquals("WATER MOLECULE", mol.title)
        assertEquals(3, mol.totalAtoms)
        assertEquals(2, mol.totalBonds)
        assertEquals("H2O", mol.formula)
        assertTrue(mol.molecularWeight > 17.9f && mol.molecularWeight < 18.1f)
    }

    @Test
    fun testParseCaffeine() {
        val pdb = """
            HEADER    SMALL MOLECULE                          01-OCT-26   CAFF
            TITLE     CAFFEINE
            HETATM    1  C1  CAF A   1      -1.921   0.490   0.000  1.00 20.00           C
            HETATM    2  N1  CAF A   1      -0.640   1.037   0.000  1.00 20.00           N
            HETATM    3  C2  CAF A   1       0.518   0.261   0.000  1.00 20.00           C
            CONECT    1    2
            CONECT    2    3
            END
        """.trimIndent()

        val mol = PdbParser.parse(pdb, "CAFF")
        assertEquals(3, mol.totalAtoms)
        assertEquals(2, mol.totalBonds)
        assertEquals("C2N", mol.formula)
    }

    @Test
    fun testRainbowSequenceRange() {
        val pdb = """
            ATOM      1  CA  MET A   1       0.000   0.000   0.000  1.00 15.00           C
            ATOM      2  CA  ALA A  10       1.000   1.000   1.000  1.00 15.00           C
            ATOM      3  CA  GLY A  46       2.000   2.000   2.000  1.00 15.00           C
            END
        """.trimIndent()

        val mol = PdbParser.parse(pdb, "POLY")
        assertEquals(1..46, mol.chainRanges["A"])
    }

    @Test
    fun `the samples are what they say`() {
        with(Pdb.crambin) {
            assertEquals(331, totalAtoms) // 327 of the protein, 3 waters, 1 zinc
            assertEquals(46, totalResidues)
            assertEquals(listOf(46), segments.map { it.size })
            assertEquals(listOf(3 to 40, 4 to 32, 16 to 26), disulfideBonds.map { atoms[it.atom1Index].resSeq to atoms[it.atom2Index].resSeq }.sortedBy { it.first })
        }
        with(Pdb.caffeine) {
            assertEquals("C8H10N4O2", formula)
            assertEquals(194.19f, molecularWeight, 0.02f)
            assertEquals(25, totalBonds)
            bonds.forEach { assertTrue(atoms[it.atom1Index].distanceTo(atoms[it.atom2Index]) < 1.6f) }
            fun neighbors(name: String) = bonds.mapNotNull { b ->
                val pair = listOf(atoms[b.atom1Index].name, atoms[b.atom2Index].name)
                if (name in pair) pair.first { it != name } else null
            }.toSet()
            assertEquals(setOf("O13", "N1", "C5"), neighbors("C6"))
            assertEquals(setOf("N3", "C5", "N9"), neighbors("C4"))
        }
        assertEquals(10, Pdb.water.totalBonds)
    }

    @Test
    fun `only the first of many models is shown`() {
        fun model(n: Int, shift: Double) = arrayOf(
            "MODEL     %4d".format(n), atom(1, "CA", "GLY", 1, shift, 0.0, 0.0, "C"), atom(2, "C", "GLY", 1, 1.5 + shift, 0.0, 0.0, "C"), "ENDMDL"
        )
        val mol = Pdb.parse(*model(1, 0.0), *model(2, 0.3), *model(3, 0.6), "CONECT    1    2")
        assertEquals(2, mol.totalAtoms)
        assertEquals(1, mol.totalBonds)
        assertEquals(3, mol.modelCount)
    }

    @Test
    fun `of several places of an atom the most likely one is shown`() {
        val mol = Pdb.parse(
            atom(1, "CA", "SER", 1, 0.0, 0.0, 0.0, "C"),
            atom(2, "CB", "SER", 1, 1.5, 0.0, 0.0, "C", alternate = "A", occupancy = 0.4),
            atom(3, "CB", "SER", 1, 1.4, 0.7, 0.0, "C", alternate = "B", occupancy = 0.6),
            // Two kinds of residue at the same place
            atom(4, "CA", "LEU", 2, 3.8, 0.0, 0.0, "C", alternate = "A", occupancy = 0.6),
            atom(5, "CA", "ILE", 2, 3.9, 0.0, 0.0, "C", alternate = "B", occupancy = 0.4),
            atom(6, "CG1", "ILE", 2, 5.4, 0.0, 0.0, "C", alternate = "B", occupancy = 0.4)
        )
        assertEquals(listOf(1, 3, 4), mol.atoms.map { it.serial })
        assertEquals(listOf("SER", "LEU"), mol.residues.map { mol.atoms[it.first].resName })
    }

    @Test
    fun `elements are known, also without their own column`() {
        fun element(name: String, residue: String, element: String = "", isHetero: Boolean = true, raw: String? = null): String {
            val line = atom(1, name, residue, 1, 0.0, 0.0, 0.0, element, isHetero = isHetero)
            return Pdb.parse(if (raw == null) line else line.replaceRange(12, 16, raw)).atoms[0].element.name
        }
        assertEquals("Selenium", element("SE", "MSE", "SE"))
        assertEquals("Copper", element("CU", "CU", "CU"))
        assertEquals("Chlorine", element("CL", "CL", raw = "CL  "))
        assertEquals("Iron", element("FE", "HEM", raw = "FE  "))
        assertEquals("Calcium", element("CA", "CA", raw = "CA  "))
        assertEquals("Carbon", element("CA", "ALA", isHetero = false))
        assertEquals("Carbon", element("CA", "ALA", isHetero = false, raw = "CA  "))
        assertEquals("Carbon", element("CD", "PRO", isHetero = false))
        assertEquals("Hydrogen", element("HG11", "VAL", isHetero = false))
        assertEquals("Hydrogen", element("1HB", "VAL", isHetero = false, raw = "1HB "))
        assertEquals("Unknown", element("1", "LIG", raw = " 1  "))
        assertTrue(Pdb.parse(atom(1, "SE", "MSE", 1, 0.0, 0.0, 0.0, "SE")).molecularWeight > 78f)
    }

    @Test
    fun `a calcium ion is not a residue`() {
        val mol = Pdb.parse(atom(1, "CA", "GLY", 1, 0.0, 0.0, 0.0, "C"), atom(2, "CA", "CA", 90, 9.0, 0.0, 0.0, "CA", isHetero = true))
        assertEquals(1, mol.totalResidues)
        assertEquals("Calcium", mol.atoms[1].element.name)
    }

    @Test
    fun `odd lines do not spoil the rest`() {
        val good = atom(1, "CA", "GLY", 1, 0.0, 0.0, 0.0, "C")
        val mol = Pdb.parse(
            "TITLE", "TITLE     A STRUCTURE", "TITLE    2 WITH TWO LINES", "HELIX", "SHEET    x", "CONECT", "CONECT    1", "ATOM  ", "ATOM      9  CA  GLY A   9     ",
            good, atom(2, "C", "GLY", 1, 1.5, 0.0, 0.0, "C").replace("   1.500", "     ***"), atom(3, "O", "GLY", 1, 1.0, 0.0, 0.0, "O").replace("   1.000   0", "     NaN   0")
        )
        assertEquals(1, mol.totalAtoms)
        assertEquals("A STRUCTURE WITH TWO LINES", mol.title)
    }

    @Test
    fun `helices and strands may have negative numbers and stand anywhere`() {
        fun ca(serial: Int, number: Int, chain: String = "A") = atom(serial, "CA", "ALA", number, serial * 3.8, 0.0, 0.0, "C", chain)
        val mol = Pdb.parse(
            ca(1, -2), ca(2, -1), ca(3, 0), ca(4, 1), ca(5, 2), ca(6, -2, "B"),
            "HELIX    1   1 ALA A   -2  ALA A    0  1                                   3",
            "SHEET    1   A 1 ALA A   1  ALA A   2  0"
        )
        assertEquals(3, mol.helixResidueCount)
        assertEquals(2, mol.sheetResidueCount)
        assertFalse(mol.atoms.last().isHelix)
        assertEquals(-2..2, mol.chainRanges["A"])
    }

    @Test
    fun `listed bonds are found for long numbers and in both directions`() {
        fun pair(first: Int, vararg lines: String) = Pdb.parse(
            atom(first, "C1", "LIG", 1, 0.0, 0.0, 0.0, "C", isHetero = true), atom(first + 1, "ZN", "LIG", 1, 4.0, 0.0, 0.0, "ZN", isHetero = true), *lines
        ).totalBonds
        assertEquals(1, pair(10001, "CONECT1000110002"))
        assertEquals(1, pair(7, "CONECT    8    7"))
        assertEquals(1, pair(7, "CONECT 7 8"))
        assertEquals(1, pair(7, "CONECT    7    8", "CONECT    8    7"))
        assertEquals(0, pair(7, "CONECT    7    9"))
    }

    @Test
    fun `ions and waters are not bonded to what is near`() {
        val mol = Pdb.parse(
            atom(1, "NA", "NA", 1, 0.0, 0.0, 0.0, "NA", isHetero = true),
            atom(2, "O", "HOH", 2, 2.4, 0.0, 0.0, "O", isHetero = true),
            atom(3, "C", "GLY", 3, 3.7, 0.0, 0.0, "C")
        )
        assertEquals(0, mol.totalBonds)
    }

    @Test
    fun `metals are bonded to nitrogen but not to carbon`() {
        val mol = Pdb.parse(
            atom(1, "ZN", "ZN", 1, 0.0, 0.0, 0.0, "ZN", isHetero = true),
            atom(2, "NE2", "HIS", 2, 2.1, 0.0, 0.0, "N"),
            atom(3, "CD1", "ILE", 3, 0.0, 2.1, 0.0, "C")
        )
        assertEquals(1, mol.totalBonds)
        assertEquals(setOf(0, 1), mol.bonds.single().let { setOf(it.atom1Index, it.atom2Index) })
    }

    @Test
    fun `large structures get all their bonds, and quickly`() {
        val text = Pdb.protein(2500)
        val start = System.nanoTime()
        val mol = PdbParser.parse(text, "BIG")
        assertTrue("took too long", System.nanoTime() - start < 10_000_000_000)
        assertEquals(20_000, mol.totalAtoms)
        val bonded = mol.bonds.flatMapTo(HashSet()) { listOf(it.atom1Index, it.atom2Index) }
        assertEquals(20_000, bonded.size)
        assertEquals(13, mol.segments.size)
        assertTrue("${mol.polarContactCount}", mol.polarContactCount > 200)
    }

    @Test
    fun `changed amino acids belong to the chain, gaps do not`() {
        fun ca(number: Int, x: Double, residue: String = "ALA", isHetero: Boolean = false, insertion: String = " ") =
            atom(number, "CA", residue, number, x, 0.0, 0.0, "C", isHetero = isHetero, insertion = insertion)
        val mol = Pdb.parse(ca(1, 0.0), ca(2, 3.8, "MSE", isHetero = true), ca(2, 7.6, insertion = "A"), ca(8, 20.0), ca(9, 23.8), ca(50, 60.0, "LIG", isHetero = true))
        assertEquals(listOf(3, 2), mol.segments.map { it.size })
        assertEquals(5, mol.totalResidues)
        assertFalse(mol.atoms[1].isHetero)
        assertTrue(mol.atoms.last().isHetero)
        assertEquals("ALA 2A", mol.atomOf("A", 2, "A")?.residueLabel)
        assertEquals("MSE 2", mol.atomOf("A", 2)?.residueLabel)
    }

    @Test
    fun `DNA has a backbone and side chains`() {
        val mol = Pdb.parse(
            atom(1, "P", "DA", 1, 0.0, 0.0, 0.0, "P"), atom(2, "C4'", "DA", 1, 3.0, 0.0, 0.0, "C"), atom(3, "N9", "DA", 1, 5.0, 0.0, 0.0, "N"),
            atom(4, "P", "DG", 2, 0.0, 6.0, 0.0, "P"), atom(5, "C4'", "DG", 2, 3.0, 6.0, 0.0, "C"), atom(6, "N9", "DG", 2, 5.0, 6.0, 0.0, "N")
        )
        assertEquals(listOf(2), mol.segments.map { it.size })
        assertEquals(listOf("N9", "N9"), mol.atoms.filter { it.isSideChain }.map { it.name })
    }

    @Test
    fun `numbers that are too long for their column go on with letters`() {
        val line = atom(1, "O", "HOH", 1, 0.0, 0.0, 0.0, "O", isHetero = true)
        assertEquals(10_000, Pdb.parse(line.replaceRange(22, 26, "A000")).atoms[0].resSeq)
        assertEquals(10_037, Pdb.parse(line.replaceRange(22, 26, "A011")).atoms[0].resSeq)
        assertEquals(100_000, Pdb.parse(line.replaceRange(6, 11, "A0000")).atoms[0].serial)
    }

    @Test
    fun `what cannot be shown is explained`() {
        fun problem(text: String) = assertThrows(UnreadableStructure::class.java) { PdbParser.parse(text, "X") }.message!!
        assertTrue(problem("").contains("no atoms"))
        assertTrue(problem("Dear diary").contains("no atoms"))
        assertTrue(problem("data_1CRN\nloop_\n_atom_site.group_PDB\nATOM 1 N N . THR A 1 1 17.047 14.099 3.625").contains("mmCIF"))
        val line = atom(1, "O", "HOH", 1, 0.0, 0.0, 0.0, "O")
        assertTrue(assertThrows(UnreadableStructure::class.java) { PdbParser.parse(generateSequence { line }, "X") }.message!!.contains("250000"))
    }

    @Test
    fun `a file that has changed is not the same structure`() {
        val line = atom(1, "O", "HOH", 1, 0.0, 0.0, 0.0, "O")
        assertNotEquals(Pdb.parse(line), Pdb.parse(line))
    }
}

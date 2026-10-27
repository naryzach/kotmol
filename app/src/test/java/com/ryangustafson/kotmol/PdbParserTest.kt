package com.ryangustafson.kotmol

import com.ryangustafson.kotmol.data.parser.PdbParser
import org.junit.Assert.assertEquals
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
        assertEquals(1, mol.minResSeq)
        assertEquals(46, mol.maxResSeq)
    }
}

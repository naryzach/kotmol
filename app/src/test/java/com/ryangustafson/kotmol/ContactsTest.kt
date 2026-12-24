package com.ryangustafson.kotmol

import com.ryangustafson.kotmol.Pdb.atom
import com.ryangustafson.kotmol.data.model.Annotations
import com.ryangustafson.kotmol.data.model.Contacts
import com.ryangustafson.kotmol.data.model.CustomAnnotation
import com.ryangustafson.kotmol.data.model.LabelMode
import com.ryangustafson.kotmol.ui.gl.Labels
import com.ryangustafson.kotmol.ui.gl.Room
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactsTest {
    /** Two chains with the same numbers. Residue 5 of B is next to residue 1 of A. */
    private val twoChains = Pdb.parse(
        atom(1, "N", "SER", 1, 0.0, 0.0, 0.0, "N"), atom(2, "CA", "SER", 1, 1.5, 0.0, 0.0, "C"), atom(3, "OG", "SER", 1, 3.0, 0.0, 0.0, "O"),
        atom(4, "N", "GLY", 2, 0.0, 2.5, 0.0, "N"),
        atom(5, "CA", "GLY", 5, 20.0, 0.0, 0.0, "C"),
        atom(6, "CA", "LYS", 1, 40.0, 0.0, 0.0, "C", "B"),
        atom(7, "OD1", "ASP", 5, 3.0, 2.8, 0.0, "O", "B"), atom(8, "CA", "ASP", 5, 3.0, 5.0, 0.0, "C", "B"),
        atom(9, "O", "HOH", 100, 3.0, -2.9, 0.0, "O", isHetero = true)
    )

    @Test
    fun `hydrogen bonds of a residue`() {
        fun partners(withWater: Boolean) = Contacts.hydrogenBonds(twoChains, 1, withWater).map { twoChains.atoms[it.atom2Index].serial }
        // The backbone of the next residue does not count.
        assertEquals(listOf(7, 9), partners(true))
        assertEquals(listOf(7), partners(false))
        assertEquals(2.8f, Contacts.hydrogenBonds(twoChains, 1, false)[0].distance, 0.001f)
    }

    @Test
    fun `pins and labels stay with their chain`() {
        val pin = CustomAnnotation(chainId = "B", resSeq = 1, resName = "LYS", text = "Active site")
        val lost = pin.copy(chainId = "C")
        val label = Labels.of(twoChains, LabelMode.NONE, listOf(pin, lost)).single()
        assertEquals("LYS 1", label.detail)
        assertEquals(twoChains.atoms.first { it.serial == 6 }.x, label.x, 0f)

        assertEquals(listOf("SER 1 A", "GLY 5 A", "LYS 1 B", "ASP 5 B"), Labels.of(twoChains, LabelMode.EVERY_5, emptyList()).map { it.text })
    }

    @Test
    fun `labels of the samples`() {
        fun labels(mode: LabelMode) = Labels.of(Pdb.crambin, mode, emptyList()).map { it.text }
        assertEquals(6, labels(LabelMode.KEY_SITES).size)
        assertTrue(labels(LabelMode.KEY_SITES).all { it.startsWith("CYS") })
        assertEquals(46, labels(LabelMode.ALL_RESIDUES).size)
        assertEquals(listOf("ZN 201"), labels(LabelMode.LIGANDS))
        assertEquals("N1", Labels.of(Pdb.caffeine, LabelMode.LIGANDS, emptyList()).first().text)
    }

    @Test
    fun `texts do not cover each other`() {
        val room = Room(100f, 100f, most = 3)
        assertNotNull(room.place(50f, 50f, 20f, 10f))
        assertNull(room.place(55f, 55f, 20f, 10f))
        assertNull(room.place(-50f, 50f, 20f, 10f))
        assertNotNull(room.place(50f, 61f, 20f, 10f))
        assertNotNull(room.place(50f, 80f, 20f, 10f))
        assertTrue(room.isFull)
        assertNull(room.place(20f, 20f, 5f, 5f))
    }

    @Test
    fun `notes and pins are read as they were saved`() {
        val all = Annotations(
            "Zn\tsite 100 % sure,\nsecond line \u03b1\u2192\u03b2",
            listOf(
                CustomAnnotation(chainId = "A", resSeq = -3, insCode = "B", resName = "HIS", text = "50 % + tab\t", colorHex = 0xFFFB7185),
                CustomAnnotation(chainId = "1", resSeq = 7, text = "x")
            )
        )
        assertEquals(all, Annotations.decode(all.encode()))
        assertEquals(Annotations(), Annotations.decode(""))
        assertEquals("kept", Annotations.decode("what\npin\tbroken\n%zz\nnotes\tkept").notes)
    }
}

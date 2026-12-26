package com.ryangustafson.kotmol

import com.ryangustafson.kotmol.data.model.BackgroundTheme
import com.ryangustafson.kotmol.data.model.ColorScheme
import com.ryangustafson.kotmol.data.model.Contacts
import com.ryangustafson.kotmol.data.model.Look
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.model.Representation
import com.ryangustafson.kotmol.data.parser.PdbParser
import com.ryangustafson.kotmol.ui.gl.Camera
import com.ryangustafson.kotmol.ui.gl.Colors
import com.ryangustafson.kotmol.ui.gl.Frame
import com.ryangustafson.kotmol.ui.gl.Projection
import com.ryangustafson.kotmol.ui.gl.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class SceneTest {
    private val crambin = Pdb.crambin
    private fun view(camera: Camera = Camera(), m: Molecule = crambin, width: Int = 1080, height: Int = 2400, left: Int = 0, bottom: Int = 0) =
        Projection(camera, m.maxExtent, width, height, left, bottom)

    @Test
    fun `everything fits into the free part of the screen`() {
        for ((width, height, left, bottom) in listOf(listOf(1080, 2400, 0, 0), listOf(1080, 2400, 0, 1200), listOf(2400, 1080, 900, 0), listOf(600, 600, 0, 0))) {
            for (turn in 0..350 step 35) for (m in listOf(crambin, Pdb.caffeine, Pdb.water)) {
                val view = view(Camera(rotX = turn * 0.7f, rotY = turn.toFloat()), m, width, height, left, bottom)
                for (a in m.atoms) {
                    val spot = view.project(a)!!
                    assertTrue("$width x $height: ${spot.x}, ${spot.y}", spot.x in left.toFloat()..width.toFloat() && spot.y in 0f..(height - bottom).toFloat())
                }
            }
        }
    }

    @Test
    fun `the graphics chip gets the same places as the labels`() {
        val view = view(Camera(33f, -70f, 2f, -3f, 1.7f, 1f, 2f, -4f), left = 200, bottom = 700)
        val turn = view.modelView()
        val project = view.perspective()
        for (a in crambin.atoms) {
            val eye = FloatArray(4) { turn[it] * a.x + turn[4 + it] * a.y + turn[8 + it] * a.z + turn[12 + it] }
            val clip = FloatArray(4) { r -> (0..3).sumOf { (project[4 * it + r] * eye[it]).toDouble() }.toFloat() }
            val spot = view.project(a)!!
            assertEquals(spot.x, (clip[0] / clip[3] + 1) * 540f, 0.05f)
            assertEquals(spot.y, (1 - clip[1] / clip[3]) * 1200f, 0.05f)
            assertTrue(clip[2] / clip[3] in -1f..1f)
        }
    }

    @Test
    fun `a tapped atom moves to the middle and stays there`() {
        val overview = Camera(rotX = 40f, rotY = 130f)
        for (a in crambin.atoms.filter { it.name == "CB" }) {
            val close = overview.focusedOn(a, crambin.maxExtent)
            for (camera in listOf(close, close.copy(rotX = -80f, rotY = 10f), overview.towards(close, 1f))) {
                val spot = view(camera).project(a)!!
                assertEquals(540f, spot.x, 0.1f)
                assertEquals(1200f, spot.y, 0.1f)
            }
            assertTrue(close.zoom > overview.zoom)
        }
    }

    @Test
    fun `fingers keep what is under them`() {
        val view = view(Camera(zoom = 1.3f, panX = 2f))
        val target = Projection(view.moved(0f, 0f, 1.5f, 700f, 900f), crambin.maxExtent, 1080, 2400)
        // The middle of the structure is moved away from the fingers by the same factor.
        val before = view.project(0f, 0f, 0f)!!
        val after = target.project(0f, 0f, 0f)!!
        assertEquals((before.x - 700f) * 1.5f, after.x - 700f, 0.1f)
        assertEquals((before.y - 900f) * 1.5f, after.y - 900f, 0.1f)

        val moved = Projection(view.moved(30f, -40f), crambin.maxExtent, 1080, 2400).project(0f, 0f, 0f)!!
        assertEquals(before.x + 30f, moved.x, 0.1f)
        assertEquals(before.y - 40f, moved.y, 0.1f)
        assertEquals(Camera.MAX_ZOOM, view.moved(0f, 0f, 1000f).zoom, 0f)
        assertEquals(Camera.MIN_ZOOM, view.moved(0f, 0f, 0.0001f).zoom, 0f)
    }

    @Test
    fun `what is behind the eye is left out`() {
        val close = view(Camera(zoom = 60f))
        assertTrue(crambin.atoms.any { close.project(it) == null })
        assertTrue(crambin.atoms.mapNotNull { close.project(it) }.all { it.depth >= close.near })
    }

    @Test
    fun `every look shows every kind of structure`() {
        for (m in listOf(crambin, Pdb.caffeine, Pdb.water)) for (r in Representation.entries) {
            val painted = Painter(Frame(Scene.of(m, Look(r)), Camera()), 90, 160).paint()
            assertTrue("${m.id} as $r: ${painted.drawn}", painted.drawn > 60)
        }
    }

    @Test
    fun `spacefilling atoms have their real size`() {
        val oxygen = Pdb.parse(Pdb.atom(1, "O", "HOH", 1, 0.0, 0.0, 0.0, "O", isHetero = true))
        val frame = Frame(Scene.of(oxygen, Look(Representation.SPACEFILL)), Camera())
        val view = Projection(Camera(), oxygen.maxExtent, 400, 400)
        val radius = sqrt(Painter(frame, 400, 400).paint().drawn / Math.PI) * view.unitsPerPixel
        assertEquals(1.52, radius, 0.02)
    }

    @Test
    fun `ribbons are complete and finite`() {
        for (m in listOf(crambin, PdbParser.parse(Pdb.protein(1700), "BIG"), PdbParser.parse(Pdb.protein(2, 2), "SHORT"))) {
            val ribbon = Scene.of(m, Look(Representation.RIBBON)).ribbon
            assertEquals(0, ribbon.size % Scene.RIBBON_SIZE)
            assertTrue(ribbon.all { it.isFinite() })
            for (i in ribbon.indices step Scene.RIBBON_SIZE) assertEquals(1f, sqrt((3..5).sumOf { (ribbon[i + it] * ribbon[i + it]).toDouble() }).toFloat(), 0.01f)
            // The band goes past every residue.
            for (r in m.residues.filter { it.trace >= 0 }) {
                val a = m.atoms[r.trace]
                assertTrue((ribbon.indices step Scene.RIBBON_SIZE).any { abs(ribbon[it] - a.x) < 2f && abs(ribbon[it + 1] - a.y) < 2f && abs(ribbon[it + 2] - a.z) < 2f })
            }
        }
    }

    @Test
    fun `taps only find what can be seen`() {
        val backbone = Scene.of(crambin, Look(Representation.BACKBONE, hideWaters = true, hideLigands = true))
        val all = Scene.of(crambin, Look(Representation.SPACEFILL))
        val view = view()
        val front = crambin.atoms.indices.maxBy { view.eyeZ(crambin.atoms[it].x, crambin.atoms[it].y, crambin.atoms[it].z) }
        assertEquals(front, view.project(crambin.atoms[front])!!.let { all.pick(view, it.x, it.y, 40f) })
        assertEquals(-1, all.pick(view, 5f, 5f, 40f))
        for (x in 40..1040 step 40) for (y in 600..1800 step 40) {
            val hit = backbone.pick(view, x.toFloat(), y.toFloat(), 40f)
            if (hit >= 0) assertEquals("CA", crambin.atoms[hit].name)
        }
    }

    @Test
    fun `filters leave out what they name, but not what is looked at`() {
        fun shown(look: Look, focus: Int = -1) = Scene.of(crambin, look, focus).let { s -> crambin.atoms.filterIndexed { i, _ -> s.isShown(i) } }
        assertTrue(shown(Look(hideWaters = true)).none { it.isWater })
        assertTrue(shown(Look(hideLigands = true)).let { all -> all.any { it.isWater } && all.none { it.resName == "ZN" } })
        assertTrue(shown(Look(hideSideChains = true)).none { it.isSideChain })
        assertTrue(shown(Look(Representation.RIBBON)).any { it.resName == "ZN" })
        val zinc = crambin.atoms.indexOfFirst { it.resName == "ZN" }
        assertTrue(shown(Look(Representation.RIBBON, hideLigands = true), zinc).any { it.resName == "ZN" })

        val tyrosine = crambin.atoms.indexOfFirst { it.name == "OH" }
        val bonds = Contacts.hydrogenBonds(crambin, tyrosine, true)
        val pocket = Scene.of(crambin, Look(Representation.RIBBON, hideSideChains = true), tyrosine, bonds)
        for (b in bonds) assertTrue(pocket.isShown(b.atom1Index) && pocket.isShown(b.atom2Index))
        assertTrue(pocket.spheres.size > 12 * Scene.SPHERE_SIZE)
    }

    @Test
    fun `chains and backgrounds have colors that can be told apart`() {
        val m = PdbParser.parse(Pdb.protein(24, 2), "MANY")
        val byChain = Colors(m, Look(colorScheme = ColorScheme.CHAIN))
        assertEquals(12, m.segments.map { byChain.of(m.residues[it[0]].trace) }.toSet().size)
        // What is not part of a chain keeps the colors of its elements.
        for (scheme in listOf(ColorScheme.RAINBOW, ColorScheme.SECONDARY_STRUCTURE, ColorScheme.HYDROPHOBICITY, ColorScheme.RESIDUE)) {
            assertEquals(4, Pdb.caffeine.atoms.indices.map { Colors(Pdb.caffeine, Look(colorScheme = scheme)).of(it) }.toSet().size)
        }
        val carbon = crambin.atoms.indexOfFirst { it.name == "CA" }
        assertNotEquals(Colors(crambin, Look()).of(carbon), Colors(crambin, Look(background = BackgroundTheme.WHITE)).of(carbon))
        for (scheme in ColorScheme.entries) for (i in crambin.atoms.indices) assertTrue(Colors(crambin, Look(colorScheme = scheme)).of(i) in 0..0xFFFFFF)
    }

    @Test
    fun `nothing to show is no problem`() {
        assertEquals(0, Scene.of(Molecule.EMPTY, Look()).spheres.size)
        assertNull(Molecule.EMPTY.residueOf(0))
        assertNotNull(Projection(Camera(), 10f, 1, 1).project(0f, 0f, 0f))
        assertEquals(-1, Scene.EMPTY.pick(view(), 5f, 5f, 50f))
    }
}

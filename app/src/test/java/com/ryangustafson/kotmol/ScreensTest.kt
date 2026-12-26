package com.ryangustafson.kotmol

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.ryangustafson.kotmol.data.model.Look
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.parser.PdbParser
import com.ryangustafson.kotmol.data.parser.UnreadableStructure
import com.ryangustafson.kotmol.ui.KotMolApp
import com.ryangustafson.kotmol.ui.KotMolViewModel
import com.ryangustafson.kotmol.ui.gl.Camera
import com.ryangustafson.kotmol.ui.gl.Frame
import com.ryangustafson.kotmol.ui.gl.Projection
import com.ryangustafson.kotmol.ui.theme.KotMolTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPOutputStream
import kotlin.math.abs

/**
 * Uses the app the way a person would, with structures that are made up instead of fetched. The tests named "pictures" also save a
 * picture of every screen in `build/screens`. There is no graphics chip here: [Painter] draws the structures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-port-xhdpi")
class ScreensTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val answers = ConcurrentHashMap<String, CompletableDeferred<Molecule>>()
    private fun answer(id: String) = answers.getOrPut(id) { CompletableDeferred() }
    private fun newModel() = KotMolViewModel(app) { id -> answer(id).await() }
    private lateinit var model: KotMolViewModel

    private var frame: () -> Frame = { error("There is no picture yet") }
    private var isPainting = false

    /** Four helices with a ligand and water. */
    private val fourChains by lazy {
        val chains = Pdb.protein(96, 24)
        val more = (0 until 6).map { Pdb.atom(9001 + it, "O", "HOH", 301 + it, 8.0 + 7 * it, 9.0, 6.0 * it, "O", isHetero = true) } +
            listOf("FE" to 0.0, "NA" to 2.0, "NB" to -2.0).map { (name, x) -> Pdb.atom(9100, name, "HEM", 142, 8.0 + x, 0.0, 18.0, if (name == "FE") "FE" else "N", isHetero = true) }
        val helices = ('A'..'D').map { "HELIX    1   1 ASN $it    2  ASN $it   23  1                                  22" }
        PdbParser.parse((listOf("TITLE     FOUR HELICES THAT HOLD A HEME GROUP BETWEEN THEM") + helices + chains.trimEnd() + more).joinToString("\n"), "4HHB")
    }

    @Composable
    private fun PaintedSurface(frame: () -> Frame, modifier: Modifier) {
        SideEffect { this.frame = frame }
        Canvas(modifier) {
            val now = frame()
            if (!isPainting) return@Canvas // it takes a while
            val width = size.width.toInt()
            val height = size.height.toInt()
            drawImage(Bitmap.createBitmap(Painter(now, width, height).paint().pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap())
        }
    }

    @Composable
    private fun App() = KotMolTheme { KotMolApp(model) { frame, modifier -> PaintedSurface(frame, modifier) } }

    private fun launch() {
        rule.runOnUiThread { model = newModel() }
        rule.setContent { App() }
        waitForStructure("1CRN")
    }

    private fun waitForStructure(id: String) = waitUntil("$id is not shown") { frame().scene.molecule.id == id }

    /** Shapes are made in the background. */
    private fun waitForDrawing() = waitUntil("The structure is not drawn as chosen") { frame().scene.look == model.look.value }

    private fun isShown(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = waitUntil("\"$text\" is not shown") { isShown(text) }

    private fun waitUntil(problem: String, condition: () -> Boolean) {
        try {
            rule.waitUntil(problem, 15_000) {
                rule.waitForIdle()
                condition()
            }
        } catch (e: ComposeTimeoutException) {
            val shown = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes().flatMap { it.config[SemanticsProperties.Text] }
            throw AssertionError("$problem. On the screen: $shown", e)
        }
    }

    private fun tap(text: String) = rule.onAllNodes(hasText(text) and hasClickAction()).onFirst().performClick()

    /** Like [performScrollTo], which only moves the innermost list. */
    private fun SemanticsNodeInteraction.bringIntoView(): SemanticsNodeInteraction {
        performScrollTo()
        val node = fetchSemanticsNode()
        generateSequence(node.parent) { it.parent }.filter { SemanticsProperties.VerticalScrollAxisRange in it.config }.forEach { list ->
            val top = node.positionInRoot.y
            val room = list.boundsInRoot
            val by = if (top < room.top) top - room.top else (top + node.size.height - room.bottom).coerceAtLeast(0f)
            if (by != 0f) rule.runOnUiThread { list.config[SemanticsActions.ScrollBy].action!!(0f, by) }
        }
        rule.waitForIdle()
        return this
    }

    /** Something in a list that may have to be scrolled first. */
    private fun choose(text: String) = rule.onAllNodes(hasText(text) and hasClickAction()).onFirst().bringIntoView().performClick()

    private fun tapIcon(description: String) = rule.onAllNodesWithContentDescription(description, substring = true).onFirst().performClick()

    private fun field(label: String) = rule.onAllNodes(hasSetTextAction() and hasText(label)).onFirst()

    private fun openTool(name: String) {
        tapIcon("Tools")
        waitFor(name)
        rule.onAllNodes(hasText(name) and hasClickAction()).onFirst().bringIntoView().performClick()
        rule.waitForIdle()
    }

    private fun fetch(id: String) {
        openTool("Fetch from PDB")
        field("PDB ID").performTextReplacement(id)
        rule.onNode(hasText("Fetch") and hasClickAction()).performClick()
    }

    private val structure get() = rule.onNodeWithContentDescription("3D view", substring = true)

    private fun projection() = frame().let {
        val size = structure.fetchSemanticsNode().size
        Projection(it.camera, it.scene.molecule.maxExtent, size.width, size.height, it.coveredLeft, it.coveredBottom)
    }

    /** Taps the atom, at a place where nothing is in front of it. */
    private fun tapAtom(which: (index: Int) -> Boolean): Int {
        waitForDrawing()
        val view = projection()
        val scene = frame().scene
        val (atom, spot) = scene.molecule.atoms.indices.filter(which).firstNotNullOf { i ->
            view.project(scene.molecule.atoms[i])?.takeIf { scene.pick(view, it.x, it.y, 40f) == i }?.let { i to it }
        }
        structure.performTouchInput { click(Offset(spot.x, spot.y)) }
        settle()
        waitUntil("The atom is not shown up close") { frame().scene.focus == atom }
        return atom
    }

    /** A tap only counts when no second one follows. Then the camera needs its time. */
    private fun settle() {
        rule.mainClock.advanceTimeBy(1_500)
        rule.waitForIdle()
    }

    private fun back() {
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
    }

    private val doNotFit = mutableListOf<String>()

    /** Texts that are cut off, or broken in the middle of a word. Those that end in an ellipsis are names that can be long. */
    private fun textsThatDoNotFit(): List<String> =
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { SemanticsActions.SetText !in it.config }
            .mapNotNull { node ->
                val input = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }
                    .firstOrNull()?.layoutInput ?: return@mapNotNull null
                if (input.overflow == TextOverflow.Ellipsis) return@mapNotNull null
                // The layout that Compose hands out here was made for more room than the text got, so it is made again.
                val layout = TextMeasurer(input.fontFamilyResolver, input.density, input.layoutDirection)
                    .measure(input.text, input.style, TextOverflow.Clip, constraints = Constraints(maxWidth = node.size.width + 1))
                val text = input.text.text
                val broken = (0 until layout.lineCount - 1).map { layout.getLineEnd(it) }.any { end ->
                    end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
                }
                text.takeIf { broken || layout.size.height > node.size.height + 2 }
            }

    /** All windows of the app from back to front: the screen, and menus, sheets and questions over it. */
    @Suppress("UNCHECKED_CAST")
    private fun windows(): List<View> {
        val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
        return (global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<View>).toList()
    }

    private fun picture(name: String) {
        waitForDrawing()
        doNotFit += textsThatDoNotFit().map { "$name: $it" }
        rule.runOnUiThread {
            isPainting = true
            val screen = rule.activity.window.decorView
            val picture = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(picture)
            screen.draw(canvas)
            windows().filter { it !== screen && it.isShown && it.width > 0 }.forEach { window ->
                val place = window.layoutParams as WindowManager.LayoutParams
                val isMenu = place.type != WindowManager.LayoutParams.TYPE_APPLICATION && place.type != WindowManager.LayoutParams.TYPE_BASE_APPLICATION
                canvas.save()
                if (isMenu) {
                    canvas.translate(place.x.toFloat(), place.y.toFloat())
                } else {
                    canvas.drawColor(0x66000000)
                    canvas.translate((screen.width - window.width) / 2f, (screen.height - window.height) / 2f)
                }
                window.draw(canvas)
                canvas.restore()
            }
            isPainting = false
            val file = File("build/screens/$name.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun pictures(look: String) {
        launch()
        picture("$look-01-start")
        choose("Ribbon (Cartoon)")
        choose("Secondary Structure")
        settle()
        picture("$look-02-ribbon")
        choose("More settings")
        rule.waitForIdle()
        rule.onNodeWithText("BACKGROUND").assertIsDisplayed()
        picture("$look-03-more-settings")
        choose("Publication Light")
        choose("More settings")
        choose("Side chains")
        rule.onNode(hasText("WATER STRUCTURE", substring = true)).bringIntoView().performClick()
        settle()
        picture("$look-04-closed-light")
        tapIcon("Tools")
        waitFor("Reset view")
        picture("$look-05-tools")
        tap("Samples")
        waitFor("Caffeine")
        picture("$look-06-samples")
        tap("Caffeine")
        waitForStructure("CAFF")
        picture("$look-07-caffeine")

        fetch("4HHB")
        rule.mainClock.advanceTimeBy(500)
        waitFor("Fetching 4HHB")
        picture("$look-08-loading")
        answer("4HHB").complete(fourChains)
        waitForStructure("4HHB")
        waitFor("Fetched 4HHB")
        picture("$look-09-fetched")
        rule.mainClock.advanceTimeBy(6_000)
        waitUntil("The message does not go away") { !isShown("Fetched 4HHB") }
        rule.runOnUiThread { model.change { Look() } }
        tapAtom { fourChains.atoms[it].name == "ND2" }
        waitFor("+ Pin")
        picture("$look-10-atom")
        tap("+ Pin")
        waitFor("Unpin")
        picture("$look-11-pinned")
        openTool("Labels & notes")
        waitFor("NOTES ON 4HHB")
        picture("$look-12-sheet")
        choose("All Residues")
        choose("Chain C")
        field("Residue number").bringIntoView().performTextReplacement("99")
        waitFor("There is no such residue in chain C")
        picture("$look-13-no-residue")
        field("Residue number").performTextReplacement("12")
        field("Label, such as Active site").performTextReplacement("Active site")
        rule.onNodeWithContentDescription("Gold").bringIntoView().performClick()
        rule.onNodeWithText("Add pin").bringIntoView().performClick()
        waitFor("PINS (2)")
        rule.onNodeWithText("Remove all").performScrollTo()
        picture("$look-14-pins")
        rule.onNodeWithText("Residues in chains").performScrollTo()
        picture("$look-15-found")
        rule.onNodeWithText("Done").performClick()
        waitUntil("The sheet is not closed") { !isShown("NOTES ON") }
        picture("$look-16-atom-labels")
        tapIcon("Leave this atom")
        settle()
        picture("$look-17-labels")

        openTool("Fetch from PDB")
        picture("$look-18-fetch")
        field("PDB ID").performTextReplacement("hhb4")
        picture("$look-19-no-id")
        field("PDB ID").performTextReplacement("9zzz")
        rule.onNode(hasText("Fetch") and hasClickAction()).performClick()
        answer("9ZZZ").completeExceptionally(UnreadableStructure("9ZZZ was not found. Check the ID. Very large structures are not available in the PDB format."))
        waitFor("9ZZZ was not found")
        picture("$look-20-not-found")
        tap("OK")
        waitUntil("The message is still there") { !isShown("9ZZZ was not found") }

        assertTrue("These texts do not fit:\n" + doNotFit.distinct().joinToString("\n"), doNotFit.isEmpty())
    }

    @Test
    fun picturesOnAPhone() = pictures("phone")

    @Test
    @Config(qualifiers = "w320dp-h640dp-port-xhdpi")
    fun picturesOnASmallPhone() = pictures("small")

    @Test
    fun picturesWithLargeLetters() {
        RuntimeEnvironment.setFontScale(1.3f)
        pictures("large")
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xhdpi")
    fun picturesOnItsSide() = pictures("side")

    @Test
    fun fingersTurnMoveAndZoom() {
        launch()
        val start = frame().camera
        structure.performTouchInput { swipe(Offset(200f, 300f), Offset(500f, 300f), 200) }
        settle()
        val turned = frame().camera
        assertTrue("$turned", turned.rotY - start.rotY in 100f..160f)
        assertEquals(start.rotX, turned.rotX, 1f)
        assertEquals(start.zoom, turned.zoom, 0f)

        // Two fingers, and then one of them stays a while: that must not turn it.
        structure.performTouchInput {
            down(0, Offset(350f, 400f)); down(1, Offset(450f, 400f))
            repeat(10) { moveBy(0, Offset(-10f, 0f), 0); moveBy(1, Offset(10f, 0f)) }
            up(0)
            repeat(5) { moveBy(1, Offset(0f, 30f)) }
            up(1)
        }
        settle()
        val zoomed = frame().camera
        assertTrue("$zoomed", zoomed.zoom in 2.5f..3.01f) // three times as far apart, but a gesture needs a moment to begin
        assertEquals(turned.rotX, zoomed.rotX, 0f)
        assertEquals(turned.rotY, zoomed.rotY, 0f)

        structure.performTouchInput { doubleClick(Offset(300f, 300f)) }
        settle()
        assertEquals(Camera(), frame().camera)
    }

    @Test
    fun aTappedAtomIsShownUpClose() {
        launch()
        val before = frame().camera
        val atom = tapAtom { Pdb.crambin.atoms[it].name == "OH" || Pdb.crambin.atoms[it].name == "ND2" }
        waitFor(Pdb.crambin.atoms[atom].residueLabel)
        val spot = projection().let { it.project(frame().scene.molecule.atoms[atom])!!.let { s -> Offset(s.x - it.centerX, s.y - it.centerY) } }
        assertTrue("$spot", abs(spot.x) < 1f && abs(spot.y) < 1f)
        back()
        assertEquals(before, frame().camera)
        assertTrue(!isShown("+ Pin"))

        // Beside the structure a tap only opens and closes the panel.
        assertTrue(isShown("REPRESENTATION"))
        structure.performTouchInput { click(Offset(10f, height * 0.2f)) }
        settle()
        assertTrue(!isShown("REPRESENTATION"))
        assertEquals(before, frame().camera)
    }

    @Test
    fun spinningIsAsFastOnEveryScreen() {
        launch()
        val start = frame().camera.rotY
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { model.toggleAutoSpin() }
        rule.mainClock.advanceTimeBy(2_000)
        assertEquals(54f, frame().camera.rotY - start, 3f)
        rule.runOnUiThread { model.toggleAutoSpin() }
        rule.mainClock.advanceTimeBy(100)
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun onlyTheLastRequestCounts() {
        launch()
        fetch("1SLO")
        rule.runOnUiThread { model.fetchPdb("4HHB") }
        answer("4HHB").complete(fourChains)
        waitForStructure("4HHB")
        answer("1SLO").complete(Pdb.water)
        settle()
        assertEquals("4HHB", frame().scene.molecule.id)

        rule.runOnUiThread { model.fetchPdb("2SLO") }
        rule.mainClock.advanceTimeBy(500)
        waitFor("Fetching 2SLO")
        tap("Cancel")
        rule.waitForIdle()
        assertTrue(!isShown("Fetching 2SLO"))
        answer("2SLO").complete(Pdb.water)
        settle()
        assertEquals("4HHB", frame().scene.molecule.id)
    }

    @Test
    fun notesAndPinsAreKeptForTheirStructure() {
        launch()
        openTool("Labels & notes")
        waitFor("NOTES ON 1CRN")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Three bridges")
        rule.runOnIdle { model.pin(model.molecule.value.atomOf("A", 3)!!, "Bridge") }
        rule.runOnUiThread { model.loadSample(1) }
        waitForStructure("CAFF")
        rule.runOnIdle { assertTrue(model.annotations.value.isEmpty) }
        // The app is started again.
        lateinit var later: KotMolViewModel
        rule.runOnUiThread { later = newModel() }
        waitUntil("The notes are gone") { later.annotations.value.notes == "Three bridges" }
        assertEquals("Bridge", later.annotations.value.pins.single().text)
        rule.runOnUiThread { later.unpin(later.annotations.value.pins.map { it.id }) }
        assertTrue(later.annotations.value.pins.isEmpty())
    }

    @Test
    fun filesAreOpenedAndProblemsExplained() {
        launch()
        fun open(name: String, content: ByteArray) {
            val uri = Uri.parse("content://files/$name")
            shadowOf(app.contentResolver).registerInputStream(uri, content.inputStream())
            rule.runOnUiThread { model.open(uri) }
        }
        val text = Pdb.file("MODEL        1", Pdb.atom(1, "O", "HOH", 1, 0.0, 0.0, 0.0, "O"), "ENDMDL", "MODEL        2").toByteArray()
        open("my.ligand_model-1.pdb", text)
        waitForStructure("MY.LIGAND_MODEL-1")
        waitFor("2 models")
        open("zipped.pdb.gz", ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text) } }.toByteArray())
        waitForStructure("ZIPPED")
        open("photo.jpg", ByteArray(300_000) { (it * 31).toByte() })
        waitFor("There are no atoms in this file")
        open("empty.pdb", ByteArray(0))
        waitUntil("Loading does not end") { model.loading.value == null }
        assertTrue(isShown("There are no atoms in this file"))
        rule.runOnUiThread { model.open(Uri.parse("content://nobody/gone.pdb")) }
        waitFor("The file could not be read")
        assertEquals("ZIPPED", frame().scene.molecule.id)
    }

    @Test
    fun thePlaceIsKeptWhenTheScreenIsMadeAnew() {
        val restoration = StateRestorationTester(rule)
        rule.runOnUiThread { model = newModel() }
        restoration.setContent { App() }
        waitForStructure("1CRN")
        val atom = tapAtom { Pdb.crambin.atoms[it].name == "OH" }
        val camera = frame().camera
        restoration.emulateSavedInstanceStateRestore()
        waitForStructure("1CRN")
        settle()
        assertEquals(camera, frame().camera)
        waitFor(Pdb.crambin.atoms[atom].residueLabel)
        // Another structure is seen as a whole.
        rule.runOnUiThread { model.loadSample(1) }
        waitForStructure("CAFF")
        assertEquals(Camera(), frame().camera)
        assertTrue(!isShown("+ Pin"))
    }

    @Test
    fun theRealAppStarts() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("1CRN")
            waitFor("REPRESENTATION")
            scenario.recreate()
            waitFor("1CRN")
        }
    }
}

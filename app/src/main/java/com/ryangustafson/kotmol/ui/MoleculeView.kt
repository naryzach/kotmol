package com.ryangustafson.kotmol.ui

import android.opengl.GLSurfaceView
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ryangustafson.kotmol.data.model.Contact
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.ui.gl.Camera
import com.ryangustafson.kotmol.ui.gl.Frame
import com.ryangustafson.kotmol.ui.gl.Label
import com.ryangustafson.kotmol.ui.gl.MolecularRenderer
import com.ryangustafson.kotmol.ui.gl.Projection
import com.ryangustafson.kotmol.ui.gl.Room
import com.ryangustafson.kotmol.ui.gl.Scene
import com.ryangustafson.kotmol.ui.theme.Cyan400
import com.ryangustafson.kotmol.ui.theme.Slate950
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow

/** From where the structure is seen, and which part of the screen is free for it. */
@Stable
class ViewState(private val scope: CoroutineScope, camera: Camera) {
    var camera by mutableStateOf(camera)
        private set
    var size by mutableStateOf(IntSize.Zero)
    var coveredLeft by mutableStateOf(0)
    var coveredBottom by mutableStateOf(0)
    private var motion: Job? = null

    fun projection(molecule: Molecule): Projection? =
        if (size.width <= 0 || size.height <= 0) null else Projection(camera, molecule.maxExtent, size.width, size.height, coveredLeft, coveredBottom)

    fun set(to: Camera) {
        motion?.cancel()
        camera = to
    }

    fun glide(to: Camera) {
        motion?.cancel()
        val from = camera
        motion = scope.launch { animate(0f, 1f, animationSpec = tween(450)) { part, _ -> camera = from.towards(to, part) } }
    }

    fun turn(x: Float, y: Float) {
        camera = camera.copy(rotX = (camera.rotX + x) % 360f, rotY = (camera.rotY + y) % 360f)
    }
}

@Composable
fun rememberViewState(): ViewState {
    val scope = rememberCoroutineScope()
    val saver = listSaver<ViewState, Float>(
        save = { with(it.camera) { listOf(rotX, rotY, panX, panY, zoom, targetX, targetY, targetZ) } },
        restore = { ViewState(scope, Camera(it[0], it[1], it[2], it[3], it[4], it[5], it[6], it[7])) }
    )
    return rememberSaveable(saver = saver) { ViewState(scope, Camera()) }
}

/** Shows one frame with the graphics chip. */
@Composable
fun GraphicsSurface(frame: () -> Frame, onProblem: (String) -> Unit, modifier: Modifier) {
    val report by rememberUpdatedState(onProblem)
    var surface by remember { mutableStateOf<GLSurfaceView?>(null) }
    AndroidView(
        factory = { context ->
            GLSurfaceView(context).apply {
                val renderer = MolecularRenderer { problem -> post { report(problem) } }
                setEGLContextClientVersion(2)
                preserveEGLContextOnPause = true
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                tag = renderer
                surface = this
            }
        },
        update = { view ->
            (view.tag as MolecularRenderer).frame = frame()
            view.requestRender()
        },
        modifier = modifier
    )
    // Nothing is drawn while the app is in the background.
    LifecycleResumeEffect(surface) {
        surface?.onResume()
        onPauseOrDispose { surface?.onPause() }
    }
}

/**
 * The structure with its labels. One finger turns it, two move and zoom it. [surface] draws the picture below the labels, tests put
 * something else there.
 */
@Composable
fun MoleculeView(
    state: ViewState,
    scene: Scene,
    background: Int,
    hasFog: Boolean,
    isSpinning: Boolean,
    labels: List<Label>,
    bonds: List<Contact>,
    onTap: (atom: Int) -> Unit,
    onDoubleTap: () -> Unit,
    surface: @Composable (frame: () -> Frame, modifier: Modifier) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(isSpinning) {
        var last = 0L
        while (isSpinning) withFrameNanos { now ->
            // As fast on every screen, however often it is refreshed.
            if (last != 0L) state.turn(0f, 27f * ((now - last) / 1e9f).coerceAtMost(0.1f))
            last = now
        }
    }
    val molecule = scene.molecule
    val tap by rememberUpdatedState { at: Offset, reach: Float -> onTap(state.projection(molecule)?.let { scene.pick(it, at.x, at.y, reach) } ?: -1) }
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val shown by rememberUpdatedState(molecule)

    Box(
        modifier
            .onSizeChanged { state.size = it }
            .semantics { contentDescription = "3D view of ${molecule.title}" }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { doubleTap() }, onTap = { tap(it, 24.dp.toPx()) }) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var isMoving = false
                    var hadTwo = false
                    var way = Offset.Zero
                    var spread = 1f
                    do {
                        val event = awaitPointerEvent()
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        if (event.changes.count { it.pressed } > 1) hadTwo = true
                        way += pan
                        spread *= zoom
                        if (way.getDistance() > viewConfiguration.touchSlop || abs(1f - spread) * event.calculateCentroidSize() > viewConfiguration.touchSlop) isMoving = true
                        if (!isMoving) continue
                        if (hadTwo) {
                            // The last finger that is still there after a pinch does nothing.
                            if (event.changes.count { it.pressed && it.previousPressed } > 1) {
                                val center = event.calculateCentroid(useCurrent = false)
                                val factor = zoom.pow(if (zoom < 1f) 1.6f else 1.3f)
                                state.projection(shown)?.let { state.set(it.moved(pan.x, pan.y, factor, center.x, center.y)) }
                            }
                        } else {
                            val degrees = 1f / density
                            state.turn(pan.y * degrees, pan.x * degrees)
                        }
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        surface({ Frame(scene, state.camera, state.coveredLeft, state.coveredBottom, background, hasFog) }, Modifier.fillMaxSize())
        Marks(state, molecule, labels, bonds)
    }
}

private val LABEL = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

/** Labels and hydrogen bonds, over the picture. */
@Composable
private fun Marks(state: ViewState, molecule: Molecule, labels: List<Label>, bonds: List<Contact>) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val texts = remember(labels, bonds, measurer) { HashMap<Any, TextLayoutResult>() }

    fun text(label: Label) = texts.getOrPut(label) {
        measurer.measure(
            buildAnnotatedString {
                append(label.text)
                if (label.detail != null) withStyle(SpanStyle(color = Color(label.color), fontSize = 11.sp)) { append("\n${label.detail}") }
            },
            LABEL
        )
    }

    fun DrawScope.tag(text: TextLayoutResult, place: com.ryangustafson.kotmol.ui.gl.Box, color: Color) {
        val at = Offset(place.left, place.top)
        val size = Size(place.right - place.left, place.bottom - place.top)
        drawRoundRect(Slate950.copy(alpha = 0.88f), at, size, CornerRadius(6.dp.toPx()))
        drawRoundRect(color, at, size, CornerRadius(6.dp.toPx()), Stroke(1.dp.toPx()))
        drawText(text, topLeft = at + Offset(6.dp.toPx(), 2.dp.toPx()))
    }

    Canvas(Modifier.fillMaxSize()) {
        val view = state.projection(molecule) ?: return@Canvas
        val room = Room(size.width, size.height)
        fun put(text: TextLayoutResult, x: Float, y: Float) = room.place(x, y, text.size.width + 12.dp.toPx(), text.size.height + 4.dp.toPx())

        val dashes = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
        val lines = bonds.mapNotNull { bond ->
            val a = view.project(molecule.atoms[bond.atom1Index]) ?: return@mapNotNull null
            val b = view.project(molecule.atoms[bond.atom2Index]) ?: return@mapNotNull null
            Triple(bond, Offset(a.x, a.y), Offset(b.x, b.y))
        }
        for ((_, a, b) in lines) drawLine(Cyan400, a, b, 1.5.dp.toPx(), StrokeCap.Round, dashes)

        // Pins first, then the distances, then the other labels from front to back.
        val (pins, others) = labels.partition { it.isImportant }
        fun draw(label: Label) {
            if (room.isFull) return
            val spot = view.project(label.x, label.y, label.z) ?: return
            if (spot.x !in 0f..size.width || spot.y !in 0f..size.height) return
            val text = text(label)
            put(text, spot.x, spot.y)?.let { tag(text, it, Color(label.color)) }
        }
        pins.forEach(::draw)
        for ((bond, a, b) in lines) {
            val text = texts.getOrPut(bond) { measurer.measure(distance(bond.distance), LABEL) }
            put(text, (a.x + b.x) / 2f, (a.y + b.y) / 2f)?.let { tag(text, it, Cyan400) }
        }
        if (others.isNotEmpty()) others.sortedByDescending { view.eyeZ(it.x, it.y, it.z) }.forEach(::draw)
    }
}

fun distance(value: Float): String = String.format(Locale.US, "%.2f Å", value)

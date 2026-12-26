package com.ryangustafson.kotmol.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.ryangustafson.kotmol.data.model.Contacts
import com.ryangustafson.kotmol.data.model.LabelMode
import com.ryangustafson.kotmol.ui.gl.Camera
import com.ryangustafson.kotmol.ui.gl.Frame
import com.ryangustafson.kotmol.ui.gl.Labels
import com.ryangustafson.kotmol.ui.gl.Scene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun KotMolApp(
    viewModel: KotMolViewModel,
    surface: @Composable (frame: () -> Frame, modifier: Modifier) -> Unit = { frame, modifier -> GraphicsSurface(frame, viewModel::report, modifier) }
) {
    val molecule by viewModel.molecule.collectAsState()
    val look by viewModel.look.collectAsState()
    val labelMode by viewModel.labelMode.collectAsState()
    val annotations by viewModel.annotations.collectAsState()
    val autoSpin by viewModel.autoSpin.collectAsState()
    val loading by viewModel.loading.collectAsState()
    val message by viewModel.message.collectAsState()
    val sample by viewModel.sample.collectAsState()

    var isPanelOpen by rememberSaveable { mutableStateOf(true) }
    var isMenuOpen by rememberSaveable { mutableStateOf(false) }
    var isFetching by rememberSaveable { mutableStateOf(false) }
    var isAnnotating by rememberSaveable { mutableStateOf(false) }

    val view = rememberViewState()
    val identity = System.identityHashCode(molecule)
    var focus by rememberSaveable(identity) { mutableStateOf(-1) }
    var overview by remember(identity) { mutableStateOf<Camera?>(null) }
    var seen by rememberSaveable { mutableStateOf(0) }

    val bonds = remember(molecule, focus, look.hideWaters) {
        if (focus < 0) emptyList() else Contacts.hydrogenBonds(molecule, focus, withWater = !look.hideWaters)
    }
    var showBonds by rememberSaveable { mutableStateOf(true) }
    val labels = remember(molecule, labelMode, annotations.pins) { Labels.of(molecule, labelMode, annotations.pins) }
    val scene by produceState(Scene.EMPTY, molecule, look, focus, bonds) {
        val next = withContext(Dispatchers.Default) { Scene.of(molecule, look, focus, bonds) }
        // A new structure is first seen as a whole. The same one keeps its place, also when the screen is made anew.
        if (seen != identity && molecule.totalAtoms > 0) {
            view.set(Camera())
            seen = identity
        }
        value = next
    }

    fun leaveFocus(to: Camera = overview ?: Camera()) {
        focus = -1
        overview = null
        view.glide(to)
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.open(uri) }

    BackHandler(enabled = focus >= 0) { leaveFocus() }
    BackHandler(enabled = isMenuOpen) { isMenuOpen = false }

    val safe = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF000000 or look.background.color.toLong()))) {
        // On a wide screen the panel is at the side, or there would be no room for the structure.
        val isWide = maxWidth > maxHeight
        val height = maxHeight
        var panelWidth by remember { mutableStateOf(0) }
        val coveredLeft by animateIntAsState(if (isWide && isPanelOpen) panelWidth else 0, tween(220), label = "covered")
        LaunchedEffect(coveredLeft) { view.coveredLeft = coveredLeft }

        MoleculeView(
            state = view,
            scene = scene,
            background = look.background.color,
            hasFog = look.depthCueing,
            isSpinning = autoSpin,
            labels = if (scene.molecule === molecule) labels else emptyList(),
            bonds = if (showBonds && scene.molecule === molecule) bonds else emptyList(),
            onTap = { atom ->
                if (isMenuOpen) {
                    isMenuOpen = false
                } else if (atom >= 0 && scene.molecule === molecule) {
                    if (focus < 0) overview = view.camera
                    focus = atom
                    view.glide(view.camera.focusedOn(molecule.atoms[atom], molecule.maxExtent))
                } else if (focus >= 0) {
                    leaveFocus()
                } else {
                    isPanelOpen = !isPanelOpen
                }
            },
            onDoubleTap = { leaveFocus(Camera()) },
            surface = surface,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            Modifier
                .align(if (isWide) Alignment.BottomStart else Alignment.BottomCenter)
                .onSizeChanged {
                    if (isWide && isPanelOpen) panelWidth = it.width
                    view.coveredBottom = if (isWide) 0 else it.height
                }
                .windowInsetsPadding(safe)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .widthIn(max = if (isWide) 380.dp else 640.dp)
                .heightIn(max = if (isWide) height - 64.dp else height * 0.58f),
            contentAlignment = if (isWide) Alignment.BottomStart else Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible = isPanelOpen,
                enter = fadeIn(tween(180)) + expandVertically(tween(220), expandFrom = Alignment.Bottom),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(200), shrinkTowards = Alignment.Bottom)
            ) {
                DisplayPanel(molecule, look, viewModel::change, onClose = { isPanelOpen = false })
            }
            AnimatedVisibility(
                visible = !isPanelOpen,
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it }
            ) {
                ClosedPanel(molecule, look, onOpen = { isPanelOpen = true })
            }
        }

        Badge(molecule, Modifier.align(Alignment.TopStart).windowInsetsPadding(safe).padding(start = 14.dp, top = 6.dp, end = 72.dp))

        Column(
            modifier = Modifier
                .align(if (isWide) Alignment.TopEnd else Alignment.TopCenter)
                .windowInsetsPadding(safe)
                .padding(start = 14.dp, top = if (isWide) 6.dp else 58.dp, end = 72.dp)
                .widthIn(max = if (isWide) 340.dp else 560.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(visible = focus >= 0, enter = fadeIn(tween(180)), exit = fadeOut(tween(150))) {
                // The last atom stays while the card fades out.
                var atom by remember { mutableStateOf(focus) }
                if (focus >= 0) atom = focus
                molecule.atoms.getOrNull(atom)?.let { a ->
                    val pins = annotations.pins.filter { it.chainId == a.chainId && it.resSeq == a.resSeq && it.insCode == a.insCode }
                    FocusCard(
                        molecule = molecule,
                        atom = atom,
                        bonds = bonds,
                        showBonds = showBonds,
                        isPinned = pins.isNotEmpty(),
                        onToggleBonds = { showBonds = !showBonds },
                        onTogglePin = { if (pins.isEmpty()) viewModel.pin(a, "${a.residueLabel} site") else viewModel.unpin(pins.map { it.id }) },
                        onClose = { leaveFocus() }
                    )
                }
            }
            message?.let { shown ->
                LaunchedEffect(shown) {
                    if (!shown.isProblem) {
                        delay(5_000)
                        viewModel.dismissMessage()
                    }
                }
                Banner(shown, viewModel::dismissMessage)
            }
        }

        ToolsMenu(
            isOpen = isMenuOpen,
            onToggle = { isMenuOpen = !isMenuOpen },
            hasMarks = annotations.pins.isNotEmpty() || labelMode != LabelMode.NONE,
            isSpinning = autoSpin,
            sample = sample,
            onAnnotate = {
                isMenuOpen = false
                isAnnotating = true
            },
            onOpenFile = {
                isMenuOpen = false
                filePicker.launch(arrayOf("*/*"))
            },
            onFetch = {
                isMenuOpen = false
                isFetching = true
            },
            onSample = {
                isMenuOpen = false
                viewModel.loadSample(it)
            },
            onSpin = viewModel::toggleAutoSpin,
            onReset = {
                isMenuOpen = false
                leaveFocus(Camera())
            },
            modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(safe).padding(end = 14.dp, top = 6.dp, bottom = 6.dp)
        )

        loading?.let { LoadingCover(it, viewModel::cancelLoading) }
    }

    if (isAnnotating) {
        AnnotationSheet(
            molecule = molecule,
            annotations = annotations,
            labelMode = labelMode,
            onPin = viewModel::pin,
            onUnpin = viewModel::unpin,
            onLabelMode = viewModel::setLabelMode,
            onNotes = viewModel::setNotes,
            onClose = { isAnnotating = false }
        )
    }
    if (isFetching) {
        FetchDialog(
            onFetch = {
                isFetching = false
                viewModel.fetchPdb(it)
            },
            onClose = { isFetching = false }
        )
    }
}

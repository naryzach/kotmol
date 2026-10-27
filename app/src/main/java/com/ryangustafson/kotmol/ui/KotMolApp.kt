package com.ryangustafson.kotmol.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ryangustafson.kotmol.data.model.BackgroundTheme
import com.ryangustafson.kotmol.data.model.ColorScheme
import com.ryangustafson.kotmol.data.model.Representation
import com.ryangustafson.kotmol.data.sample.SampleMolecules
import com.ryangustafson.kotmol.ui.gl.MolecularSurfaceView
import com.ryangustafson.kotmol.ui.theme.Cyan400
import com.ryangustafson.kotmol.ui.theme.Cyan500
import com.ryangustafson.kotmol.ui.theme.Slate400
import com.ryangustafson.kotmol.ui.theme.Slate700
import com.ryangustafson.kotmol.ui.theme.Slate800
import com.ryangustafson.kotmol.ui.theme.Slate900
import com.ryangustafson.kotmol.ui.theme.Slate950
import com.ryangustafson.kotmol.ui.theme.Violet500
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KotMolApp(viewModel: KotMolViewModel) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val molecule by viewModel.molecule.collectAsState()
    val representation by viewModel.representation.collectAsState()
    val colorScheme by viewModel.colorScheme.collectAsState()
    val backgroundTheme by viewModel.backgroundTheme.collectAsState()
    val filterWaters by viewModel.filterWaters.collectAsState()
    val filterHydrogens by viewModel.filterHydrogens.collectAsState()
    val filterLigands by viewModel.filterLigands.collectAsState()
    val filterSideChains by viewModel.filterSideChains.collectAsState()
    val depthCueing by viewModel.depthCueing.collectAsState()
    val autoSpin by viewModel.autoSpin.collectAsState()
    val userNotes by viewModel.userNotes.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val currentSampleIdx by viewModel.currentSampleIndex.collectAsState()

    var surfaceViewRef by remember { mutableStateOf<MolecularSurfaceView?>(null) }
    var showTopActionMenu by remember { mutableStateOf(false) }
    var showFetchDialog by remember { mutableStateOf(false) }
    var showSampleMenu by remember { mutableStateOf(false) }
    var showAnnotationSheet by remember { mutableStateOf(false) }
    var pdbQueryInput by remember { mutableStateOf("") }
    var isBottomMenuExpanded by remember { mutableStateOf(true) }
    var isExtraSettingsExpanded by remember { mutableStateOf(false) }

    // System File Picker (SAF)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { selectedUri ->
            coroutineScope.launch {
                try {
                    val (content, fileName) = withContext(Dispatchers.IO) {
                        val text = context.contentResolver.openInputStream(selectedUri)?.bufferedReader()?.use { it.readText() }
                        val name = queryFileName(context, selectedUri)
                        Pair(text, name)
                    }
                    if (!content.isNullOrBlank()) {
                        viewModel.loadPdbContent(content, fileName)
                    } else {
                        viewModel.setStatusMessage("Selected file was empty")
                    }
                } catch (e: Exception) {
                    viewModel.setStatusMessage("Failed to read file: ${e.message}")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadSample(context, 0)
    }

    LaunchedEffect(
        molecule,
        representation,
        colorScheme,
        backgroundTheme,
        filterWaters,
        filterHydrogens,
        filterLigands,
        filterSideChains,
        depthCueing,
        autoSpin
    ) {
        surfaceViewRef?.let { view ->
            view.renderer.setMolecule(molecule)
            view.renderer.setRepresentation(representation)
            view.renderer.setColorScheme(colorScheme)
            view.renderer.backgroundTheme = backgroundTheme
            view.renderer.setFilterWaters(filterWaters)
            view.renderer.setFilterHydrogens(filterHydrogens)
            view.renderer.setFilterLigands(filterLigands)
            view.renderer.setFilterSideChains(filterSideChains)
            view.renderer.depthCueing = depthCueing
            view.isAutoSpinning = autoSpin
            view.requestRender()
        }
    }

    val canvasBg = when (backgroundTheme) {
        BackgroundTheme.DARK_SLATE -> Slate950
        BackgroundTheme.DEEP_BLACK -> Color.Black
        BackgroundTheme.NAVY -> Color(0xFF0A192F)
        BackgroundTheme.WHITE -> Color(0xFFF1F5F9)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
    ) {
        // --- 1. 3D OpenGL ES Surface View ---
        AndroidView(
            factory = { ctx ->
                MolecularSurfaceView(ctx).also { view ->
                    view.renderer.setMolecule(molecule)
                    view.renderer.setRepresentation(representation)
                    view.renderer.setColorScheme(colorScheme)
                    view.renderer.backgroundTheme = backgroundTheme
                    view.renderer.setFilterWaters(filterWaters)
                    view.renderer.setFilterHydrogens(filterHydrogens)
                    view.renderer.setFilterLigands(filterLigands)
                    view.renderer.setFilterSideChains(filterSideChains)
                    view.renderer.depthCueing = depthCueing
                    view.isAutoSpinning = autoSpin
                    view.onSingleTapListener = {
                        isBottomMenuExpanded = !isBottomMenuExpanded
                    }
                    surfaceViewRef = view
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // --- 2. Minimalist Space-Saving Top Bar ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Cluster: App Logo, Molecule Badge & Subtle Annotation Button
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Molecule Badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Slate900.copy(alpha = 0.88f))
                        .border(1.dp, Slate700, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "⬢",
                        color = Cyan400,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "KotMol",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Cyan500.copy(alpha = 0.2f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = molecule.id,
                            color = Cyan400,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Subtle Annotation Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Slate900.copy(alpha = 0.88f))
                        .border(1.dp, Slate700, RoundedCornerShape(12.dp))
                        .clickable { showAnnotationSheet = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notes,
                        contentDescription = "Annotations & Notes",
                        tint = Cyan400,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Annotate",
                        color = Slate400,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Right Cluster: Single Dropdown Action Button that unfolds all actions
            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Slate900.copy(alpha = 0.88f))
                        .border(1.dp, Slate700, RoundedCornerShape(12.dp))
                        .clickable { showTopActionMenu = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Actions",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Show Actions",
                        tint = Cyan400,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = showTopActionMenu,
                    onDismissRequest = { showTopActionMenu = false },
                    modifier = Modifier.background(Slate800)
                ) {
                    DropdownMenuItem(
                        text = { Text("Open Local PDB...", color = Color.White, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Cyan400, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showTopActionMenu = false
                            filePickerLauncher.launch(arrayOf("*/*", "chemical/*", "text/*", "application/octet-stream"))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Fetch from wwPDB / RCSB...", color = Color.White, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Cyan400, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showTopActionMenu = false
                            showFetchDialog = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Sample Structures...", color = Color.White, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.List, contentDescription = null, tint = Cyan400, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showTopActionMenu = false
                            showSampleMenu = true
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (autoSpin) "Stop Auto-Spin" else "Start Auto-Spin",
                                color = if (autoSpin) Cyan400 else Color.White,
                                fontSize = 13.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Default.RotateRight,
                                contentDescription = null,
                                tint = if (autoSpin) Cyan400 else Slate400,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            viewModel.toggleAutoSpin()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Reset Camera View", color = Color.White, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null, tint = Slate400, modifier = Modifier.size(18.dp)) },
                        onClick = {
                            showTopActionMenu = false
                            surfaceViewRef?.renderer?.resetCamera()
                            surfaceViewRef?.requestRender()
                        }
                    )
                }

                // Sample Submenu
                DropdownMenu(
                    expanded = showSampleMenu,
                    onDismissRequest = { showSampleMenu = false },
                    modifier = Modifier.background(Slate800)
                ) {
                    SampleMolecules.SAMPLES.forEachIndexed { idx, sample ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        text = sample.name,
                                        color = if (idx == currentSampleIdx) Cyan400 else Color.White,
                                        fontWeight = if (idx == currentSampleIdx) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = sample.description,
                                        color = Slate400,
                                        fontSize = 11.sp
                                    )
                                }
                            },
                            onClick = {
                                showSampleMenu = false
                                viewModel.loadSample(context, idx)
                            }
                        )
                    }
                }
            }
        }

        // --- 3. Collapsible Bottom HUD with Integrated Settings Dropdown ---
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // Expanded HUD Panel
            AnimatedVisibility(
                visible = isBottomMenuExpanded,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = Slate900.copy(alpha = 0.94f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Slate700)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(14.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        // Title row (clickable to collapse)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { isBottomMenuExpanded = false }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = molecule.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Tap to hide",
                                    color = Slate400,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Hide Menu",
                                    tint = Cyan400,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Molecule Summary Metrics Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MetricPill(label = "Atoms", value = "${molecule.totalAtoms}")
                            MetricPill(label = "Bonds", value = "${molecule.totalBonds}")
                            MetricPill(label = "Chains", value = "${molecule.totalChains}")
                            if (molecule.formula.isNotEmpty()) {
                                MetricPill(label = "Formula", value = molecule.formula)
                            }
                            if (molecule.molecularWeight > 0) {
                                MetricPill(label = "MW", value = "${molecule.molecularWeight.toInt()} Da")
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Representation Selector (Ribbon first!)
                        Text(
                            text = "REPRESENTATION",
                            color = Slate400,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Representation.entries.forEach { rep ->
                                FilterChip(
                                    selected = representation == rep,
                                    onClick = { viewModel.setRepresentation(rep) },
                                    label = { Text(rep.displayName, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Cyan500.copy(alpha = 0.25f),
                                        selectedLabelColor = Cyan400,
                                        containerColor = Slate800,
                                        labelColor = Slate400
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = representation == rep,
                                        borderColor = if (representation == rep) Cyan400 else Slate700
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Quick Toggles: Sidechains & Waters
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "COLOR & STRUCTURE",
                                color = Slate400,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                // Sidechains Toggle
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (!filterSideChains) Cyan500.copy(alpha = 0.2f) else Slate800)
                                        .border(1.dp, if (!filterSideChains) Cyan400 else Slate700, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    TextButton(
                                        onClick = { viewModel.toggleFilterSideChains() },
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                        modifier = Modifier.height(22.dp)
                                    ) {
                                        Text(
                                            text = if (!filterSideChains) "Sidechains ON" else "Sidechains OFF",
                                            fontSize = 10.sp,
                                            color = if (!filterSideChains) Cyan400 else Slate400
                                        )
                                    }
                                }

                                // Waters Toggle
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (filterWaters) Cyan500.copy(alpha = 0.2f) else Slate800)
                                        .border(1.dp, if (filterWaters) Cyan400 else Slate700, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    TextButton(
                                        onClick = { viewModel.toggleFilterWaters() },
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                        modifier = Modifier.height(22.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WaterDrop,
                                            contentDescription = "Filter Waters",
                                            tint = if (filterWaters) Cyan400 else Slate400,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = if (filterWaters) "Waters Hidden" else "Strip Waters",
                                            fontSize = 10.sp,
                                            color = if (filterWaters) Cyan400 else Slate400
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ColorScheme.entries.forEach { scheme ->
                                FilterChip(
                                    selected = colorScheme == scheme,
                                    onClick = { viewModel.setColorScheme(scheme) },
                                    label = { Text(scheme.displayName, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Violet500.copy(alpha = 0.25f),
                                        selectedLabelColor = Color(0xFFC084FC),
                                        containerColor = Slate800,
                                        labelColor = Slate400
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = colorScheme == scheme,
                                        borderColor = if (colorScheme == scheme) Color(0xFFC084FC) else Slate700
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Extra Settings Accordion / Dropdown inside Bottom Menu
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Slate800,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Slate700),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { isExtraSettingsExpanded = !isExtraSettingsExpanded }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Tune,
                                            contentDescription = null,
                                            tint = Cyan400,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "More Display & Curation Settings",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isExtraSettingsExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = Cyan400,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                AnimatedVisibility(visible = isExtraSettingsExpanded) {
                                    Column(modifier = Modifier.padding(top = 8.dp)) {
                                        SettingsSwitchRow(
                                            title = "Strip Hydrogens",
                                            subtitle = "Hide hydrogen atoms for cleaner backbone overview",
                                            checked = filterHydrogens,
                                            onCheckedChange = { viewModel.toggleFilterHydrogens() }
                                        )
                                        SettingsSwitchRow(
                                            title = "Strip Ligands / Heteroatoms",
                                            subtitle = "Hide non-polymer ligands, ions, and cofactors",
                                            checked = filterLigands,
                                            onCheckedChange = { viewModel.toggleFilterLigands() }
                                        )
                                        SettingsSwitchRow(
                                            title = "Depth Cueing (Distance Fog)",
                                            subtitle = "Atmospheric attenuation to enhance 3D depth perception",
                                            checked = depthCueing,
                                            onCheckedChange = { viewModel.toggleDepthCueing() }
                                        )

                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "BACKGROUND CANVAS THEME",
                                            color = Slate400,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            BackgroundTheme.entries.forEach { theme ->
                                                FilterChip(
                                                    selected = backgroundTheme == theme,
                                                    onClick = { viewModel.setBackgroundTheme(theme) },
                                                    label = { Text(theme.displayName, fontSize = 11.sp) },
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = Cyan500.copy(alpha = 0.25f),
                                                        selectedLabelColor = Cyan400,
                                                        containerColor = Slate900,
                                                        labelColor = Slate400
                                                    ),
                                                    border = FilterChipDefaults.filterChipBorder(
                                                        enabled = true,
                                                        selected = backgroundTheme == theme,
                                                        borderColor = if (backgroundTheme == theme) Cyan400 else Slate700
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compact Floating Pill when bottom menu is collapsed
            AnimatedVisibility(
                visible = !isBottomMenuExpanded,
                enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { it })
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { isBottomMenuExpanded = true },
                        shape = RoundedCornerShape(24.dp),
                        color = Slate900.copy(alpha = 0.90f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Cyan400.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "⬢ ${molecule.id}",
                                color = Cyan400,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "•", color = Slate700, fontSize = 11.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${molecule.totalAtoms} atoms",
                                color = Color.White,
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "•", color = Slate700, fontSize = 11.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = representation.displayName,
                                color = Slate400,
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Expand Menu",
                                tint = Cyan400,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // --- 4. Molecular Annotations Sheet ---
        if (showAnnotationSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            var currentNotesText by remember { mutableStateOf(userNotes) }

            ModalBottomSheet(
                onDismissRequest = {
                    viewModel.setUserNotes(currentNotesText)
                    showAnnotationSheet = false
                },
                sheetState = sheetState,
                containerColor = Slate900,
                dragHandle = null
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Notes,
                                contentDescription = null,
                                tint = Cyan400,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Annotations & Structural Insights",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        TextButton(
                            onClick = {
                                viewModel.setUserNotes(currentNotesText)
                                showAnnotationSheet = false
                            }
                        ) {
                            Text("Done", color = Cyan400, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Disulfide Bridges Detection
                    Text(
                        text = "DETECTED DISULFIDE BRIDGES (S-S)",
                        color = Slate400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (molecule.disulfideBonds.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            molecule.disulfideBonds.forEach { ds ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Slate800,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Slate700),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "CYS ${ds.cys1Seq} (SG) — CYS ${ds.cys2Seq} (SG)",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "${String.format("%.2f", ds.distance)} Å",
                                            color = Cyan400,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "No covalent disulfide bonds (1.8 - 2.5 Å) detected in this structure.",
                            color = Slate400,
                            fontSize = 12.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Secondary Structure Composition
                    Text(
                        text = "SECONDARY STRUCTURE COMPOSITION",
                        color = Slate400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Slate800,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Slate700),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(text = "α-Helices", color = Color(0xFFF43F5E), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(text = "${molecule.helixResidueCount} residues", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Slate800,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Slate700),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(text = "β-Sheets", color = Color(0xFFF59E0B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(text = "${molecule.sheetResidueCount} residues", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Slate800,
                            border = androidx.compose.foundation.BorderStroke(1.dp, Slate700),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(text = "Total Residues", color = Cyan400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(text = "${molecule.totalResidues}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // User Notes Field
                    Text(
                        text = "CUSTOM OBSERVATIONS & NOTES",
                        color = Slate400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = currentNotesText,
                        onValueChange = { currentNotesText = it },
                        placeholder = { Text("Record notes on active site, ligand binding, disulfide bridges...", color = Slate400, fontSize = 12.sp) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Cyan400,
                            unfocusedBorderColor = Slate700,
                            focusedContainerColor = Slate800,
                            unfocusedContainerColor = Slate800
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    )

                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }

        // --- 5. Loading Indicator ---
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Slate900,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Cyan400),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Cyan400)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = statusMessage ?: "Processing...",
                            color = Color.White,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }

        // --- 6. Status Toast Banner ---
        statusMessage?.let { msg ->
            if (!isLoading) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 58.dp, start = 16.dp, end = 16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Slate800,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Cyan400.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = msg,
                                color = Color.White,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(
                                onClick = { viewModel.dismissStatus() },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                modifier = Modifier.height(20.dp)
                            ) {
                                Text("OK", color = Cyan400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // --- 7. RCSB PDB Fetch Dialog ---
        if (showFetchDialog) {
            AlertDialog(
                onDismissRequest = { showFetchDialog = false },
                containerColor = Slate900,
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            tint = Cyan400,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Fetch from RCSB wwPDB", color = Color.White, fontSize = 16.sp)
                    }
                },
                text = {
                    Column {
                        Text(
                            text = "Enter any 4-character wwPDB / RCSB identifier (e.g. 1CRN, 1UBQ, 4HHB, 7KRR):",
                            color = Slate400,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = pdbQueryInput,
                            onValueChange = { if (it.length <= 4) pdbQueryInput = it.uppercase() },
                            placeholder = { Text("e.g. 1UBQ", color = Slate400) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Cyan400,
                                unfocusedBorderColor = Slate700
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val id = pdbQueryInput.trim().uppercase()
                            if (id.length == 4) {
                                showFetchDialog = false
                                viewModel.fetchPdb(id)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan500)
                    ) {
                        Text("Fetch & Render", color = Slate950, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showFetchDialog = false }) {
                        Text("Cancel", color = Slate400)
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = Slate400, fontSize = 10.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Cyan400,
                checkedTrackColor = Cyan500.copy(alpha = 0.35f),
                uncheckedThumbColor = Slate400,
                uncheckedTrackColor = Slate700
            )
        )
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Slate800)
            .border(1.dp, Slate700, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label: ",
            color = Slate400,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            color = Cyan400,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun queryFileName(context: Context, uri: Uri): String {
    var name = "Imported.pdb"
    try {
        if (uri.scheme == "content") {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        name = cursor.getString(idx)
                    }
                }
            }
        } else {
            uri.lastPathSegment?.let { name = it }
        }
    } catch (_: Exception) {}
    return name
}

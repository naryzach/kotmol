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
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Tune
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
    val depthCueing by viewModel.depthCueing.collectAsState()
    val autoSpin by viewModel.autoSpin.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val currentSampleIdx by viewModel.currentSampleIndex.collectAsState()

    var surfaceViewRef by remember { mutableStateOf<MolecularSurfaceView?>(null) }
    var showFetchDialog by remember { mutableStateOf(false) }
    var showSampleMenu by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var pdbQueryInput by remember { mutableStateOf("") }
    var isBottomMenuExpanded by remember { mutableStateOf(true) }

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

        // --- 2. Floating Top Bar ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App Logo & Molecule ID Badge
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
                    fontSize = 17.sp,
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

            // Quick Actions Cluster
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Slate900.copy(alpha = 0.88f))
                    .border(1.dp, Slate700, RoundedCornerShape(12.dp))
                    .padding(2.dp)
            ) {
                // Open Local File
                IconButton(
                    onClick = {
                        filePickerLauncher.launch(
                            arrayOf(
                                "*/*",
                                "chemical/*",
                                "text/*",
                                "application/octet-stream"
                            )
                        )
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = "Open PDB File",
                        tint = Cyan400,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Sample Molecules Dropdown
                Box {
                    IconButton(
                        onClick = { showSampleMenu = true },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.List,
                            contentDescription = "Sample Molecules",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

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
                                            fontWeight = if (idx == currentSampleIdx) FontWeight.Bold else FontWeight.Normal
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

                // RCSB Cloud Fetch
                IconButton(
                    onClick = { showFetchDialog = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = "Fetch RCSB PDB",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Auto-Spin Turntable Toggle
                IconButton(
                    onClick = { viewModel.toggleAutoSpin() },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.RotateRight,
                        contentDescription = "Auto Spin Turntable",
                        tint = if (autoSpin) Cyan400 else Slate400,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // OxideMol Visualization Options Sheet
                IconButton(
                    onClick = { showSettingsSheet = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "Visualization Options",
                        tint = Color(0xFFC084FC),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Reset Camera View
                IconButton(
                    onClick = {
                        surfaceViewRef?.renderer?.resetCamera()
                        surfaceViewRef?.requestRender()
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Reset Camera View",
                        tint = Slate400,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // --- 3. Collapsible Bottom HUD ---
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
                    color = Slate900.copy(alpha = 0.93f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Slate700)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp)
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
                                    text = "Tap canvas to hide",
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

                        // Representation Selector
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

                        // Color Scheme Selector
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "COLOR SCHEME",
                                color = Slate400,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )

                            // Quick Filter Waters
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

        // --- 4. OxideMol Visualization Options Modal Sheet ---
        if (showSettingsSheet) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showSettingsSheet = false },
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
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = Cyan400,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "OxideMol Visualization Options",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                        TextButton(onClick = { showSettingsSheet = false }) {
                            Text("Done", color = Cyan400, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Curation & Filters Section
                    Text(
                        text = "STRUCTURE CURATION & FILTERS",
                        color = Slate400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Slate800,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Slate700),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            SettingsSwitchRow(
                                title = "Strip Water Molecules",
                                subtitle = "Hide solvent HOH and crystallization waters",
                                checked = filterWaters,
                                onCheckedChange = { viewModel.toggleFilterWaters() }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            SettingsSwitchRow(
                                title = "Strip Hydrogens",
                                subtitle = "Hide hydrogen atoms for cleaner structural overview",
                                checked = filterHydrogens,
                                onCheckedChange = { viewModel.toggleFilterHydrogens() }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            SettingsSwitchRow(
                                title = "Strip Ligands / Heteroatoms",
                                subtitle = "Hide non-polymer ligands and ions",
                                checked = filterLigands,
                                onCheckedChange = { viewModel.toggleFilterLigands() }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Visual Effects & Animation
                    Text(
                        text = "RENDER & ENVIRONMENT",
                        color = Slate400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Slate800,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Slate700),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                            SettingsSwitchRow(
                                title = "Depth Cueing (Distance Fog)",
                                subtitle = "Simulate 3D atmospheric depth attenuation",
                                checked = depthCueing,
                                onCheckedChange = { viewModel.toggleDepthCueing() }
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            SettingsSwitchRow(
                                title = "Auto-Spin Turntable",
                                subtitle = "Smooth 60 FPS continuous Y-axis rotation",
                                checked = autoSpin,
                                onCheckedChange = { viewModel.toggleAutoSpin() }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Background Canvas Theme
                    Text(
                        text = "BACKGROUND CANVAS THEME",
                        color = Slate400,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BackgroundTheme.entries.forEach { theme ->
                            FilterChip(
                                selected = backgroundTheme == theme,
                                onClick = { viewModel.setBackgroundTheme(theme) },
                                label = { Text(theme.displayName, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Cyan500.copy(alpha = 0.25f),
                                    selectedLabelColor = Cyan400,
                                    containerColor = Slate800,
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

                    Spacer(modifier = Modifier.height(24.dp))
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
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = Slate400, fontSize = 11.sp)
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

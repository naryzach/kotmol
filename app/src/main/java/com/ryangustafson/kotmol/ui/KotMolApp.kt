package com.ryangustafson.kotmol.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

@Composable
fun KotMolApp(viewModel: KotMolViewModel) {
    val context = LocalContext.current
    val molecule by viewModel.molecule.collectAsState()
    val representation by viewModel.representation.collectAsState()
    val colorScheme by viewModel.colorScheme.collectAsState()
    val filterWaters by viewModel.filterWaters.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val currentSampleIdx by viewModel.currentSampleIndex.collectAsState()

    var surfaceViewRef by remember { mutableStateOf<MolecularSurfaceView?>(null) }
    var showFetchDialog by remember { mutableStateOf(false) }
    var showSampleMenu by remember { mutableStateOf(false) }
    var pdbQueryInput by remember { mutableStateOf("") }
    var isBottomMenuExpanded by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        viewModel.loadSample(context, 0)
    }

    LaunchedEffect(molecule, representation, colorScheme, filterWaters) {
        surfaceViewRef?.let { view ->
            view.renderer.setMolecule(molecule)
            view.renderer.setRepresentation(representation)
            view.renderer.setColorScheme(colorScheme)
            view.renderer.setFilterWaters(filterWaters)
            view.requestRender()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate950)
    ) {
        // --- 1. 3D OpenGL ES Surface View ---
        AndroidView(
            factory = { ctx ->
                MolecularSurfaceView(ctx).also { view ->
                    view.renderer.setMolecule(molecule)
                    view.renderer.setRepresentation(representation)
                    view.renderer.setColorScheme(colorScheme)
                    view.renderer.setFilterWaters(filterWaters)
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App Logo & Molecule ID Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Slate900.copy(alpha = 0.85f))
                    .border(1.dp, Slate700, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "⬢",
                    color = Cyan400,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "KotMol",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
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

            // Quick Actions
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Slate900.copy(alpha = 0.85f))
                    .border(1.dp, Slate700, RoundedCornerShape(12.dp))
                    .padding(4.dp)
            ) {
                // Sample Picker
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

                // RCSB Fetch
                IconButton(
                    onClick = { showFetchDialog = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = "Fetch RCSB PDB",
                        tint = Cyan400,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Reset Camera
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
                        tint = Color.White,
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
                .padding(12.dp)
        ) {
            AnimatedVisibility(
                visible = isBottomMenuExpanded,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = Slate900.copy(alpha = 0.92f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Slate700)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp)
                    ) {
                        // Title row is clickable to collapse
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { isBottomMenuExpanded = false }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = molecule.title,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = "Hide Bottom Menu",
                                tint = Cyan400,
                                modifier = Modifier
                                    .padding(start = 8.dp)
                                    .size(26.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Metrics Chips Row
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
                                    label = { Text(rep.displayName, fontSize = 12.sp) },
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

                        // Color Palette Selector & Water Stripper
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

                            // Water Filter Toggle
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (filterWaters) Cyan500.copy(alpha = 0.2f) else Slate800)
                                    .border(1.dp, if (filterWaters) Cyan400 else Slate700, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                TextButton(
                                    onClick = { viewModel.toggleFilterWaters() },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                    modifier = Modifier.height(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WaterDrop,
                                        contentDescription = "Strip Waters",
                                        tint = if (filterWaters) Cyan400 else Slate400,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (filterWaters) "Waters Hidden" else "Strip Waters",
                                        fontSize = 11.sp,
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
                                    label = { Text(scheme.displayName, fontSize = 12.sp) },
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
                        color = Slate900.copy(alpha = 0.88f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Cyan400.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "⬢ ${molecule.id}",
                                color = Cyan400,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "•",
                                color = Slate400,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${molecule.totalAtoms} atoms",
                                color = Color.White,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "•",
                                color = Slate400,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = representation.displayName,
                                color = Slate400,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Expand Menu",
                                tint = Cyan400,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // --- 4. Loading Spinner Indicator ---
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f)),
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

        // --- 5. Status Banner ---
        statusMessage?.let { msg ->
            if (!isLoading) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 64.dp, start = 16.dp, end = 16.dp)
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

        // --- 6. RCSB PDB Fetch Dialog ---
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

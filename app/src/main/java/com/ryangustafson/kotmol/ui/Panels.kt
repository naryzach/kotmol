package com.ryangustafson.kotmol.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ryangustafson.kotmol.data.model.BackgroundTheme
import com.ryangustafson.kotmol.data.model.ColorScheme
import com.ryangustafson.kotmol.data.model.Contact
import com.ryangustafson.kotmol.data.model.Look
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.model.Representation
import com.ryangustafson.kotmol.data.network.RcsbClient
import com.ryangustafson.kotmol.data.sample.SampleMolecules
import com.ryangustafson.kotmol.ui.theme.Cyan400
import com.ryangustafson.kotmol.ui.theme.Cyan500
import com.ryangustafson.kotmol.ui.theme.Rose500
import com.ryangustafson.kotmol.ui.theme.Slate300
import com.ryangustafson.kotmol.ui.theme.Slate400
import com.ryangustafson.kotmol.ui.theme.Slate600
import com.ryangustafson.kotmol.ui.theme.Slate700
import com.ryangustafson.kotmol.ui.theme.Slate800
import com.ryangustafson.kotmol.ui.theme.Slate900
import com.ryangustafson.kotmol.ui.theme.Slate950
import com.ryangustafson.kotmol.ui.theme.Violet400
import com.ryangustafson.kotmol.ui.theme.Violet500
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.withTimeoutOrNull

/** A heading in capitals. */
@Composable
fun Heading(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = Slate400, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
}

@Composable
fun Choice(text: String, isSelected: Boolean, onClick: () -> Unit, color: Color = Cyan400, fill: Color = Cyan500, background: Color = Slate800) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = { Text(text, fontSize = 12.sp, maxLines = 1) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = fill.copy(alpha = 0.25f),
            selectedLabelColor = color,
            containerColor = background,
            labelColor = Slate300
        ),
        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = isSelected, borderColor = Slate700, selectedBorderColor = color, selectedBorderWidth = 1.dp)
    )
}

/** Things next to each other that can be pushed sideways when there is no room for all. */
@Composable
fun Sideways(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** The name of the app and of the structure. */
@Composable
fun Badge(molecule: Molecule, modifier: Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Slate900.copy(alpha = 0.88f))
            .border(1.dp, Slate700, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text("⬢", color = Cyan400, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("KotMol", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
        if (molecule.id.isNotEmpty()) {
            Text(
                molecule.id,
                color = Cyan400,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Cyan500.copy(alpha = 0.2f)).padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun ToolsMenu(
    isOpen: Boolean,
    onToggle: () -> Unit,
    hasMarks: Boolean,
    isSpinning: Boolean,
    sample: Int,
    onAnnotate: () -> Unit,
    onOpenFile: () -> Unit,
    onFetch: () -> Unit,
    onSample: (Int) -> Unit,
    onSpin: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier
) {
    var isChoosing by remember { mutableStateOf(false) }

    @Composable
    fun Tool(icon: ImageVector, text: String, isOn: Boolean = false, onClick: () -> Unit) {
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 46.dp).padding(horizontal = 12.dp).width(168.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = if (isOn) Cyan400 else Slate300, modifier = Modifier.size(20.dp))
            Text(text, color = if (isOn) Cyan400 else Color.White, fontSize = 14.sp)
        }
    }

    Column(
        horizontalAlignment = Alignment.End,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Slate900.copy(alpha = 0.94f))
            .border(1.dp, if (hasMarks) Cyan400 else Slate700, RoundedCornerShape(14.dp))
            .padding(2.dp)
    ) {
        IconButton(onClick = onToggle, modifier = Modifier.size(44.dp)) {
            Icon(
                if (isOpen) Icons.Default.Close else Icons.Default.MoreVert,
                contentDescription = if (isOpen) "Close tools" else "Tools",
                tint = Cyan400,
                modifier = Modifier.size(22.dp)
            )
        }
        AnimatedVisibility(
            visible = isOpen,
            enter = fadeIn(tween(150)) + expandVertically(tween(200)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(180))
        ) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Tool(Icons.Default.CloudDownload, "Fetch from PDB", onClick = onFetch)
                Tool(Icons.Default.FolderOpen, "Open file", onClick = onOpenFile)
                Box {
                    Tool(Icons.AutoMirrored.Filled.List, "Samples") { isChoosing = true }
                    DropdownMenu(expanded = isChoosing, onDismissRequest = { isChoosing = false }, containerColor = Slate800) {
                        SampleMolecules.SAMPLES.forEachIndexed { index, entry ->
                            DropdownMenuItem(
                                text = {
                                    Column(Modifier.padding(vertical = 6.dp)) {
                                        Text(
                                            entry.name,
                                            color = if (index == sample) Cyan400 else Color.White,
                                            fontWeight = if (index == sample) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 14.sp
                                        )
                                        Text(entry.description, color = Slate400, fontSize = 12.sp)
                                    }
                                },
                                onClick = {
                                    isChoosing = false
                                    onSample(index)
                                }
                            )
                        }
                    }
                }
                Tool(Icons.Default.Edit, "Labels & notes", isOn = hasMarks, onClick = onAnnotate)
                Tool(Icons.AutoMirrored.Filled.RotateRight, if (isSpinning) "Stop spinning" else "Spin", isOn = isSpinning, onClick = onSpin)
                Tool(Icons.Default.Refresh, "Reset view", onClick = onReset)
            }
        }
    }
}

/** What is known about the atom that was tapped. */
@Composable
fun FocusCard(
    molecule: Molecule,
    atom: Int,
    bonds: List<Contact>,
    showBonds: Boolean,
    isPinned: Boolean,
    onToggleBonds: () -> Unit,
    onTogglePin: () -> Unit,
    onClose: () -> Unit
) {
    val a = molecule.atoms[atom]
    Surface(shape = RoundedCornerShape(14.dp), color = Slate900.copy(alpha = 0.95f), border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.85f))) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${a.residueLabel} · Chain ${a.chainId}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onTogglePin) {
                    Text(if (isPinned) "Unpin" else "+ Pin", color = Cyan400, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                }
                IconButton(onClick = onClose, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Leave this atom", tint = Slate400, modifier = Modifier.size(20.dp))
                }
            }
            Text("${a.element.name}, atom ${a.name}" + if (a.serial > 0) " (#${a.serial})" else "", color = Cyan400, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
            Spacer(Modifier.height(4.dp))
            if (bonds.isEmpty()) {
                Text("No hydrogen bonds within 3.6 Å", color = Slate400, fontSize = 12.sp)
            } else {
                Sideways(Modifier.padding(end = 8.dp)) {
                    Choice(if (bonds.size == 1) "1 H-bond" else "${bonds.size} H-bonds", showBonds, onToggleBonds)
                    bonds.forEach { bond ->
                        val other = molecule.atoms[bond.atom2Index]
                        Text(
                            "${molecule.atoms[bond.atom1Index].name}⋯${other.residueLabel} (${other.name}) ${distance(bond.distance)}",
                            color = Slate300,
                            fontSize = 12.sp,
                            maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Slate800).padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun Banner(message: Message, onDismiss: () -> Unit) {
    Surface(shape = RoundedCornerShape(10.dp), color = Slate800, border = BorderStroke(1.dp, if (message.isProblem) Rose500 else Cyan400.copy(alpha = 0.6f))) {
        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message.text, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
            TextButton(onClick = onDismiss) { Text("OK", color = Cyan400, fontWeight = FontWeight.Bold) }
        }
    }
}

/** Covers the screen while something is loaded, unless that is done right away. */
@Composable
fun LoadingCover(text: String, onCancel: () -> Unit) {
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300)
        isSlow = true
    }
    if (!isSlow) return
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).pointerInput(Unit) { detectTapGestures { } }, contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(16.dp), color = Slate900, border = BorderStroke(1.dp, Cyan400), modifier = Modifier.padding(24.dp)) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Cyan400)
                Spacer(Modifier.height(16.dp))
                Text(text, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                TextButton(onClick = onCancel) { Text("Cancel", color = Cyan400) }
            }
        }
    }
}

/** What is left of the panel when it is closed. */
@Composable
fun ClosedPanel(molecule: Molecule, look: Look, onOpen: () -> Unit) {
    Surface(onClick = onOpen, shape = RoundedCornerShape(24.dp), color = Slate900.copy(alpha = 0.9f), border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.6f))) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "%,d atoms · ${look.representation.displayName}".format(molecule.totalAtoms),
                color = Color.White,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Show display settings", tint = Cyan400, modifier = Modifier.size(20.dp))
        }
    }
}

/** How the structure is drawn. */
@Composable
fun DisplayPanel(molecule: Molecule, look: Look, change: (Look.() -> Look) -> Unit, onClose: () -> Unit) {
    var isMoreOpen by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(isMoreOpen) {
        // What was opened is at the end. Without this it could be out of sight.
        if (isMoreOpen) withTimeoutOrNull(600) { snapshotFlow { scroll.maxValue }.filter { it < Int.MAX_VALUE }.collect { scroll.scrollTo(it) } }
    }
    Surface(shape = RoundedCornerShape(18.dp), color = Slate900.copy(alpha = 0.94f), border = BorderStroke(1.dp, Slate700), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.verticalScroll(scroll).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClickLabel = "Hide display settings", onClick = onClose).heightIn(min = 40.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    molecule.title,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = Cyan400, modifier = Modifier.size(24.dp))
            }
            Sideways {
                Metric("Atoms", "%,d".format(molecule.totalAtoms))
                Metric("Bonds", "%,d".format(molecule.totalBonds))
                Metric("Chains", "${molecule.totalChains}")
                if (molecule.modelCount > 1) Metric("Model", "1 of ${molecule.modelCount}")
                if (molecule.formula.isNotEmpty()) Metric("Formula", molecule.formula)
                if (molecule.molecularWeight > 0) Metric("MW", "%,.0f Da".format(molecule.molecularWeight))
            }

            Spacer(Modifier.height(10.dp))
            Heading("REPRESENTATION")
            Sideways {
                Representation.entries.forEach { Choice(it.displayName, look.representation == it, { change { copy(representation = it) } }) }
            }
            Heading("COLOR")
            Sideways {
                ColorScheme.entries.forEach { Choice(it.displayName, look.colorScheme == it, { change { copy(colorScheme = it) } }, color = Violet400, fill = Violet500) }
            }
            Heading("SHOW")
            Sideways {
                Choice("Side chains", !look.hideSideChains, { change { copy(hideSideChains = !hideSideChains) } })
                Choice("Water", !look.hideWaters, { change { copy(hideWaters = !hideWaters) } })
                Choice("Ligands & ions", !look.hideLigands, { change { copy(hideLigands = !hideLigands) } })
                Choice("Hydrogens", !look.hideHydrogens, { change { copy(hideHydrogens = !hideHydrogens) } })
            }

            Spacer(Modifier.height(4.dp))
            Surface(shape = RoundedCornerShape(10.dp), color = Slate800, border = BorderStroke(1.dp, Slate700), modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        Modifier.fillMaxWidth().clickable { isMoreOpen = !isMoreOpen }.heightIn(min = 44.dp).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = Cyan400, modifier = Modifier.size(18.dp))
                        Text("More settings", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 8.dp))
                        Icon(
                            if (isMoreOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = if (isMoreOpen) "Close" else "Open",
                            tint = Cyan400,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    AnimatedVisibility(visible = isMoreOpen) {
                        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 6.dp)) {
                            SwitchRow("Highlight disulfide bridges", "Bonds between two sulfur atoms in gold", look.highlightDisulfides) { change { copy(highlightDisulfides = it) } }
                            SwitchRow("Depth fog", "What is farther away fades into the background", look.depthCueing) { change { copy(depthCueing = it) } }
                            Spacer(Modifier.height(8.dp))
                            Heading("BACKGROUND")
                            Sideways {
                                BackgroundTheme.entries.forEach { Choice(it.displayName, look.background == it, { change { copy(background = it) } }, background = Slate900) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, isOn: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(isOn, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(detail, color = Slate400, fontSize = 12.sp)
        }
        Switch(
            checked = isOn,
            onCheckedChange = null,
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
private fun Metric(label: String, value: String) {
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(Slate800).border(1.dp, Slate700, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, color = Slate400, fontSize = 12.sp, maxLines = 1)
        Text(value, color = Cyan400, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun FetchDialog(onFetch: (String) -> Unit, onClose: () -> Unit) {
    var id by rememberSaveable { mutableStateOf("") }
    val field = remember { FocusRequester() }
    fun fetch() {
        if (RcsbClient.isId(id)) onFetch(id)
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Slate900,
        titleContentColor = Color.White,
        textContentColor = Slate300,
        // A fixed width: otherwise the dialog and the text field in it wait for each other's size.
        modifier = Modifier.width(320.dp),
        title = { Text("Fetch from the PDB", fontSize = 18.sp) },
        text = {
            Column {
                Text("Enter the ID of a structure in the Protein Data Bank, such as 1CRN, 1UBQ or 4HHB.", fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = id,
                    onValueChange = { text -> id = text.filter { it in '0'..'9' || it in 'a'..'z' || it in 'A'..'Z' }.take(4).uppercase() },
                    label = { Text("PDB ID") },
                    singleLine = true,
                    isError = id.length == 4 && !RcsbClient.isId(id),
                    supportingText = { Text("A digit and three letters or digits") },
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, KeyboardType.Ascii, ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { fetch() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(field)
                )
                LaunchedEffect(Unit) { field.requestFocus() } // here, because the dialog is made later than what is around it
            }
        },
        confirmButton = { Button(onClick = ::fetch, enabled = RcsbClient.isId(id)) { Text("Fetch", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}

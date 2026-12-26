package com.ryangustafson.kotmol.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ryangustafson.kotmol.data.model.Annotations
import com.ryangustafson.kotmol.data.model.Atom
import com.ryangustafson.kotmol.data.model.LabelMode
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.ui.theme.Amber500
import com.ryangustafson.kotmol.ui.theme.Cyan400
import com.ryangustafson.kotmol.ui.theme.Rose400
import com.ryangustafson.kotmol.ui.theme.Slate300
import com.ryangustafson.kotmol.ui.theme.Slate400
import com.ryangustafson.kotmol.ui.theme.Slate600
import com.ryangustafson.kotmol.ui.theme.Slate700
import com.ryangustafson.kotmol.ui.theme.Slate800
import com.ryangustafson.kotmol.ui.theme.Slate900

private val PIN_COLORS = listOf(0xFF38BDF8 to "Cyan", 0xFFFBBF24 to "Gold", 0xFF34D399 to "Green", 0xFFFB7185 to "Rose")

/** Labels, pins and notes, and what was found in the structure. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnotationSheet(
    molecule: Molecule,
    annotations: Annotations,
    labelMode: LabelMode,
    onPin: (Atom, String, Long) -> Unit,
    onUnpin: (Collection<String>) -> Unit,
    onLabelMode: (LabelMode) -> Unit,
    onNotes: (String) -> Unit,
    onClose: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Slate900,
        dragHandle = null
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Labels & notes", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("Done", color = Cyan400, fontWeight = FontWeight.Bold) }
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Heading("NOTES ON ${molecule.id}")
            var notes by rememberSaveable(molecule.id) { mutableStateOf(annotations.notes) }
            OutlinedTextField(
                value = notes,
                onValueChange = {
                    notes = it
                    onNotes(it) // saved at once, not only when the sheet is closed
                },
                placeholder = { Text("Active site, ligand binding, disulfide bridges…", color = Slate400, fontSize = 14.sp) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = fieldColors(),
                minLines = 2,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )

            Section("LABELS IN THE STRUCTURE")
            Sideways { LabelMode.entries.forEach { Choice(it.displayName, labelMode == it, { onLabelMode(it) }) } }

            Section("ADD A PIN")
            NewPin(molecule, onPin)

            if (annotations.pins.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Heading("PINS (${annotations.pins.size})", Modifier.weight(1f))
                    TextButton(onClick = { onUnpin(annotations.pins.map { it.id }) }) { Text("Remove all", color = Rose400, fontSize = 13.sp) }
                }
                annotations.pins.forEach { pin ->
                    Panel(Color(pin.colorHex).copy(alpha = 0.5f)) {
                        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                Text(pin.text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text("${pin.residueLabel} · Chain ${pin.chainId}", color = Color(pin.colorHex), fontSize = 12.sp)
                            }
                            IconButton(onClick = { onUnpin(listOf(pin.id)) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove the pin ${pin.text}", tint = Slate400, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            Section("DISULFIDE BRIDGES (S-S)")
            if (molecule.disulfideBonds.isEmpty()) Text("There are none in this structure.", color = Slate400, fontSize = 13.sp)
            molecule.disulfideBonds.forEach { bond ->
                fun name(atom: Atom) = atom.residueLabel + if (molecule.totalChains > 1) " ${atom.chainId}" else ""
                Finding("${name(molecule.atoms[bond.atom1Index])} – ${name(molecule.atoms[bond.atom2Index])}", distance(bond.distance), Amber500)
            }

            Section("POLAR CONTACTS")
            Finding("Pairs of N, O or S, 2.4 to 3.3 Å apart", "%,d".format(molecule.polarContactCount), Cyan400)

            Section("SECONDARY STRUCTURE")
            if (molecule.totalResidues == 0) {
                Text("This structure has no chains.", color = Slate400, fontSize = 13.sp)
            } else {
                Finding("Residues in helices", "%,d".format(molecule.helixResidueCount), Rose400)
                Finding("Residues in strands", "%,d".format(molecule.sheetResidueCount), Amber500)
                Finding("Residues in chains", "%,d".format(molecule.totalResidues), Cyan400)
            }
        }
    }
}

@Composable
private fun Section(text: String) = Heading(text, Modifier.padding(top = 12.dp))

@Composable
private fun Panel(border: Color = Slate700, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(10.dp), color = Slate800, border = BorderStroke(1.dp, border), modifier = Modifier.fillMaxWidth()) { Column(content = content) }
}

@Composable
private fun Finding(text: String, value: String, color: Color) = Panel {
    Row(Modifier.heightIn(min = 40.dp).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NewPin(molecule: Molecule, onPin: (Atom, String, Long) -> Unit) {
    val first = molecule.atoms.firstOrNull() ?: return
    var chain by rememberSaveable(molecule.id) { mutableStateOf(first.chainId) }
    var number by rememberSaveable(molecule.id) { mutableStateOf("${first.resSeq}") }
    var text by rememberSaveable(molecule.id) { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(PIN_COLORS[0].first) }
    val atom = number.toIntOrNull()?.let { molecule.atomOf(chain, it) }

    Panel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (molecule.totalChains > 1) Sideways { molecule.chains.forEach { Choice("Chain ${it.id}", chain == it.id, { chain = it.id }, background = Slate900) } }
            OutlinedTextField(
                value = number,
                onValueChange = { new -> number = new.filterIndexed { i, c -> c in '0'..'9' || c == '-' && i == 0 }.take(6) },
                label = { Text("Residue number") },
                supportingText = { Text(atom?.residueLabel ?: "There is no such residue in chain $chain", color = if (atom == null) Rose400 else Cyan400) },
                isError = atom == null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(60) },
                label = { Text("Label, such as Active site") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = fieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f)) {
                    PIN_COLORS.forEach { (value, name) ->
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .selectable(color == value, role = Role.RadioButton) { color = value }
                                .semantics { contentDescription = name },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(Color(value)).border(3.dp, if (color == value) Color.White else Color.Transparent, CircleShape))
                        }
                    }
                }
                Button(
                    onClick = {
                        if (atom != null) onPin(atom, text, color)
                        text = ""
                    },
                    enabled = atom != null && text.isNotBlank()
                ) { Text("Add pin", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    errorTextColor = Color.White,
    focusedBorderColor = Cyan400,
    unfocusedBorderColor = Slate600,
    focusedLabelColor = Cyan400,
    unfocusedLabelColor = Slate300,
    focusedContainerColor = Slate900,
    unfocusedContainerColor = Slate900,
    errorContainerColor = Slate900
)

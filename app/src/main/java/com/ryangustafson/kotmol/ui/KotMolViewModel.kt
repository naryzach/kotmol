package com.ryangustafson.kotmol.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ryangustafson.kotmol.data.model.Annotations
import com.ryangustafson.kotmol.data.model.Atom
import com.ryangustafson.kotmol.data.model.CustomAnnotation
import com.ryangustafson.kotmol.data.model.LabelMode
import com.ryangustafson.kotmol.data.model.Look
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.network.RcsbClient
import com.ryangustafson.kotmol.data.parser.PdbParser
import com.ryangustafson.kotmol.data.parser.UnreadableStructure
import com.ryangustafson.kotmol.data.sample.SampleMolecules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** A line that tells the user something. Problems stay until they are dismissed. */
data class Message(val text: String, val isProblem: Boolean = false)

class KotMolViewModel(private val app: Application, private val fetch: suspend (String) -> Molecule) : AndroidViewModel(app) {

    constructor(app: Application) : this(app, RcsbClient()::fetch)

    private val _molecule = MutableStateFlow(Molecule.EMPTY)
    val molecule: StateFlow<Molecule> = _molecule.asStateFlow()

    private val _look = MutableStateFlow(Look())
    val look: StateFlow<Look> = _look.asStateFlow()

    private val _labelMode = MutableStateFlow(LabelMode.NONE)
    val labelMode: StateFlow<LabelMode> = _labelMode.asStateFlow()

    private val _autoSpin = MutableStateFlow(false)
    val autoSpin: StateFlow<Boolean> = _autoSpin.asStateFlow()

    /** Notes and pins of the structure that is shown. They are kept for the next time it is opened. */
    private val _annotations = MutableStateFlow(Annotations())
    val annotations: StateFlow<Annotations> = _annotations.asStateFlow()

    /** What is being loaded, or null. */
    private val _loading = MutableStateFlow<String?>(null)
    val loading: StateFlow<String?> = _loading.asStateFlow()

    private val _message = MutableStateFlow<Message?>(null)
    val message: StateFlow<Message?> = _message.asStateFlow()

    /** The sample that is shown, or -1. */
    private val _sample = MutableStateFlow(-1)
    val sample: StateFlow<Int> = _sample.asStateFlow()

    private val store = app.getSharedPreferences("annotations", Context.MODE_PRIVATE)
    private var job: Job? = null
    private var turn = 0

    init {
        loadSample(0)
    }

    fun loadSample(index: Int) {
        val sample = SampleMolecules.SAMPLES.getOrNull(index) ?: return
        load("Loading ${sample.name}…", index, { null }) { read(sample.id) { app.assets.open(sample.assetFileName) } }
    }

    fun fetchPdb(id: String) = load("Fetching $id from the Protein Data Bank…", describe = { "Fetched $id: ${counts(it)}" }) { fetch(id) }

    fun open(uri: Uri) = load("Reading the file…", describe = { "Opened ${it.id}: ${counts(it)}" }) {
        val name = runInterruptible(Dispatchers.IO) { nameOf(uri) }
        read(name.removeSuffix(".gz").substringBeforeLast('.').uppercase().ifBlank { "CUSTOM" }) {
            app.contentResolver.openInputStream(uri) ?: throw IOException()
        }
    }

    fun cancelLoading() {
        turn++
        job?.cancel()
        _loading.value = null
    }

    /** Only the structure that was asked for last is shown, whichever is finished first. */
    private fun load(what: String, sample: Int = -1, describe: (Molecule) -> String?, get: suspend () -> Molecule) {
        cancelLoading()
        val mine = turn
        _loading.value = what
        _message.value = null
        job = viewModelScope.launch {
            val problem = try {
                val molecule = get()
                if (mine != turn) return@launch
                _annotations.value = Annotations.decode(store.getString(molecule.id, null).orEmpty())
                _molecule.value = molecule
                _sample.value = sample
                _message.value = describe(molecule)?.let { Message(it) }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnreadableStructure) {
                e.message
            } catch (e: OutOfMemoryError) {
                "This structure is too large for this device."
            } catch (e: Exception) {
                "The file could not be read."
            }
            if (mine != turn) return@launch
            _loading.value = null
            if (problem != null) _message.value = Message(problem, isProblem = true)
        }
    }

    private fun counts(m: Molecule) = "%,d atoms, %,d bonds".format(m.totalAtoms, m.totalBonds) +
        if (m.modelCount > 1) ". The file has ${m.modelCount} models, the first one is shown." else ""

    private suspend fun read(id: String, open: () -> InputStream): Molecule = runInterruptible(Dispatchers.IO) {
        open().buffered().use { stream ->
            stream.mark(2)
            val isZipped = stream.read() == 0x1F && stream.read() == 0x8B
            stream.reset()
            (if (isZipped) GZIPInputStream(stream) else stream).bufferedReader().useLines { PdbParser.parse(it, id) }
        }
    }

    private fun nameOf(uri: Uri): String {
        val name = runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        return name ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()
    }

    fun change(change: Look.() -> Look) = _look.update(change)

    fun setLabelMode(mode: LabelMode) {
        _labelMode.value = mode
    }

    fun toggleAutoSpin() = _autoSpin.update { !it }

    fun setNotes(notes: String) = annotate { copy(notes = notes) }

    fun pin(atom: Atom, text: String, color: Long = 0xFF38BDF8) {
        if (text.isBlank()) return
        val pin = CustomAnnotation(
            chainId = atom.chainId, resSeq = atom.resSeq, insCode = atom.insCode, resName = atom.resName, text = text.trim(), colorHex = color
        )
        annotate { copy(pins = pins + pin) }
    }

    fun unpin(ids: Collection<String>) = annotate { copy(pins = pins.filter { it.id !in ids }) }

    private fun annotate(change: Annotations.() -> Annotations) {
        val changed = _annotations.value.change()
        _annotations.value = changed
        val id = _molecule.value.id
        store.edit().apply { if (changed.isEmpty) remove(id) else putString(id, changed.encode()) }.apply()
    }

    fun report(problem: String) {
        _message.value = Message(problem, isProblem = true)
    }

    fun dismissMessage() {
        _message.value = null
    }
}

package com.ryangustafson.kotmol.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ryangustafson.kotmol.data.model.BackgroundTheme
import com.ryangustafson.kotmol.data.model.ColorScheme
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.model.Representation
import com.ryangustafson.kotmol.data.network.RcsbClient
import com.ryangustafson.kotmol.data.parser.PdbParser
import com.ryangustafson.kotmol.data.sample.SampleMolecules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class KotMolViewModel : ViewModel() {

    private val rcsbClient = RcsbClient()

    private val _molecule = MutableStateFlow(Molecule.EMPTY)
    val molecule: StateFlow<Molecule> = _molecule.asStateFlow()

    private val _representation = MutableStateFlow(Representation.BALL_AND_STICK)
    val representation: StateFlow<Representation> = _representation.asStateFlow()

    private val _colorScheme = MutableStateFlow(ColorScheme.CPK)
    val colorScheme: StateFlow<ColorScheme> = _colorScheme.asStateFlow()

    private val _backgroundTheme = MutableStateFlow(BackgroundTheme.DARK_SLATE)
    val backgroundTheme: StateFlow<BackgroundTheme> = _backgroundTheme.asStateFlow()

    private val _filterWaters = MutableStateFlow(false)
    val filterWaters: StateFlow<Boolean> = _filterWaters.asStateFlow()

    private val _filterHydrogens = MutableStateFlow(false)
    val filterHydrogens: StateFlow<Boolean> = _filterHydrogens.asStateFlow()

    private val _filterLigands = MutableStateFlow(false)
    val filterLigands: StateFlow<Boolean> = _filterLigands.asStateFlow()

    private val _filterSideChains = MutableStateFlow(false)
    val filterSideChains: StateFlow<Boolean> = _filterSideChains.asStateFlow()

    private val _userNotes = MutableStateFlow("")
    val userNotes: StateFlow<String> = _userNotes.asStateFlow()

    private val _labelMode = MutableStateFlow(com.ryangustafson.kotmol.data.model.LabelMode.NONE)
    val labelMode: StateFlow<com.ryangustafson.kotmol.data.model.LabelMode> = _labelMode.asStateFlow()

    private val _customAnnotations = MutableStateFlow<List<com.ryangustafson.kotmol.data.model.CustomAnnotation>>(emptyList())
    val customAnnotations: StateFlow<List<com.ryangustafson.kotmol.data.model.CustomAnnotation>> = _customAnnotations.asStateFlow()

    private val _showPolarContacts = MutableStateFlow(false)
    val showPolarContacts: StateFlow<Boolean> = _showPolarContacts.asStateFlow()

    private val _highlightDisulfides = MutableStateFlow(true)
    val highlightDisulfides: StateFlow<Boolean> = _highlightDisulfides.asStateFlow()

    private val _depthCueing = MutableStateFlow(true)
    val depthCueing: StateFlow<Boolean> = _depthCueing.asStateFlow()

    private val _autoSpin = MutableStateFlow(false)
    val autoSpin: StateFlow<Boolean> = _autoSpin.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _currentSampleIndex = MutableStateFlow(0)
    val currentSampleIndex: StateFlow<Int> = _currentSampleIndex.asStateFlow()

    fun loadSample(context: Context, index: Int) {
        val samples = SampleMolecules.SAMPLES
        if (index in samples.indices) {
            _currentSampleIndex.value = index
            val sample = samples[index]
            try {
                _isLoading.value = true
                val mol = SampleMolecules.loadSample(context, sample)
                _molecule.value = mol
                _statusMessage.value = "Loaded ${sample.name}"
            } catch (e: Exception) {
                _statusMessage.value = "Failed to load sample: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun fetchPdb(pdbId: String) {
        val clean = pdbId.trim().uppercase()
        if (clean.length != 4) {
            _statusMessage.value = "PDB ID must be 4 characters (e.g. 1CRN, 1UBQ)"
            return
        }

        viewModelScope.launch {
            _isLoading.value = true
            _statusMessage.value = "Fetching $clean from wwPDB / RCSB..."
            val result = rcsbClient.fetchPdb(clean)
            result.onSuccess { mol ->
                _molecule.value = mol
                _statusMessage.value = "Fetched $clean: ${mol.totalAtoms} atoms, ${mol.totalBonds} bonds"
            }.onFailure { err ->
                _statusMessage.value = "Fetch failed: ${err.message}"
            }
            _isLoading.value = false
        }
    }

    fun loadPdbContent(content: String, fileName: String) {
        viewModelScope.launch {
            try {
                _isLoading.value = true
                _statusMessage.value = "Parsing $fileName..."
                val idName = fileName.substringBeforeLast(".").uppercase().take(12).ifEmpty { "CUSTOM" }
                val mol = PdbParser.parse(content, defaultId = idName)
                if (mol.atoms.isEmpty()) {
                    _statusMessage.value = "No atoms parsed from $fileName"
                } else {
                    _molecule.value = mol
                    _statusMessage.value = "Loaded $fileName: ${mol.totalAtoms} atoms, ${mol.totalBonds} bonds"
                }
            } catch (e: Exception) {
                _statusMessage.value = "Failed to parse $fileName: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun setRepresentation(rep: Representation) {
        _representation.value = rep
    }

    fun setColorScheme(scheme: ColorScheme) {
        _colorScheme.value = scheme
    }

    fun setBackgroundTheme(theme: BackgroundTheme) {
        _backgroundTheme.value = theme
    }

    fun toggleFilterWaters() {
        _filterWaters.value = !_filterWaters.value
    }

    fun toggleFilterHydrogens() {
        _filterHydrogens.value = !_filterHydrogens.value
    }

    fun toggleFilterLigands() {
        _filterLigands.value = !_filterLigands.value
    }

    fun toggleFilterSideChains() {
        _filterSideChains.value = !_filterSideChains.value
    }

    fun setUserNotes(notes: String) {
        _userNotes.value = notes
    }

    fun setLabelMode(mode: com.ryangustafson.kotmol.data.model.LabelMode) {
        _labelMode.value = mode
    }

    fun addCustomAnnotation(resSeq: Int, resName: String, text: String, colorHex: Long = 0xFF38BDF8) {
        if (text.isBlank()) return
        val item = com.ryangustafson.kotmol.data.model.CustomAnnotation(
            resSeq = resSeq,
            resName = resName,
            text = text.trim(),
            colorHex = colorHex
        )
        _customAnnotations.value = _customAnnotations.value + item
    }

    fun removeCustomAnnotation(id: String) {
        _customAnnotations.value = _customAnnotations.value.filter { it.id != id }
    }

    fun clearCustomAnnotations() {
        _customAnnotations.value = emptyList()
    }

    fun toggleShowPolarContacts() {
        _showPolarContacts.value = !_showPolarContacts.value
    }

    fun toggleHighlightDisulfides() {
        _highlightDisulfides.value = !_highlightDisulfides.value
    }

    fun toggleDepthCueing() {
        _depthCueing.value = !_depthCueing.value
    }

    fun toggleAutoSpin() {
        _autoSpin.value = !_autoSpin.value
    }

    fun setStatusMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun dismissStatus() {
        _statusMessage.value = null
    }
}

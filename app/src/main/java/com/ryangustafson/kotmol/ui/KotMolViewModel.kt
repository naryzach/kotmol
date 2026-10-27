package com.ryangustafson.kotmol.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ryangustafson.kotmol.data.model.ColorScheme
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.model.Representation
import com.ryangustafson.kotmol.data.network.RcsbClient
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

    private val _filterWaters = MutableStateFlow(false)
    val filterWaters: StateFlow<Boolean> = _filterWaters.asStateFlow()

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

    fun setRepresentation(rep: Representation) {
        _representation.value = rep
    }

    fun setColorScheme(scheme: ColorScheme) {
        _colorScheme.value = scheme
    }

    fun toggleFilterWaters() {
        _filterWaters.value = !_filterWaters.value
    }

    fun dismissStatus() {
        _statusMessage.value = null
    }
}

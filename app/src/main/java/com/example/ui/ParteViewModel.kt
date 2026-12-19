package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.ParteDraft
import com.example.model.SignaturePoint
import com.example.storage.DraftRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale

class ParteViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DraftRepository.getInstance(application)
    val draft: StateFlow<ParteDraft> = repository.draft

    fun addPhotoFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.copyPhotoToDraft(uri)?.let { path ->
                repository.update { it.copy(photoPaths = it.photoPaths + path) }
            }
        }
    }

    fun addPhotosFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val copied = uris.mapNotNull { repository.copyPhotoToDraft(it) }
            if (copied.isNotEmpty()) {
                repository.update { it.copy(photoPaths = it.photoPaths + copied) }
            }
        }
    }

    fun removePhoto(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removePhoto(path)
        }
    }

    fun updateUbicacionMensaje(value: String) {
        repository.update { it.copy(ubicacionMensaje = value) }
    }

    fun updateCliente(value: String) {
        repository.update { it.copy(cliente = value) }
    }

    fun updateNumeroParte(value: String) {
        repository.update { it.copy(numeroParte = value) }
    }

    fun updateTecnico(value: String) {
        repository.update { it.copy(tecnico = value) }
    }

    fun updateHoras(value: String) {
        repository.update { it.copy(horas = value) }
    }

    fun adjustHoras(delta: Double) {
        repository.update { current ->
            val cur = current.horas.replace(',', '.').toDoubleOrNull() ?: 0.0
            val next = (cur + delta).coerceAtLeast(0.0)
            current.copy(horas = String.format(Locale.US, "%.1f", next))
        }
    }

    fun updateTrabajo(value: String) {
        repository.update { it.copy(trabajo = value) }
    }

    fun toggleMaterial(material: String) {
        repository.update { current ->
            val next = if (material in current.materialesSeleccionados) {
                current.materialesSeleccionados - material
            } else {
                current.materialesSeleccionados + material
            }
            current.copy(materialesSeleccionados = next)
        }
    }

    fun updateOtroMaterial(value: String) {
        repository.update { it.copy(otroMaterial = value) }
    }

    fun updateKmIda(value: String) {
        val parsed = value.replace(',', '.').toDoubleOrNull()
        repository.update { current ->
            current.copy(
                kmIda = value,
                kmIdaVuelta = if (parsed != null) {
                    String.format(Locale.US, "%.1f", parsed * 2.0)
                } else {
                    current.kmIdaVuelta
                }
            )
        }
    }

    fun updateKmIdaVuelta(value: String) {
        repository.update { it.copy(kmIdaVuelta = value) }
    }

    fun updateFirmaTrazos(strokes: List<List<SignaturePoint>>) {
        repository.update { it.copy(firmaTrazos = strokes) }
    }

    fun clearFirma() {
        repository.update { it.copy(firmaTrazos = emptyList()) }
    }

    fun clearDraft() {
        repository.clearDraft()
    }
}

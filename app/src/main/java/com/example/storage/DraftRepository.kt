package com.example.storage

import android.content.Context
import android.net.Uri
import com.example.model.ParteDraft
import com.example.model.SignaturePoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID

class DraftRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val photosDir = File(appContext.filesDir, "draft_photos").apply { mkdirs() }

    private val _draft = MutableStateFlow(loadDraft())
    val draft: StateFlow<ParteDraft> = _draft.asStateFlow()

    @Synchronized
    fun update(transform: (ParteDraft) -> ParteDraft) {
        val updated = transform(_draft.value)
        _draft.value = updated
        saveDraft(updated)
    }

    @Synchronized
    fun setGpsState(active: Boolean, totalMeters: Double? = null) {
        update { current ->
            val meters = totalMeters ?: current.gpsMetrosAcumulados
            val kmIdaValue = meters / 1000.0
            val kmIdaStr = String.format(Locale.US, "%.1f", kmIdaValue)
            val kmIdaVueltaStr = String.format(Locale.US, "%.1f", kmIdaValue * 2.0)
            current.copy(
                gpsActivo = active,
                gpsMetrosAcumulados = meters,
                kmIda = if (totalMeters != null) kmIdaStr else current.kmIda,
                kmIdaVuelta = if (totalMeters != null) kmIdaVueltaStr else current.kmIdaVuelta
            )
        }
    }

    fun copyPhotoToDraft(sourceUri: Uri): String? {
        return try {
            val file = File(
                photosDir,
                "foto_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg"
            )
            appContext.contentResolver.openInputStream(sourceUri)?.use { input ->
                file.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            if (file.length() == 0L) {
                file.delete()
                return null
            }
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun removePhoto(path: String) {
        try {
            File(path).delete()
        } catch (_: Exception) {
        }
        update { current ->
            current.copy(photoPaths = current.photoPaths.filterNot { it == path })
        }
    }

    @Synchronized
    fun clearDraft() {
        photosDir.listFiles()?.forEach { it.delete() }
        val fresh = ParteDraft()
        _draft.value = fresh
        saveDraft(fresh)
    }

    private fun saveDraft(draft: ParteDraft) {
        val root = JSONObject().apply {
            put("photoPaths", JSONArray(draft.photoPaths))
            put("ubicacionMensaje", draft.ubicacionMensaje)
            put("cliente", draft.cliente)
            put("numeroParte", draft.numeroParte)
            put("tecnico", draft.tecnico)
            put("horas", draft.horas)
            put("trabajo", draft.trabajo)
            put("materialesSeleccionados", JSONArray(draft.materialesSeleccionados))
            put("otroMaterial", draft.otroMaterial)
            put("kmIda", draft.kmIda)
            put("kmIdaVuelta", draft.kmIdaVuelta)
            put("gpsActivo", draft.gpsActivo)
            put("gpsMetrosAcumulados", draft.gpsMetrosAcumulados)
            val strokesArray = JSONArray()
            draft.firmaTrazos.forEach { stroke ->
                val ptsArray = JSONArray()
                stroke.forEach { pt ->
                    ptsArray.put(
                        JSONArray().apply {
                            put(pt.x.toDouble())
                            put(pt.y.toDouble())
                        }
                    )
                }
                strokesArray.put(ptsArray)
            }
            put("firmaTrazos", strokesArray)
        }
        prefs.edit().putString(KEY_DRAFT_JSON, root.toString()).apply()
    }

    private fun loadDraft(): ParteDraft {
        val raw = prefs.getString(KEY_DRAFT_JSON, null) ?: return ParteDraft()
        return try {
            val root = JSONObject(raw)
            val photos = jsonArrayToList(root.optJSONArray("photoPaths")).filter { File(it).exists() }
            val materiales = jsonArrayToList(root.optJSONArray("materialesSeleccionados"))
            val strokes = mutableListOf<List<SignaturePoint>>()
            val strokesArray = root.optJSONArray("firmaTrazos")
            if (strokesArray != null) {
                for (i in 0 until strokesArray.length()) {
                    val strokeJson = strokesArray.optJSONArray(i) ?: continue
                    val points = mutableListOf<SignaturePoint>()
                    for (j in 0 until strokeJson.length()) {
                        val pt = strokeJson.optJSONArray(j) ?: continue
                        if (pt.length() >= 2) {
                            points.add(
                                SignaturePoint(
                                    pt.optDouble(0).toFloat(),
                                    pt.optDouble(1).toFloat()
                                )
                            )
                        }
                    }
                    if (points.isNotEmpty()) strokes.add(points)
                }
            }
            ParteDraft(
                photoPaths = photos,
                ubicacionMensaje = root.optString("ubicacionMensaje", ""),
                cliente = root.optString("cliente", ""),
                numeroParte = root.optString("numeroParte", ""),
                tecnico = root.optString("tecnico", ""),
                horas = root.optString("horas", "1.0"),
                trabajo = root.optString("trabajo", ""),
                materialesSeleccionados = materiales,
                otroMaterial = root.optString("otroMaterial", ""),
                kmIda = root.optString("kmIda", "0.0"),
                kmIdaVuelta = root.optString("kmIdaVuelta", "0.0"),
                gpsActivo = root.optBoolean("gpsActivo", false),
                gpsMetrosAcumulados = root.optDouble("gpsMetrosAcumulados", 0.0),
                firmaTrazos = strokes
            )
        } catch (_: Exception) {
            ParteDraft()
        }
    }

    private fun jsonArrayToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return List(arr.length()) { index -> arr.optString(index, "") }.filter { it.isNotEmpty() }
    }

    companion object {
        private const val PREFS_NAME = "parte_prueba_draft"
        private const val KEY_DRAFT_JSON = "draft_json_v1"

        @Volatile
        private var INSTANCE: DraftRepository? = null

        fun getInstance(context: Context): DraftRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DraftRepository(context).also { INSTANCE = it }
            }
        }
    }
}

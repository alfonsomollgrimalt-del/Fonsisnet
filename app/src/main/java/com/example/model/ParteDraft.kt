package com.example.model

data class SignaturePoint(
    val x: Float,
    val y: Float
)

data class ParteDraft(
    val photoPaths: List<String> = emptyList(),
    val ubicacionMensaje: String = "",
    val cliente: String = "",
    val numeroParte: String = "",
    val tecnico: String = "",
    val horas: String = "1.0",
    val trabajo: String = "",
    val materialesSeleccionados: List<String> = emptyList(),
    val otroMaterial: String = "",
    val kmIda: String = "0.0",
    val kmIdaVuelta: String = "0.0",
    val gpsActivo: Boolean = false,
    val gpsMetrosAcumulados: Double = 0.0,
    val firmaTrazos: List<List<SignaturePoint>> = emptyList()
)

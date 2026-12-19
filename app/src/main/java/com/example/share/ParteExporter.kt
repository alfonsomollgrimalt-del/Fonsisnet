package com.example.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.R
import com.example.model.ParteDraft
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ParteExporter {

    fun extractGoogleMapsUrl(text: String): String? {
        val specificRegex = Regex(
            "(https?://(?:maps\\.app\\.goo\\.gl|goo\\.gl/maps|maps\\.google\\.[^\\s]+|(?:www\\.)?google\\.[^\\s]+/maps)[^\\s]*)",
            RegexOption.IGNORE_CASE
        )
        val match = specificRegex.find(text)?.value
            ?: Regex("(https?://[^\\s]+)", RegexOption.IGNORE_CASE).find(text)?.value
        return match?.trimEnd('.', ',', ';', ')', ']')
    }

    fun openInGoogleMaps(context: Context, pastedMessage: String): Boolean {
        val url = extractGoogleMapsUrl(pastedMessage) ?: return false
        val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(mapsIntent)
            true
        } catch (_: Exception) {
            try {
                val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun shareToWhatsApp(context: Context, draft: ParteDraft) {
        val authority = "${context.packageName}.fileprovider"
        val summaryFile = generateParteImage(context, draft)
        val uris = ArrayList<Uri>()
        uris.add(FileProvider.getUriForFile(context, authority, summaryFile))

        draft.photoPaths.forEach { path ->
            val photoFile = File(path)
            if (photoFile.exists()) {
                uris.add(FileProvider.getUriForFile(context, authority, photoFile))
            }
        }

        val shareText = buildShareText(draft)
        val clipData = ClipData.newUri(context.contentResolver, "Parte Prueba", uris.first()).apply {
            for (i in 1 until uris.size) {
                addItem(ClipData.Item(uris[i]))
            }
        }

        val packages = listOf("com.whatsapp", "com.whatsapp.w4b")
        for (pkg in packages) {
            val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_TEXT, shareText)
                this.clipData = clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setPackage(pkg)
            }
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {
            }
        }

        val fallbackIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            putExtra(Intent.EXTRA_TEXT, shareText)
            this.clipData = clipData
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(fallbackIntent, context.getString(R.string.chooser_whatsapp))
        )
    }

    private fun buildMaterialesTexto(draft: ParteDraft): String {
        val list = draft.materialesSeleccionados.toMutableList()
        if (draft.otroMaterial.isNotBlank()) {
            list.add(draft.otroMaterial.trim())
        }
        return if (list.isEmpty()) "Sin materiales" else list.joinToString(", ")
    }

    // Regla estricta: nunca incluir ubicacionMensaje ni enlaces de Maps en el texto compartido
    private fun buildShareText(draft: ParteDraft): String {
        val sb = StringBuilder()
        sb.appendLine("*PARTE PRUEBA*")
        if (draft.numeroParte.isNotBlank()) sb.appendLine("Nº: ${draft.numeroParte.trim()}")
        if (draft.cliente.isNotBlank()) sb.appendLine("Cliente: ${draft.cliente.trim()}")
        if (draft.tecnico.isNotBlank()) sb.appendLine("Técnico: ${draft.tecnico.trim()}")
        if (draft.horas.isNotBlank()) sb.appendLine("Horas: ${draft.horas.trim()} h")
        if (draft.trabajo.isNotBlank()) sb.appendLine("Trabajo: ${draft.trabajo.trim()}")
        sb.appendLine("Materiales: ${buildMaterialesTexto(draft)}")
        sb.append(
            "Km ida: ${draft.kmIda.ifBlank { "0" }} km | Ida y vuelta: ${draft.kmIdaVuelta.ifBlank { "0" }} km"
        )
        return sb.toString()
    }

    // Regla estricta: nunca incluir ubicacionMensaje ni enlaces de Maps en la imagen generada
    private fun generateParteImage(context: Context, draft: ParteDraft): File {
        val width = 1080
        val padding = 64
        val contentWidth = width - padding * 2

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 48f
            typeface = Typeface.DEFAULT_BOLD
        }
        val datePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFDBEAFE.toInt()
            textSize = 28f
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF123B7A.toInt()
            textSize = 27f
            typeface = Typeface.DEFAULT_BOLD
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 34f
        }

        val rows = listOf(
            "CLIENTE DE PRUEBA" to draft.cliente.ifBlank { "Cliente de prueba" },
            "Nº PARTE · TÉCNICO · HORAS" to
                "${draft.numeroParte.ifBlank { "-" }}  ·  ${draft.tecnico.ifBlank { "-" }}  ·  ${draft.horas.ifBlank { "0" }} h",
            "TRABAJO REALIZADO" to draft.trabajo.ifBlank { "Sin descripción" },
            "MATERIALES" to buildMaterialesTexto(draft),
            "KILÓMETROS" to
                "Ida: ${draft.kmIda.ifBlank { "0" }} km   |   Ida y vuelta: ${draft.kmIdaVuelta.ifBlank { "0" }} km"
        )

        val layouts = rows.map { (label, value) ->
            label to StaticLayout.Builder.obtain(value, 0, value.length, valuePaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(6f, 1f)
                .build()
        }

        val headerHeight = 176
        val signatureBlockHeight = if (draft.firmaTrazos.isNotEmpty()) 300 else 0
        var totalHeight = headerHeight + 48
        layouts.forEach { (_, layout) ->
            totalHeight += 42 + layout.height + 36
        }
        totalHeight += signatureBlockHeight + 60

        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val headerPaint = Paint().apply { color = 0xFF123B7A.toInt() }
        canvas.drawRect(0f, 0f, width.toFloat(), headerHeight.toFloat(), headerPaint)

        val nowStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
        canvas.drawText("PARTE PRUEBA", padding.toFloat(), 80f, titlePaint)
        canvas.drawText(nowStr, padding.toFloat(), 132f, datePaint)

        var y = headerHeight + 48f
        val dividerPaint = Paint().apply {
            color = 0xFFE2E8F0.toInt()
            strokeWidth = 2f
        }

        layouts.forEach { (label, layout) ->
            canvas.drawText(label, padding.toFloat(), y + 26f, labelPaint)
            y += 42f
            canvas.save()
            canvas.translate(padding.toFloat(), y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 20f
            canvas.drawLine(padding.toFloat(), y, (width - padding).toFloat(), y, dividerPaint)
            y += 16f
        }

        if (draft.firmaTrazos.isNotEmpty()) {
            canvas.drawText("FIRMA", padding.toFloat(), y + 28f, labelPaint)
            y += 44f
            val boxRect = RectF(padding.toFloat(), y, (width - padding).toFloat(), y + 220f)
            val boxBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFF8FAFC.toInt()
                style = Paint.Style.FILL
            }
            val boxBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFCBD5E1.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 3f
            }
            canvas.drawRoundRect(boxRect, 16f, 16f, boxBg)
            canvas.drawRoundRect(boxRect, 16f, 16f, boxBorder)

            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF0F172A.toInt()
                style = Paint.Style.STROKE
                strokeWidth = 6f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            draft.firmaTrazos.forEach { stroke ->
                if (stroke.size == 1) {
                    canvas.drawCircle(
                        boxRect.left + stroke[0].x * boxRect.width(),
                        boxRect.top + stroke[0].y * boxRect.height(),
                        4f,
                        strokePaint
                    )
                } else if (stroke.size > 1) {
                    val path = Path().apply {
                        moveTo(
                            boxRect.left + stroke[0].x * boxRect.width(),
                            boxRect.top + stroke[0].y * boxRect.height()
                        )
                        for (i in 1 until stroke.size) {
                            lineTo(
                                boxRect.left + stroke[i].x * boxRect.width(),
                                boxRect.top + stroke[i].y * boxRect.height()
                            )
                        }
                    }
                    canvas.drawPath(path, strokePaint)
                }
            }
        }

        val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
        val outFile = File(shareDir, "parte_prueba.png")
        outFile.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return outFile
    }
}

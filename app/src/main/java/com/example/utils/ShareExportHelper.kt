package com.example.utils

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.AnswerKeyItemEntity
import com.example.data.AnswerStatus
import com.example.data.ExamEntity
import com.example.data.GradingResult
import com.example.data.formatScore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ShareExportHelper {

    fun extractMasteredAndWeakTopics(
        result: GradingResult,
        answerKeys: List<AnswerKeyItemEntity>
    ): Pair<List<String>, List<String>> {
        val keyByNo = answerKeys.associateBy { it.number }
        val mastered = linkedSetOf<String>()
        val needPractice = linkedSetOf<String>()
        result.detailJawaban.forEach { detail ->
            val topic = keyByNo[detail.no]?.topic?.trim().orEmpty()
                .ifBlank { "Soal No. ${detail.no}" }
            when (detail.status) {
                AnswerStatus.BENAR -> mastered.add(topic)
                AnswerStatus.PARSIAL, AnswerStatus.SALAH -> needPractice.add(topic)
            }
        }
        // Avoid showing a topic as fully mastered if the student also missed questions in it
        mastered.removeAll(needPractice)
        return mastered.take(4).toList() to needPractice.take(4).toList()
    }

    suspend fun renderReportCardBitmap(
        exam: ExamEntity,
        result: GradingResult,
        answerKeys: List<AnswerKeyItemEntity>,
        teacherName: String,
        schoolName: String
    ): Bitmap = withContext(Dispatchers.Default) {
        val width = 1080
        val height = 1380
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                Color.parseColor("#0E1014"),
                Color.parseColor("#181C24"),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        // Subtle orange glow top-right
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#24FF7A1A")
        }
        canvas.drawCircle(width - 120f, 110f, 260f, glowPaint)

        // Outer card border
        val cardRect = RectF(48f, 48f, width - 48f, height - 48f)
        val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#161A22")
        }
        canvas.drawRoundRect(cardRect, 42f, 42f, cardBg)
        val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.parseColor("#33FF7A1A")
        }
        canvas.drawRoundRect(cardRect, 42f, 42f, cardStroke)

        // Accent top bar
        val accentBar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFF7A1A")
        }
        canvas.drawRoundRect(RectF(96f, 92f, 232f, 104f), 8f, 8f, accentBar)

        val bold = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val regular = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFB067")
            textSize = 28f
            typeface = bold
        }
        canvas.drawText("KARTU LAPORAN HASIL BELAJAR • KOREKSICERDAS AI", 96f, 152f, brandPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F3F5F9")
            textSize = 44f
            typeface = bold
        }
        val schoolHeader = schoolName.ifBlank { exam.subject }
        canvas.drawText(schoolHeader.take(36), 96f, 212f, titlePaint)

        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9EA8BC")
            textSize = 30f
            typeface = regular
        }
        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(Date(result.gradedAt))
        canvas.drawText("${exam.title}  •  $dateStr", 96f, 258f, subtitlePaint)

        // Student info & score hero box
        val heroRect = RectF(96f, 300f, width - 96f, 595f)
        val heroBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E2430")
        }
        canvas.drawRoundRect(heroRect, 32f, 32f, heroBg)

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9EA8BC")
            textSize = 24f
            typeface = bold
        }
        canvas.drawText("NAMA PESERTA DIDIK", 136f, 360f, labelPaint)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFFFFF")
            textSize = 46f
            typeface = bold
        }
        canvas.drawText(result.namaSiswa.take(24), 136f, 418f, namePaint)

        val absenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 28f
            typeface = regular
        }
        canvas.drawText("No. Absen: ${result.nomorAbsen}   •   KKTP: ${exam.kkm}", 136f, 468f, absenPaint)

        // Status pill
        val isPass = result.isTuntas
        val pillBgColor = if (isPass) Color.parseColor("#143922") else Color.parseColor("#3E1620")
        val pillTextColor = if (isPass) Color.parseColor("#4ADE80") else Color.parseColor("#FB7185")
        val pillLabel = if (isPass) "✓ TUNTAS" else "! PERLU BIMBINGAN"
        val pillRect = RectF(136f, 502f, 456f, 558f)
        canvas.drawRoundRect(pillRect, 28f, 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pillBgColor })
        canvas.drawText(
            pillLabel,
            168f,
            540f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = pillTextColor
                textSize = 25f
                typeface = bold
            }
        )

        // Score circle on right
        val scoreCx = width - 250f
        val scoreCy = 448f
        val scoreBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isPass) Color.parseColor("#153A23") else Color.parseColor("#3E1B11")
        }
        canvas.drawCircle(scoreCx, scoreCy, 108f, scoreBgPaint)
        val scoreRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 10f
            color = if (isPass) Color.parseColor("#22C55E") else Color.parseColor("#FF7A1A")
        }
        canvas.drawCircle(scoreCx, scoreCy, 108f, scoreRingPaint)

        val scoreText = formatScore(result.nilaiAkhir)
        val bigScorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 74f
            typeface = bold
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(scoreText, scoreCx, scoreCy + 16f, bigScorePaint)
        val scoreCaptionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 22f
            typeface = bold
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("NILAI AKHIR", scoreCx, scoreCy + 54f, scoreCaptionPaint)

        // Topics section
        val (mastered, needPractice) = extractMasteredAndWeakTopics(result, answerKeys)
        var cursorY = 650f

        cursorY = drawSectionBox(
            canvas = canvas,
            title = "MATERI YANG SUDAH DIKUASAI",
            items = if (mastered.isNotEmpty()) mastered else listOf("Belum ada materi tuntas penuh pada lembar ini."),
            topY = cursorY,
            accentHex = "#22C55E",
            bgHex = "#102419",
            bold = bold,
            regular = regular
        )
        cursorY += 26f

        cursorY = drawSectionBox(
            canvas = canvas,
            title = "MATERI YANG PERLU DILATIH KEMBALI",
            items = if (needPractice.isNotEmpty()) needPractice else listOf("Seluruh materi telah dijawab dengan sangat baik!"),
            topY = cursorY,
            accentHex = "#FF7A1A",
            bgHex = "#29180D",
            bold = bold,
            regular = regular
        )
        cursorY += 34f

        // Narrative section
        val narrativeHeader = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFB067")
            textSize = 24f
            typeface = bold
        }
        canvas.drawText("CATATAN CAPAIAN KURIKULUM MERDEKA", 96f, cursorY + 24f, narrativeHeader)

        val narrativeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 29f
            typeface = regular
        }
        val layout = StaticLayout.Builder
            .obtain(result.narasiRapor, 0, result.narasiRapor.length, narrativeTextPaint, width - 192)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(6f, 1.15f)
            .setMaxLines(5)
            .build()
        canvas.save()
        canvas.translate(96f, cursorY + 46f)
        layout.draw(canvas)
        canvas.restore()

        // Footer
        val divider = Paint().apply {
            color = Color.parseColor("#2A3140")
            strokeWidth = 2f
        }
        canvas.drawLine(96f, height - 150f, width - 96f, height - 150f, divider)

        val footerLeft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9EA8BC")
            textSize = 26f
            typeface = regular
        }
        val guruText = if (teacherName.isNotBlank()) "Guru Pengampu: $teacherName" else "Dikoreksi dengan KoreksiCerdas AI"
        canvas.drawText(guruText, 96f, height - 96f, footerLeft)

        val footerRight = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF7A1A")
            textSize = 24f
            typeface = bold
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("KoreksiCerdas AI", width - 96f, height - 96f, footerRight)

        bitmap
    }

    private fun drawSectionBox(
        canvas: Canvas,
        title: String,
        items: List<String>,
        topY: Float,
        accentHex: String,
        bgHex: String,
        bold: Typeface,
        regular: Typeface
    ): Float {
        val boxHeight = (88 + items.size * 44).toFloat()
        val rect = RectF(96f, topY, 984f, topY + boxHeight)
        canvas.drawRoundRect(rect, 26f, 26f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(bgHex) })
        canvas.drawRoundRect(
            RectF(96f, topY, 108f, topY + boxHeight),
            12f, 12f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(accentHex) }
        )

        canvas.drawText(
            title,
            134f,
            topY + 46f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(accentHex)
                textSize = 23f
                typeface = bold
            }
        )

        val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F1F5F9")
            textSize = 28f
            typeface = regular
        }
        var y = topY + 94f
        items.forEach { item ->
            canvas.drawText("•  ${item.take(48)}", 134f, y, itemPaint)
            y += 44f
        }
        return topY + boxHeight
    }

    suspend fun saveBitmapToGallery(context: Context, bitmap: Bitmap, fileName: String): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "$fileName.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/KoreksiCerdas")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext false
                resolver.openOutputStream(uri)?.use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                true
            } catch (_: Exception) {
                false
            }
        }

    suspend fun shareCardToWhatsApp(
        context: Context,
        bitmap: Bitmap,
        message: String,
        studentName: String
    ) {
        val safeName = studentName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "siswa" }
        val uri = ImageProcessor.saveTempBitmapForShare(context, bitmap, "kartu_${safeName}.png")
        val clip = ClipData.newRawUri("Kartu Laporan", uri)

        withContext(Dispatchers.Main) {
            val baseFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
            val targetPackages = listOf("com.whatsapp", "com.whatsapp.w4b")

            for (pkg in targetPackages) {
                val waIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, message)
                    clipData = clip
                    setPackage(pkg)
                    addFlags(baseFlags)
                }
                val canHandle = try {
                    waIntent.resolveActivity(context.packageManager) != null
                } catch (_: Exception) {
                    false
                }
                if (canHandle) {
                    try {
                        context.startActivity(waIntent)
                        return@withContext
                    } catch (_: Exception) {
                        // Continue to next target or general chooser
                    }
                }
            }

            // Fallback to general Android share sheet if WhatsApp isn't installed or rejects direct launch
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, message)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooserIntent = Intent.createChooser(sendIntent, "Bagikan Kartu Laporan Siswa").apply {
                addFlags(baseFlags)
            }
            context.startActivity(chooserIntent)
        }
    }

    suspend fun exportCsvAndShare(
        context: Context,
        exam: ExamEntity,
        answerKeys: List<AnswerKeyItemEntity>,
        results: List<GradingResult>,
        teacherName: String,
        schoolName: String
    ) = withContext(Dispatchers.IO) {
        val sortedKeys = answerKeys.sortedBy { it.number }
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel reads Indonesian characters & columns cleanly
        sb.append('\uFEFF')
        sb.appendLine("Ujian,${csvEscape(exam.title)}")
        sb.appendLine("Mata Pelajaran,${csvEscape(exam.subject)}")
        if (schoolName.isNotBlank()) sb.appendLine("Sekolah,${csvEscape(schoolName)}")
        if (teacherName.isNotBlank()) sb.appendLine("Guru Pengampu,${csvEscape(teacherName)}")
        sb.appendLine("KKM / KKTP,${exam.kkm}")
        sb.appendLine()

        val headers = mutableListOf(
            "No Absen",
            "Nama Siswa",
            "Nilai Akhir",
            "Status Ketuntasan",
            "Kelompok Diferensiasi"
        )
        sortedKeys.forEach { key ->
            headers.add("Soal ${key.number} (${key.type})")
        }
        headers.add("Narasi Rapor")
        sb.appendLine(headers.joinToString(",") { csvEscape(it) })

        results.sortedBy { it.nomorAbsen.toIntOrNull() ?: Int.MAX_VALUE }.forEach { student ->
            val detailByNo = student.detailJawaban.associateBy { it.no }
            val row = mutableListOf(
                student.nomorAbsen,
                student.namaSiswa,
                formatScore(student.nilaiAkhir),
                student.statusKetuntasan,
                student.differentiationGroup(exam.kkm).label
            )
            sortedKeys.forEach { key ->
                val detail = detailByNo[key.number]
                row.add(if (detail != null) "${detail.jawabanSiswa} (${detail.status.label}: ${formatScore(detail.skorDidapat)})" else "-")
            }
            row.add(student.narasiRapor)
            sb.appendLine(row.joinToString(",") { csvEscape(it) })
        }

        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeTitle = exam.title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "ujian" }
        val csvFile = File(dir, "rekap_${safeTitle}.csv")
        FileOutputStream(csvFile).use { out ->
            out.write(sb.toString().toByteArray(Charsets.UTF_8))
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", csvFile)

        withContext(Dispatchers.Main) {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Rekap Nilai - ${exam.title}")
                clipData = ClipData.newRawUri("Rekap Nilai CSV", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooserIntent = Intent.createChooser(sendIntent, "Ekspor CSV / Excel").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooserIntent)
        }
    }

    private fun csvEscape(value: String): String {
        val cleaned = value.replace("\r", " ").replace("\n", " ")
        return if (cleaned.contains(",") || cleaned.contains("\"")) {
            "\"${cleaned.replace("\"", "\"\"")}\""
        } else {
            cleaned
        }
    }
}

package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

enum class QuestionType(val code: String, val label: String) {
    PG("PG", "Pilihan Ganda"),
    ESAI("ESAI", "Esai / Isian");

    companion object {
        fun fromCode(code: String): QuestionType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PG
    }
}

enum class AnswerStatus(val label: String) {
    BENAR("Benar"),
    SALAH("Salah"),
    PARSIAL("Parsial");

    companion object {
        fun fromLabel(value: String): AnswerStatus = when {
            value.equals("Benar", ignoreCase = true) -> BENAR
            value.equals("Parsial", ignoreCase = true) -> PARSIAL
            else -> SALAH
        }
    }
}

enum class DifferentiationGroup(val label: String, val shortDesc: String) {
    PENGAYAAN("Pengayaan", "Skor tinggi — siap tantangan lanjutan"),
    REGULER("Reguler", "Tuntas — lanjut ke materi berikutnya"),
    PENDAMPINGAN("Pendampingan Khusus", "Di bawah KKTP — perlu bimbingan terarah")
}

enum class AiMode(val code: String, val label: String, val desc: String) {
    AKURAT("AKURAT", "Akurat (Disarankan)", "Gemini 4 Hydrogen untuk koreksi esai & coretan yang teliti"),
    CEPAT("CEPAT", "Cepat", "Gemini 3.5 Flash-Lite untuk koreksi cepat di kelas")
}

@Entity(tableName = "exams")
data class ExamEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val subject: String,
    val kkm: Int = 75,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "answer_key_items",
    foreignKeys = [
        ForeignKey(
            entity = ExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["examId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("examId")]
)
data class AnswerKeyItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val examId: Long,
    val number: Int,
    val type: String = QuestionType.PG.code,
    val keyOrRubric: String,
    val weight: Double = 10.0,
    val topic: String = ""
) {
    val questionType: QuestionType get() = QuestionType.fromCode(type)
}

data class DetailJawaban(
    val no: Int,
    val jawabanSiswa: String,
    val status: AnswerStatus,
    val skorDidapat: Double,
    val perluReviewGuru: Boolean,
    val catatan: String
)

data class GradingResult(
    val id: Long = 0L,
    val examId: Long,
    val namaSiswa: String,
    val nomorAbsen: String,
    val nilaiAkhir: Double,
    val statusKetuntasan: String,
    val detailJawaban: List<DetailJawaban>,
    val narasiRapor: String,
    val pesanWaOrtu: String,
    val gradedAt: Long = System.currentTimeMillis()
) {
    val isTuntas: Boolean get() = statusKetuntasan.equals("Tuntas", ignoreCase = true)
    val reviewCount: Int get() = detailJawaban.count { it.perluReviewGuru }

    fun differentiationGroup(kkm: Int): DifferentiationGroup = when {
        nilaiAkhir >= (kkm + 13).coerceAtMost(90) -> DifferentiationGroup.PENGAYAAN
        nilaiAkhir >= kkm -> DifferentiationGroup.REGULER
        else -> DifferentiationGroup.PENDAMPINGAN
    }
}

@Entity(
    tableName = "student_results",
    foreignKeys = [
        ForeignKey(
            entity = ExamEntity::class,
            parentColumns = ["id"],
            childColumns = ["examId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("examId")]
)
data class StudentResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val examId: Long,
    val studentName: String,
    val attendanceNumber: String,
    val finalScore: Double,
    val masteryStatus: String,
    val detailsJson: String,
    val reportNarrative: String,
    val parentWaMessage: String,
    val needsReviewCount: Int,
    val gradedAt: Long = System.currentTimeMillis()
) {
    fun toGradingResult(): GradingResult = GradingResult(
        id = id,
        examId = examId,
        namaSiswa = studentName,
        nomorAbsen = attendanceNumber,
        nilaiAkhir = finalScore,
        statusKetuntasan = masteryStatus,
        detailJawaban = decodeDetailsJson(detailsJson),
        narasiRapor = reportNarrative,
        pesanWaOrtu = parentWaMessage,
        gradedAt = gradedAt
    )
}

fun encodeDetailsJson(details: List<DetailJawaban>): String {
    val array = JSONArray()
    details.sortedBy { it.no }.forEach { item ->
        val obj = JSONObject().apply {
            put("no", item.no)
            put("jawaban_siswa", item.jawabanSiswa)
            put("status", item.status.label)
            put("skor_didapat", item.skorDidapat)
            put("perlu_review_guru", item.perluReviewGuru)
            put("catatan", item.catatan)
        }
        array.put(obj)
    }
    return array.toString()
}

fun decodeDetailsJson(json: String): List<DetailJawaban> {
    if (json.isBlank()) return emptyList()
    return try {
        val array = JSONArray(json)
        (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            DetailJawaban(
                no = obj.optInt("no", i + 1),
                jawabanSiswa = obj.optString("jawaban_siswa", "-"),
                status = AnswerStatus.fromLabel(obj.optString("status", "Salah")),
                skorDidapat = obj.optDouble("skor_didapat", 0.0),
                perluReviewGuru = obj.optBoolean("perlu_review_guru", false),
                catatan = obj.optString("catatan", "")
            )
        }.sortedBy { it.no }
    } catch (_: Exception) {
        emptyList()
    }
}

fun GradingResult.toEntity(): StudentResultEntity = StudentResultEntity(
    id = id,
    examId = examId,
    studentName = namaSiswa,
    attendanceNumber = nomorAbsen,
    finalScore = nilaiAkhir,
    masteryStatus = statusKetuntasan,
    detailsJson = encodeDetailsJson(detailJawaban),
    reportNarrative = narasiRapor,
    parentWaMessage = pesanWaOrtu,
    needsReviewCount = reviewCount,
    gradedAt = gradedAt
)

fun formatScore(score: Double): String {
    val rounded = (score * 10.0).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else String.format("%.1f", rounded)
}

fun recalculateScore(
    details: List<DetailJawaban>,
    keys: List<AnswerKeyItemEntity>,
    kkm: Int
): Pair<Double, String> {
    val maxTotal = keys.sumOf { it.weight.coerceAtLeast(0.0) }
    val earnedTotal = details.sumOf { it.skorDidapat.coerceAtLeast(0.0) }
    val finalScore = if (maxTotal > 0.0) {
        ((earnedTotal / maxTotal) * 100.0).coerceIn(0.0, 100.0)
    } else {
        earnedTotal.coerceIn(0.0, 100.0)
    }
    val rounded = (finalScore * 10.0).roundToInt() / 10.0
    val status = if (rounded >= kkm) "Tuntas" else "Perlu Bimbingan"
    return rounded to status
}

fun parseQuickAnswerKeys(input: String, defaultWeight: Double = 10.0): List<AnswerKeyItemEntity> {
    // Supports "1:A, 2:B, 3:C", "1.A 2.B", "1=A\n2=B", or comma-separated plain letters "A, B, C, D"
    val cleaned = input.trim()
    if (cleaned.isEmpty()) return emptyList()

    val tokens = cleaned.split(Regex("[,;\\n]+"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    val parsed = mutableListOf<AnswerKeyItemEntity>()
    val pairRegex = Regex("^(\\d+)\\s*[:=.\\-]\\s*(.+)$")

    tokens.forEachIndexed { index, token ->
        val match = pairRegex.matchEntire(token)
        if (match != null) {
            val number = match.groupValues[1].toIntOrNull() ?: (index + 1)
            val answer = match.groupValues[2].trim().uppercase()
            if (answer.isNotEmpty()) {
                val isShortChoice = answer.length <= 2 && answer.all { it.isLetter() }
                parsed.add(
                    AnswerKeyItemEntity(
                        examId = 0L,
                        number = number,
                        type = if (isShortChoice) QuestionType.PG.code else QuestionType.ESAI.code,
                        keyOrRubric = answer,
                        weight = defaultWeight,
                        topic = "Materi Soal $number"
                    )
                )
            }
        } else {
            val answer = token.uppercase()
            val isShortChoice = answer.length <= 2 && answer.all { it.isLetter() }
            parsed.add(
                AnswerKeyItemEntity(
                    examId = 0L,
                    number = index + 1,
                    type = if (isShortChoice) QuestionType.PG.code else QuestionType.ESAI.code,
                    keyOrRubric = answer,
                    weight = defaultWeight,
                    topic = "Materi Soal ${index + 1}"
                )
            )
        }
    }
    return parsed.sortedBy { it.number }
}

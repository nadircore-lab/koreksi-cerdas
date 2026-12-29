package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AiMode
import com.example.data.AnswerKeyItemEntity
import com.example.data.AnswerStatus
import com.example.data.DetailJawaban
import com.example.data.ExamEntity
import com.example.data.GradingResult
import com.example.data.formatScore
import com.example.data.recalculateScore
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiGradingService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class VoiceRubricDraft(
    val nomorSoal: Int,
    val tipe: String = "ESAI",
    val topik: String,
    val bobot: Double,
    val kunciRubrik: String
)

class GeminiGradingService {

    private val detailJawabanSchema = Schema.obj(
        properties = mapOf(
            "no" to Schema.integer(description = "Nomor soal sesuai kunci jawaban"),
            "jawaban_siswa" to Schema.string(
                description = "Jawaban akhir siswa setelah mengabaikan huruf yang dicoret"
            ),
            "status" to Schema.enumeration(
                values = listOf("Benar", "Salah", "Parsial"),
                description = "Status kebenaran jawaban"
            ),
            "skor_didapat" to Schema.double(
                description = "Skor angka yang diperoleh siswa untuk nomor ini (maksimal sesuai bobot soal)"
            ),
            "perlu_review_guru" to Schema.boolean(
                description = "True jika tulisan tidak terbaca, foto kabur, ada banyak coretan meragukan, atau AI kurang yakin"
            ),
            "catatan" to Schema.string(
                description = "Catatan singkat alasan penilaian, termasuk jika ada coretan atau skor parsial esai"
            )
        )
    )

    private val gradingResponseSchema = Schema.obj(
        properties = mapOf(
            "nama_siswa" to Schema.string(description = "Nama siswa yang terdeteksi di bagian atas kertas, atau 'Tidak Terbaca' jika tidak ada"),
            "nomor_absen" to Schema.string(description = "Nomor absen siswa yang terdeteksi, atau '-' jika tidak ada"),
            "nilai_akhir" to Schema.double(description = "Nilai akhir skala 0 sampai 100"),
            "status_ketuntasan" to Schema.enumeration(
                values = listOf("Tuntas", "Perlu Bimbingan"),
                description = "Tuntas jika nilai_akhir >= KKM/KKTP, selain itu Perlu Bimbingan"
            ),
            "detail_jawaban" to Schema.array(
                items = detailJawabanSchema,
                description = "Rincian hasil koreksi untuk setiap nomor soal pada kunci jawaban"
            ),
            "narasi_rapor" to Schema.string(
                description = "Narasi capaian Kurikulum Merdeka 1-2 kalimat spesifik dalam Bahasa Indonesia santun berdasarkan materi yang dikuasai dan yang perlu ditingkatkan"
            ),
            "pesan_wa_ortu" to Schema.string(
                description = "Pesan singkat santun dalam Bahasa Indonesia untuk dikirim guru kepada orang tua/wali murid melalui WhatsApp"
            )
        )
    )

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = gradingResponseSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildSystemInstruction() = content {
        text(
            "Anda adalah asisten koreksi ujian profesional bagi guru di Indonesia. " +
                "Seluruh keluaran teks wajib menggunakan Bahasa Indonesia yang santun, objektif, dan praktis. " +
                "Jangan menambahkan markdown atau penjelasan di luar skema JSON."
        )
    }

    private val voiceRubricSchema = Schema.obj(
        properties = mapOf(
            "nomor_soal" to Schema.integer(description = "Nomor soal ujian yang disebut guru; jika tidak disebut gunakan nomor berikutnya yang disarankan"),
            "tipe" to Schema.enumeration(
                values = listOf("ESAI"),
                description = "Selalu bernilai ESAI untuk fitur Voice-to-Rubric"
            ),
            "topik" to Schema.string(description = "Topik atau materi pokok soal dalam Bahasa Indonesia singkat dan jelas"),
            "bobot" to Schema.double(description = "Bobot nilai maksimal soal tersebut (angka positif, default 20 jika tidak disebut)"),
            "kunci_rubrik" to Schema.string(description = "Ringkasan kriteria penilaian yang rapi, termasuk poin/skor parsial untuk tiap langkah pengerjaan jika disebut")
        )
    )

    private fun buildVoiceRubricConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = voiceRubricSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val voiceRubricPrimaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildVoiceRubricConfig(ThinkingLevel.LOW),
            systemInstruction = buildSystemInstruction()
        )
    }

    private val voiceRubricFallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildVoiceRubricConfig(ThinkingLevel.MINIMAL),
            systemInstruction = buildSystemInstruction()
        )
    }

    private val hydrogenModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildGenerationConfig(ThinkingLevel.LOW),
            systemInstruction = buildSystemInstruction()
        )
    }

    private val flashLiteModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildGenerationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = buildSystemInstruction()
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        aiMode: AiMode,
        block: suspend (GenerativeModel) -> T
    ): T {
        if (aiMode == AiMode.CEPAT) {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(flashLiteModel) }
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(hydrogenModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(flashLiteModel) }
    }

    suspend fun gradeAnswerSheet(
        bitmap: Bitmap,
        exam: ExamEntity,
        answerKeys: List<AnswerKeyItemEntity>,
        aiMode: AiMode,
        onStatusUpdate: (String) -> Unit
    ): GradingResult {
        val sortedKeys = answerKeys.sortedBy { it.number }
        val totalMaxScore = sortedKeys.sumOf { it.weight }
        val keyListText = sortedKeys.joinToString("\n") { key ->
            "- No. ${key.number} | Tipe: ${key.questionType.label} | Bobot Maks: ${formatScore(key.weight)} | Topik/Materi: ${key.topic.ifBlank { "Umum" }} | Kunci/Rubrik: ${key.keyOrRubric}"
        }

        val promptText = """
            Periksa foto lembar jawaban ujian siswa ini secara teliti berdasarkan informasi ujian dan kunci jawaban berikut:

            Nama Ujian: ${exam.title}
            Mata Pelajaran: ${exam.subject}
            KKM / KKTP: ${exam.kkm}
            Total Bobot Soal: ${formatScore(totalMaxScore)}

            DAFTAR KUNCI JAWABAN:
            $keyListText

            INSTRUKSI KOREKSI WAJIB:
            1. Deteksi Nama Siswa dan Nomor Absen di bagian atas kertas. Jika tidak tertulis atau sulit dibaca, isi "Tidak Terbaca" / "-".
            2. Baca jawaban pilihan ganda dalam format bebas (tanda silang, lingkaran, centang, arsiran, atau tulisan huruf tangan A/B/C/D/E) TANPA mewajibkan format LJK khusus.
            3. TOLERANSI CORETAN: Jika siswa mencoret satu huruf (strikethrough) lalu menulis/memilih huruf lain di sebelahnya, abaikan yang dicoret dan ambil pilihan baru sebagai jawaban akhir. Cantumkan hal ini di kolom "catatan".
            4. KOREKSI ESAI & LANGKAH PENGERJAAN: Baca dengan saksama seluruh rincian kriteria dan skor parsial pada kolom "Kunci/Rubrik" untuk setiap soal Esai. Berikan skor parsial secara adil jika rumus atau konsep utama benar meski ada kekeliruan hitung kecil atau kurang satuan. Pastikan "skor_didapat" berada antara 0 sampai bobot maksimal soal tersebut.
            5. Jika tulisan siswa tidak terbaca, foto kurang jelas, kosong meragukan, atau Anda ragu dalam menilai, set "perlu_review_guru": true dan jelaskan alasannya pada "catatan".
            6. Pastikan seluruh nomor soal (${sortedKeys.joinToString(", ") { it.number.toString() }}) ada dalam array "detail_jawaban".
            7. Hitung "nilai_akhir" skala 0-100 = (total skor_didapat / ${formatScore(totalMaxScore)}) * 100.
            8. Tetapkan "status_ketuntasan": "Tuntas" jika nilai_akhir >= ${exam.kkm}, selain itu "Perlu Bimbingan".
            9. Buat "narasi_rapor" (1-2 kalimat) bergaya capaian Kurikulum Merdeka yang menyebutkan secara spesifik materi/topik yang sudah dikuasai dengan baik dan materi yang masih perlu pendampingan.
            10. Buat "pesan_wa_ortu" yang santun, hangat, dan informatif untuk wali murid terkait hasil ujian ananda.
        """.trimIndent()

        val multimodalPrompt = content {
            image(bitmap)
            text(promptText)
        }

        val jsonString = runWithFallback(aiMode) { model ->
            onStatusUpdate(
                if (model === flashLiteModel && aiMode == AiMode.AKURAT) {
                    "Beralih ke model cepat untuk menyelesaikan koreksi..."
                } else {
                    "Gemini Vision sedang membaca tulisan & mencocokkan kunci..."
                }
            )
            val buffer = StringBuilder()
            var receivedText = false
            model.generateContentStream(multimodalPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    if (!receivedText) {
                        receivedText = true
                        onStatusUpdate("Menyusun rincian skor & narasi capaian...")
                    }
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI mengembalikan respons kosong. Pastikan foto jelas dan coba lagi.")
        }

        return parseGradingResult(jsonString, exam, sortedKeys)
    }

    private fun parseGradingResult(
        rawJson: String,
        exam: ExamEntity,
        keys: List<AnswerKeyItemEntity>
    ): GradingResult {
        val json = JSONObject(rawJson)
        val namaSiswa = json.optString("nama_siswa", "Tidak Terbaca").ifBlank { "Tidak Terbaca" }
        val nomorAbsen = json.optString("nomor_absen", "-").ifBlank { "-" }
        val narasiRapor = json.optString("narasi_rapor", "").trim()
        val pesanWaOrtu = json.optString("pesan_wa_ortu", "").trim()

        val keyByNumber = keys.associateBy { it.number }
        val detailsArray = json.optJSONArray("detail_jawaban")
        val parsedDetails = mutableListOf<DetailJawaban>()
        if (detailsArray != null) {
            for (i in 0 until detailsArray.length()) {
                val obj = detailsArray.optJSONObject(i) ?: continue
                val no = obj.optInt("no", i + 1)
                val maxWeight = keyByNumber[no]?.weight ?: 10.0
                val rawScore = obj.optDouble("skor_didapat", 0.0).coerceIn(0.0, maxWeight)
                parsedDetails.add(
                    DetailJawaban(
                        no = no,
                        jawabanSiswa = obj.optString("jawaban_siswa", "-").ifBlank { "-" },
                        status = AnswerStatus.fromLabel(obj.optString("status", "Salah")),
                        skorDidapat = rawScore,
                        perluReviewGuru = obj.optBoolean("perlu_review_guru", false),
                        catatan = obj.optString("catatan", "").trim()
                    )
                )
            }
        }

        // Guarantee every question in the key exists in the review list
        val existingNos = parsedDetails.map { it.no }.toSet()
        keys.forEach { key ->
            if (key.number !in existingNos) {
                parsedDetails.add(
                    DetailJawaban(
                        no = key.number,
                        jawabanSiswa = "-",
                        status = AnswerStatus.SALAH,
                        skorDidapat = 0.0,
                        perluReviewGuru = true,
                        catatan = "Tidak terdeteksi pada foto, mohon periksa manual."
                    )
                )
            }
        }

        val sortedDetails = parsedDetails.sortedBy { it.no }
        val (computedScore, computedStatus) = recalculateScore(sortedDetails, keys, exam.kkm)

        val fallbackNarrative = if (computedStatus == "Tuntas") {
            "Ananda $namaSiswa telah mencapai ketuntasan pada ${exam.title} dengan nilai ${formatScore(computedScore)}. Terus pertahankan ketelitian dan semangat belajarnya."
        } else {
            "Ananda $namaSiswa memperoleh nilai ${formatScore(computedScore)} pada ${exam.title} dan masih memerlukan pendampingan lebih lanjut pada materi yang belum dikuasai."
        }

        val fallbackWa = "Assalamu'alaikum / Selamat pagi Bapak/Ibu wali murid dari $namaSiswa. " +
            "Berikut kami sampaikan hasil ${exam.title} (${exam.subject}): Nilai ${formatScore(computedScore)} " +
            "dengan status $computedStatus (KKTP ${exam.kkm}). ${narasiRapor.ifBlank { fallbackNarrative }} Terima kasih atas pendampingannya di rumah."

        return GradingResult(
            id = 0L,
            examId = exam.id,
            namaSiswa = namaSiswa,
            nomorAbsen = nomorAbsen,
            nilaiAkhir = computedScore,
            statusKetuntasan = computedStatus,
            detailJawaban = sortedDetails,
            narasiRapor = narasiRapor.ifBlank { fallbackNarrative },
            pesanWaOrtu = pesanWaOrtu.ifBlank { fallbackWa },
            gradedAt = System.currentTimeMillis()
        )
    }

    suspend fun extractRubricFromTranscript(
        transcript: String,
        suggestedNumber: Int,
        aiMode: AiMode
    ): VoiceRubricDraft {
        val prompt = """
            Ubah transkrip suara guru berikut menjadi daftar rubrik penilaian soal ujian.
            Ekstrak nomor soal (jika disebut; jika tidak disebut gunakan nomor $suggestedNumber), topik/materi, bobot nilai maksimal (jika tidak disebut gunakan 20), dan rincian kriteria skor parsialnya dalam format JSON.

            Pastikan "tipe" selalu "ESAI" dan susun "kunci_rubrik" secara rapi, jelas, dan mudah dibaca saat koreksi lembar jawaban siswa (contoh: pisahkan poin skor parsial dengan titik koma atau baris baru).

            Transkrip suara guru:
            "$transcript"
        """.trimIndent()

        val primary = if (aiMode == AiMode.CEPAT) voiceRubricFallbackModel else voiceRubricPrimaryModel
        val jsonString = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                val buffer = StringBuilder()
                primary.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (primary === voiceRubricFallbackModel) throw e
            Log.w(TAG, "Voice rubric primary timed out; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buffer = StringBuilder()
                voiceRubricFallbackModel.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (primary === voiceRubricFallbackModel || !isTransientAiFailure(e)) throw e
            Log.w(TAG, "Voice rubric primary hit transient error; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buffer = StringBuilder()
                voiceRubricFallbackModel.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI tidak mengembalikan rubrik. Silakan ulangi ucapan dengan lebih jelas.")
        }

        val json = JSONObject(jsonString)
        val nomorSoal = json.optInt("nomor_soal", suggestedNumber).coerceAtLeast(1)
        val topik = json.optString("topik", "Materi Soal $nomorSoal").trim()
            .ifBlank { "Materi Soal $nomorSoal" }
        val bobot = json.optDouble("bobot", 20.0).takeIf { !it.isNaN() && it > 0.0 } ?: 20.0
        val kunciRubrik = json.optString("kunci_rubrik", transcript.trim()).trim()
            .ifBlank { transcript.trim() }

        return VoiceRubricDraft(
            nomorSoal = nomorSoal,
            tipe = "ESAI",
            topik = topik,
            bobot = bobot,
            kunciRubrik = kunciRubrik
        )
    }

    fun friendlyErrorMessage(e: Exception): String {
        val raw = e.message.orEmpty()
        val lower = raw.lowercase()
        return when {
            e is TimeoutCancellationException ->
                "Waktu pemindaian habis. Pastikan koneksi internet stabil dan coba unggah foto yang lebih terang."
            "app check" in lower || "403" in lower -> {
                val detail = raw.take(180).trim()
                if (detail.isNotEmpty()) {
                    "Koneksi AI belum terverifikasi (App Check/403). Daftarkan Debug Token APK ini di Firebase Console → App Check.\nDetail: $detail"
                } else {
                    "Koneksi AI belum terverifikasi (App Check/403). Daftarkan Debug Token APK ini di Firebase Console → App Check."
                }
            }
            "network" in lower || "unable to resolve host" in lower || "timeout" in lower ->
                "Koneksi internet bermasalah. Pastikan HP terhubung ke internet saat mengoreksi lembar jawaban."
            "429" in lower || "quota" in lower || "resource_exhausted" in lower ->
                "Batas permintaan AI sementara tercapai. Tunggu beberapa detik lalu coba pindai kembali."
            "503" in lower || "overloaded" in lower ->
                "Layanan Gemini sedang padat. Silakan coba kembali dalam beberapa saat."
            e is org.json.JSONException ->
                "Hasil pembacaan AI belum sempurna. Pastikan seluruh lembar jawaban tampak utuh, fokus, dan tidak terpotong."
            else -> raw.ifBlank { "Gagal memindai lembar jawaban. Silakan coba ambil foto ulang." }
        }
    }
}

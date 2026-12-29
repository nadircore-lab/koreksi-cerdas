package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiGradingService
import com.example.ai.VoiceRubricDraft
import com.example.data.AiMode
import com.example.data.AnswerKeyItemEntity
import com.example.data.AnswerStatus
import com.example.data.AppDatabase
import com.example.data.AppPreferences
import com.example.data.DetailJawaban
import com.example.data.ExamEntity
import com.example.data.FirestoreSyncRepository
import com.example.data.GradingResult
import com.example.data.KoreksiRepository
import com.example.data.QuestionType
import com.example.data.SyncSummary
import com.example.data.UserSettings
import com.example.data.parseQuickAnswerKeys
import com.example.data.recalculateScore
import com.example.ui.auth.isFirebaseReady
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.example.utils.CompressedImageResult
import com.example.utils.ImageProcessor
import com.example.utils.ShareExportHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "KoreksiViewModel"

enum class MainTab {
    BERANDA, PINDAI, HASIL, REKAP
}

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data object Compressing : ScanUiState
    data class Scanning(val statusMessage: String) : ScanUiState
    data class Error(val message: String) : ScanUiState
}

sealed interface VoiceRubricUiState {
    data object Idle : VoiceRubricUiState
    data object Processing : VoiceRubricUiState
    data class Preview(val draft: VoiceRubricDraft) : VoiceRubricUiState
    data class Error(val message: String) : VoiceRubricUiState
}

sealed interface SyncUiState {
    data object Idle : SyncUiState
    data object Syncing : SyncUiState
    data class Synced(val summary: SyncSummary) : SyncUiState
    data class Error(val message: String) : SyncUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class KoreksiViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val repository = KoreksiRepository(db)
    private val firestoreSync = FirestoreSyncRepository(application)
    private val preferences = AppPreferences(application)
    private val geminiService = GeminiGradingService()

    private val _currentTab = MutableStateFlow(MainTab.BERANDA)
    val currentTab: StateFlow<MainTab> = _currentTab.asStateFlow()

    val settings: StateFlow<UserSettings> = preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val allExams: StateFlow<List<ExamEntity>> = repository.allExams
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeExam: StateFlow<ExamEntity?> = combine(allExams, settings) { exams, prefs ->
        exams.firstOrNull { it.id == prefs.activeExamId } ?: exams.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeAnswerKeys: StateFlow<List<AnswerKeyItemEntity>> = activeExam
        .flatMapLatest { exam ->
            if (exam == null) flowOf(emptyList()) else repository.observeKeys(exam.id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val classResults: StateFlow<List<GradingResult>> = activeExam
        .flatMapLatest { exam ->
            if (exam == null) flowOf(emptyList())
            else repository.observeResults(exam.id).map { list -> list.map { it.toGradingResult() } }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedImages = MutableStateFlow<List<CompressedImageResult>>(emptyList())
    val selectedImages: StateFlow<List<CompressedImageResult>> = _selectedImages.asStateFlow()

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _currentResult = MutableStateFlow<GradingResult?>(null)
    val currentResult: StateFlow<GradingResult?> = _currentResult.asStateFlow()

    private val _reportCardBitmap = MutableStateFlow<Bitmap?>(null)
    val reportCardBitmap: StateFlow<Bitmap?> = _reportCardBitmap.asStateFlow()

    private val _isSavedCurrentResult = MutableStateFlow(false)
    val isSavedCurrentResult: StateFlow<Boolean> = _isSavedCurrentResult.asStateFlow()

    private val _voiceRubricState = MutableStateFlow<VoiceRubricUiState>(VoiceRubricUiState.Idle)
    val voiceRubricState: StateFlow<VoiceRubricUiState> = _voiceRubricState.asStateFlow()

    private val _syncState = MutableStateFlow<SyncUiState>(SyncUiState.Idle)
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    init {
        if (isFirebaseReady(application) && firestoreSync.isAvailable) {
            val signedIn = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
            if (signedIn) {
                syncNow(showToast = false)
            }
        }
    }

    fun syncNow(showToast: Boolean = true) {
        if (!isFirebaseReady(getApplication()) || !firestoreSync.isAvailable) {
            if (showToast) {
                _snackbarMessage.tryEmit("Mode lokal aktif. Tambahkan google-services.json untuk sinkronisasi cloud.")
            }
            return
        }
        val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return
        if (_syncState.value is SyncUiState.Syncing) return
        viewModelScope.launch {
            _syncState.value = SyncUiState.Syncing
            val currentPrefs = settings.value
            val result = firestoreSync.syncWithRoom(
                user = user,
                dbRoom = db,
                teacherName = currentPrefs.teacherName,
                schoolName = currentPrefs.schoolName,
                defaultKkm = currentPrefs.defaultKkm
            )
            result.onSuccess { summary ->
                _syncState.value = SyncUiState.Synced(summary)
                if (showToast) {
                    _snackbarMessage.tryEmit(
                        "Sinkronisasi selesai (${summary.syncedExams} ujian, ${summary.syncedResults} nilai)."
                    )
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gagal menyinkronkan data ke cloud."
                _syncState.value = SyncUiState.Error(msg)
                if (showToast) {
                    _snackbarMessage.tryEmit("Sinkronisasi gagal: periksa jaringan Anda.")
                }
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _currentTab.value = tab
    }

    fun selectExam(examId: Long) {
        viewModelScope.launch {
            preferences.setActiveExamId(examId)
            _currentResult.value = null
            _isSavedCurrentResult.value = false
        }
    }

    fun saveExamDetails(
        existingId: Long,
        title: String,
        subject: String,
        kkm: Int
    ) {
        val cleanTitle = title.trim()
        val cleanSubject = subject.trim().ifBlank { "Umum" }
        val cleanKkm = kkm.coerceIn(0, 100)
        if (cleanTitle.isEmpty()) {
            _snackbarMessage.tryEmit("Mohon isi nama ujian terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            val examEntity = ExamEntity(
                id = existingId,
                title = cleanTitle,
                subject = cleanSubject,
                kkm = cleanKkm
            )
            val savedId = repository.saveExam(examEntity)
            preferences.setActiveExamId(savedId)
            firestoreSync.pushExam(examEntity.copy(id = savedId))
            _snackbarMessage.tryEmit(
                if (existingId == 0L) "Ujian baru berhasil dibuat." else "Pengaturan ujian diperbarui."
            )
        }
    }

    fun createNewExam(defaultKkm: Int) {
        viewModelScope.launch {
            val newExam = ExamEntity(
                title = "Ujian Baru",
                subject = "Mata Pelajaran",
                kkm = defaultKkm.coerceIn(0, 100)
            )
            val newId = repository.saveExam(newExam)
            preferences.setActiveExamId(newId)
            firestoreSync.pushExam(newExam.copy(id = newId))
            _currentResult.value = null
            _isSavedCurrentResult.value = false
            _snackbarMessage.tryEmit("Ujian baru siap diatur.")
        }
    }

    fun deleteActiveExam() {
        val exam = activeExam.value ?: return
        viewModelScope.launch {
            repository.deleteExam(exam.id)
            firestoreSync.deleteCloudExam(exam.id)
            _currentResult.value = null
            _isSavedCurrentResult.value = false
            _snackbarMessage.tryEmit("Ujian '${exam.title}' dihapus.")
        }
    }

    fun loadSampleExam() {
        viewModelScope.launch {
            val id = repository.loadSampleExam()
            preferences.setActiveExamId(id)
            _currentResult.value = null
            _isSavedCurrentResult.value = false
            syncNow(showToast = false)
            _snackbarMessage.tryEmit("Contoh ujian 'UH Matematika Kelas 8A' berhasil dimuat.")
        }
    }

    fun saveAnswerKeyItem(item: AnswerKeyItemEntity) {
        val exam = activeExam.value
        if (exam == null) {
            _snackbarMessage.tryEmit("Buat atau pilih ujian terlebih dahulu.")
            return
        }
        viewModelScope.launch {
            val stored = item.copy(examId = exam.id)
            val savedId = if (item.id == 0L) {
                repository.saveAnswerKeyItem(stored)
            } else {
                repository.updateAnswerKeyItem(stored)
                item.id
            }
            firestoreSync.pushExam(exam)
            firestoreSync.pushAnswerKey(stored.copy(id = savedId))
            _snackbarMessage.tryEmit("Kunci soal No. ${item.number} disimpan.")
        }
    }

    fun deleteAnswerKeyItem(item: AnswerKeyItemEntity) {
        viewModelScope.launch {
            repository.deleteAnswerKeyItem(item)
            firestoreSync.deleteCloudKey(item.examId, item.id)
            _snackbarMessage.tryEmit("Soal No. ${item.number} dihapus.")
        }
    }

    fun applyQuickInput(rawInput: String, defaultWeight: Double, replaceExisting: Boolean) {
        val exam = activeExam.value
        if (exam == null) {
            viewModelScope.launch {
                val createdId = repository.saveExam(
                    ExamEntity(
                        title = "UH Kelas Baru",
                        subject = "Umum",
                        kkm = settings.value.defaultKkm
                    )
                )
                preferences.setActiveExamId(createdId)
                insertParsedKeys(createdId, rawInput, defaultWeight, replaceExisting = true)
            }
            return
        }
        viewModelScope.launch {
            insertParsedKeys(exam.id, rawInput, defaultWeight, replaceExisting)
        }
    }

    private suspend fun insertParsedKeys(
        examId: Long,
        rawInput: String,
        defaultWeight: Double,
        replaceExisting: Boolean
    ) {
        val parsed = parseQuickAnswerKeys(rawInput, defaultWeight)
        if (parsed.isEmpty()) {
            _snackbarMessage.tryEmit("Format belum sesuai. Contoh: 1:A, 2:B, 3:C")
            return
        }
        if (replaceExisting) {
            val oldKeys = db.answerKeyDao().getKeysForExam(examId)
            repository.replaceAnswerKeys(examId, parsed)
            oldKeys.forEach { firestoreSync.deleteCloudKey(examId, it.id) }
        } else {
            parsed.forEach { repository.saveAnswerKeyItem(it.copy(examId = examId)) }
        }
        db.examDao().getExamById(examId)?.let { firestoreSync.pushExam(it) }
        db.answerKeyDao().getKeysForExam(examId).forEach { firestoreSync.pushAnswerKey(it) }
        _snackbarMessage.tryEmit("${parsed.size} kunci jawaban berhasil ditambahkan.")
    }

    fun resetVoiceRubricState() {
        _voiceRubricState.value = VoiceRubricUiState.Idle
    }

    fun processVoiceTranscript(transcript: String) {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) {
            _voiceRubricState.value = VoiceRubricUiState.Error(
                "Transkrip masih kosong. Silakan rekam suara atau ketik rubrik soal esai."
            )
            return
        }
        val nextNum = (activeAnswerKeys.value.maxOfOrNull { it.number } ?: 0) + 1
        viewModelScope.launch {
            _voiceRubricState.value = VoiceRubricUiState.Processing
            try {
                val draft = geminiService.extractRubricFromTranscript(
                    transcript = cleaned,
                    suggestedNumber = nextNum,
                    aiMode = settings.value.aiMode
                )
                _voiceRubricState.value = VoiceRubricUiState.Preview(draft)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice-to-Rubric extraction failed", e)
                _voiceRubricState.value = VoiceRubricUiState.Error(
                    geminiService.friendlyErrorMessage(e)
                )
            }
        }
    }

    fun confirmVoiceRubricDraft(draft: VoiceRubricDraft) {
        viewModelScope.launch {
            val examId = activeExam.value?.id ?: run {
                val newId = repository.saveExam(
                    ExamEntity(
                        title = "UH Kelas Baru",
                        subject = "Umum",
                        kkm = settings.value.defaultKkm
                    )
                )
                preferences.setActiveExamId(newId)
                newId
            }

            val existing = activeAnswerKeys.value.firstOrNull { it.number == draft.nomorSoal }
            val item = AnswerKeyItemEntity(
                id = existing?.id ?: 0L,
                examId = examId,
                number = draft.nomorSoal,
                type = QuestionType.ESAI.code,
                keyOrRubric = draft.kunciRubrik,
                weight = draft.bobot,
                topic = draft.topik
            )
            val savedId = if (existing == null) {
                val newKeyId = repository.saveAnswerKeyItem(item)
                _snackbarMessage.tryEmit("Rubrik esai No. ${draft.nomorSoal} ditambahkan.")
                newKeyId
            } else {
                repository.updateAnswerKeyItem(item)
                _snackbarMessage.tryEmit("Rubrik esai No. ${draft.nomorSoal} diperbarui.")
                item.id
            }
            db.examDao().getExamById(examId)?.let { firestoreSync.pushExam(it) }
            firestoreSync.pushAnswerKey(item.copy(id = savedId))
            _voiceRubricState.value = VoiceRubricUiState.Idle
        }
    }

    fun updateUserSettings(
        teacherName: String,
        schoolName: String,
        defaultKkm: Int,
        aiMode: AiMode
    ) {
        viewModelScope.launch {
            preferences.updateSettings(teacherName, schoolName, defaultKkm, aiMode)
            if (isFirebaseReady(getApplication()) && firestoreSync.isAvailable) {
                runCatching { Firebase.auth.currentUser }.getOrNull()?.let { user ->
                    firestoreSync.syncUserProfile(user, teacherName, schoolName, defaultKkm)
                }
            }
            _snackbarMessage.tryEmit("Pengaturan disimpan.")
        }
    }

    fun setAiMode(aiMode: AiMode) {
        viewModelScope.launch {
            preferences.setAiMode(aiMode)
        }
    }

    fun onImageSelected(uri: Uri) {
        onMultipleImagesSelected(listOf(uri))
    }

    fun onMultipleImagesSelected(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val maxPages = 10
        val currentCount = _selectedImages.value.size
        val remaining = (maxPages - currentCount).coerceAtLeast(0)
        if (remaining == 0) {
            _snackbarMessage.tryEmit("Maksimal $maxPages halaman per lembar jawaban.")
            return
        }
        val toProcess = uris.take(remaining)
        viewModelScope.launch {
            _scanState.value = ScanUiState.Compressing
            var lastError: String? = null
            // Compress pages in parallel (chunks of 3 to avoid memory spikes on high-MP photos)
            val added = mutableListOf<CompressedImageResult>()
            coroutineScope {
                for (chunk in toProcess.chunked(3)) {
                    val results = chunk.map { uri ->
                        async {
                            try {
                                ImageProcessor.compressUri(getApplication(), uri)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.e(TAG, "Image compression failed", e)
                                lastError = e.localizedMessage?.takeIf { it.isNotBlank() }
                                    ?: "Format gambar tidak valid."
                                null
                            }
                        }
                    }.awaitAll()
                    added.addAll(results.filterNotNull())
                }
            }
            if (added.isNotEmpty()) {
                _selectedImages.value = _selectedImages.value + added
                if (uris.size > remaining) {
                    _snackbarMessage.tryEmit("${added.size} halaman ditambahkan (batas maks. $maxPages halaman).")
                } else if (added.size > 1 || currentCount > 0) {
                    _snackbarMessage.tryEmit("Halaman ditambahkan (${_selectedImages.value.size} halaman siap dipindai).")
                }
                _scanState.value = if (lastError != null) {
                    ScanUiState.Error("Sebagian foto gagal diproses: $lastError")
                } else {
                    ScanUiState.Idle
                }
            } else {
                _scanState.value = ScanUiState.Error(
                    if (lastError != null) {
                        "Gagal memproses foto: $lastError"
                    } else {
                        "Gagal memproses foto. Pastikan file gambar valid dan coba pilih ulang."
                    }
                )
            }
        }
    }

    fun removeSelectedImage(index: Int) {
        val current = _selectedImages.value
        if (index in current.indices) {
            _selectedImages.value = current.filterIndexed { i, _ -> i != index }
            if (_selectedImages.value.isEmpty() && _scanState.value is ScanUiState.Error) {
                _scanState.value = ScanUiState.Idle
            }
        }
    }

    fun clearSelectedImages() {
        _selectedImages.value = emptyList()
        _scanState.value = ScanUiState.Idle
    }

    fun clearScanError() {
        if (_scanState.value is ScanUiState.Error) {
            _scanState.value = ScanUiState.Idle
        }
    }

    fun startAiGrading() {
        val exam = activeExam.value
        val keys = activeAnswerKeys.value
        val images = _selectedImages.value

        if (exam == null) {
            _scanState.value = ScanUiState.Error("Belum ada ujian aktif. Silakan atur ujian di tab Beranda.")
            return
        }
        if (keys.isEmpty()) {
            _scanState.value = ScanUiState.Error("Kunci jawaban masih kosong. Tambahkan minimal 1 soal di tab Beranda.")
            return
        }
        if (images.isEmpty()) {
            _scanState.value = ScanUiState.Error("Pilih foto atau ambil gambar lembar jawaban terlebih dahulu.")
            return
        }

        viewModelScope.launch {
            _scanState.value = ScanUiState.Scanning(
                if (images.size > 1) {
                    "Menyiapkan ${images.size} halaman untuk Gemini Vision..."
                } else {
                    "Menyiapkan lembar jawaban untuk Gemini Vision..."
                }
            )
            try {
                val result = geminiService.gradeAnswerSheet(
                    bitmaps = images.map { it.bitmap },
                    exam = exam,
                    answerKeys = keys,
                    aiMode = settings.value.aiMode,
                    onStatusUpdate = { status ->
                        _scanState.value = ScanUiState.Scanning(status)
                    }
                )
                _currentResult.value = result
                _isSavedCurrentResult.value = false
                _scanState.value = ScanUiState.Idle
                _currentTab.value = MainTab.HASIL
                val reviewWarning = if (result.reviewCount > 0) {
                    " • ${result.reviewCount} soal perlu review guru."
                } else {
                    ""
                }
                _snackbarMessage.tryEmit("Koreksi selesai untuk ${result.namaSiswa}$reviewWarning")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI grading failed", e)
                _scanState.value = ScanUiState.Error(geminiService.friendlyErrorMessage(e))
            }
        }
    }

    fun updateStudentIdentity(name: String, attendanceNo: String) {
        val current = _currentResult.value ?: return
        _currentResult.value = current.copy(
            namaSiswa = name.trim().ifBlank { current.namaSiswa },
            nomorAbsen = attendanceNo.trim().ifBlank { "-" }
        )
        _isSavedCurrentResult.value = false
    }

    fun updateDetailOverride(
        questionNo: Int,
        newStatus: AnswerStatus,
        newScore: Double,
        newNote: String,
        studentAnswer: String
    ) {
        val current = _currentResult.value ?: return
        val exam = activeExam.value ?: return
        val keys = activeAnswerKeys.value
        val maxWeight = keys.firstOrNull { it.number == questionNo }?.weight ?: 10.0

        val updatedDetails = current.detailJawaban.map { detail ->
            if (detail.no == questionNo) {
                detail.copy(
                    jawabanSiswa = studentAnswer.trim().ifBlank { detail.jawabanSiswa },
                    status = newStatus,
                    skorDidapat = newScore.coerceIn(0.0, maxWeight),
                    perluReviewGuru = false,
                    catatan = newNote.trim()
                )
            } else {
                detail
            }
        }
        val (newFinalScore, newMastery) = recalculateScore(updatedDetails, keys, exam.kkm)
        _currentResult.value = current.copy(
            detailJawaban = updatedDetails,
            nilaiAkhir = newFinalScore,
            statusKetuntasan = newMastery
        )
        _isSavedCurrentResult.value = false
        _snackbarMessage.tryEmit("Penilaian soal No. $questionNo diperbarui.")
    }

    fun saveCurrentResultToRecap() {
        val result = _currentResult.value ?: return
        viewModelScope.launch {
            val savedId = repository.saveStudentResult(result)
            val persisted = result.copy(id = savedId)
            _currentResult.value = persisted
            _isSavedCurrentResult.value = true
            activeExam.value?.let { firestoreSync.pushExam(it) }
            firestoreSync.pushStudentResult(persisted)
            _snackbarMessage.tryEmit("Hasil ${result.namaSiswa} disimpan ke Rekap Kelas.")
        }
    }

    fun openResultForReview(result: GradingResult) {
        _currentResult.value = result
        _isSavedCurrentResult.value = true
        _currentTab.value = MainTab.HASIL
    }

    fun deleteStudentResult(result: GradingResult) {
        viewModelScope.launch {
            repository.deleteStudentResult(result.id)
            firestoreSync.deleteCloudResult(result.examId, result.id)
            if (_currentResult.value?.id == result.id) {
                _currentResult.value = null
                _isSavedCurrentResult.value = false
            }
            _snackbarMessage.tryEmit("Data ${result.namaSiswa} dihapus dari rekap.")
        }
    }

    fun prepareReportCard() {
        val result = _currentResult.value ?: return
        val exam = activeExam.value ?: return
        val keys = activeAnswerKeys.value
        val prefs = settings.value
        viewModelScope.launch {
            val bitmap = ShareExportHelper.renderReportCardBitmap(
                exam = exam,
                result = result,
                answerKeys = keys,
                teacherName = prefs.teacherName,
                schoolName = prefs.schoolName
            )
            _reportCardBitmap.value = bitmap
        }
    }

    fun clearReportCard() {
        _reportCardBitmap.value = null
    }

    fun downloadReportCardToGallery() {
        val bitmap = _reportCardBitmap.value ?: return
        val result = _currentResult.value ?: return
        viewModelScope.launch {
            val safeName = "kartu_${result.namaSiswa.lowercase().replace(Regex("[^a-z0-9]+"), "_")}"
            val ok = ShareExportHelper.saveBitmapToGallery(getApplication(), bitmap, safeName)
            _snackbarMessage.tryEmit(
                if (ok) "Kartu laporan berhasil disimpan ke Galeri (Pictures/KoreksiCerdas)."
                else "Gagal menyimpan gambar ke Galeri."
            )
        }
    }

    fun shareReportCardViaWhatsApp() {
        val bitmap = _reportCardBitmap.value ?: return
        val result = _currentResult.value ?: return
        viewModelScope.launch {
            try {
                ShareExportHelper.shareCardToWhatsApp(
                    context = getApplication(),
                    bitmap = bitmap,
                    message = result.pesanWaOrtu,
                    studentName = result.namaSiswa
                )
            } catch (e: Exception) {
                Log.e(TAG, "WhatsApp share failed", e)
                _snackbarMessage.tryEmit("Gagal membuka WhatsApp/Berbagi: ${e.localizedMessage ?: "coba simpan ke Galeri."}")
            }
        }
    }

    fun exportCsv() {
        val exam = activeExam.value ?: return
        val results = classResults.value
        if (results.isEmpty()) {
            _snackbarMessage.tryEmit("Belum ada data siswa untuk diekspor.")
            return
        }
        viewModelScope.launch {
            try {
                ShareExportHelper.exportCsvAndShare(
                    context = getApplication(),
                    exam = exam,
                    answerKeys = activeAnswerKeys.value,
                    results = results,
                    teacherName = settings.value.teacherName,
                    schoolName = settings.value.schoolName
                )
            } catch (e: Exception) {
                Log.e(TAG, "CSV export failed", e)
                _snackbarMessage.tryEmit("Gagal mengekspor file CSV.")
            }
        }
    }
}

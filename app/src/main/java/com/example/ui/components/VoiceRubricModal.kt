package com.example.ui.components

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.VoiceRubricDraft
import com.example.data.formatScore
import com.example.ui.VoiceRubricUiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.CrimsonFail
import com.example.ui.theme.CrimsonFailContainer
import com.example.ui.theme.EmeraldPass
import com.example.ui.theme.EmeraldPassContainer
import com.example.ui.theme.OnAmberContainer
import com.example.ui.theme.OnCrimsonFailContainer
import com.example.ui.theme.OnEmeraldPassContainer
import com.example.ui.theme.OnSkyEnrichContainer
import com.example.ui.theme.SignalOrange
import com.example.ui.theme.SignalOrangeContainer
import com.example.ui.theme.SignalOrangeLight
import com.example.ui.theme.SkyEnrichContainer

@Composable
fun VoiceRubricModal(
    uiState: VoiceRubricUiState,
    hasMicPermission: Boolean,
    existingQuestionNumbers: Set<Int>,
    onProcessTranscript: (String) -> Unit,
    onConfirmDraft: (VoiceRubricDraft) -> Unit,
    onResetToRecord: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isSpeechAvailable = remember { SpeechRecognizer.isRecognitionAvailable(context) }

    var committedTranscript by remember { mutableStateOf("") }
    var partialTranscript by remember { mutableStateOf("") }
    var isListening by remember { mutableStateOf(false) }
    var userStopped by remember { mutableStateOf(false) }
    var micNotice by remember { mutableStateOf<String?>(null) }

    val fullTranscript = remember(committedTranscript, partialTranscript) {
        listOf(committedTranscript.trim(), partialTranscript.trim())
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    val speechRecognizer = remember(hasMicPermission, isSpeechAvailable) {
        if (hasMicPermission && isSpeechAvailable) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    fun startRecognitionIntent() {
        val recognizer = speechRecognizer ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "id-ID")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
        }
        try {
            recognizer.startListening(intent)
            isListening = true
            micNotice = null
        } catch (_: Exception) {
            isListening = false
            micNotice = "Layanan pengenalan suara sedang sibuk. Bapak/Ibu tetap bisa mengetik rubrik di bawah."
        }
    }

    DisposableEffect(speechRecognizer) {
        val recognizer = speechRecognizer
        if (recognizer != null) {
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListening = true
                }

                override fun onBeginningOfSpeech() {
                    isListening = true
                }

                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    isListening = false
                }

                override fun onError(error: Int) {
                    isListening = false
                    if (userStopped || uiState !is VoiceRubricUiState.Idle) return
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                            // Keep capturing naturally so teachers can pause while thinking
                            startRecognitionIntent()
                        }
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            micNotice = "Izin mikrofon belum aktif. Silakan ketik transkrip rubrik secara manual di bawah."
                        }
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                            micNotice = "Koneksi pengenalan suara terganggu. Periksa internet atau ketik langsung di bawah."
                        }
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                            micNotice = "Mikrofon sedang digunakan aplikasi lain. Coba ulangi atau ketik langsung."
                        }
                        else -> {
                            micNotice = "Pengenalan suara berhenti sementara. Ketuk Lanjutkan Rekam atau ketik manual."
                        }
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull().orEmpty().trim()
                    if (text.isNotEmpty()) {
                        committedTranscript = listOf(committedTranscript.trim(), text)
                            .filter { it.isNotEmpty() }
                            .joinToString(" ")
                    }
                    partialTranscript = ""
                    isListening = false
                    // Auto-restart continuous listening until teacher taps "Berhenti & Proses"
                    if (!userStopped && uiState is VoiceRubricUiState.Idle) {
                        startRecognitionIntent()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    partialTranscript = matches?.firstOrNull().orEmpty()
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }

        onDispose {
            try {
                recognizer?.stopListening()
                recognizer?.cancel()
                recognizer?.destroy()
            } catch (_: Exception) {
                // Safe cleanup
            }
        }
    }

    LaunchedEffect(uiState, hasMicPermission, isSpeechAvailable) {
        if (uiState is VoiceRubricUiState.Idle && hasMicPermission && isSpeechAvailable && !userStopped) {
            startRecognitionIntent()
        } else if (!hasMicPermission) {
            micNotice = "Izin mikrofon belum diberikan. Bapak/Ibu tetap dapat mengetik rubrik di bawah untuk dirapikan AI."
        } else if (!isSpeechAvailable) {
            micNotice = "Perangkat ini belum menyediakan layanan pengenalan suara Bahasa Indonesia. Silakan ketik deskripsi rubrik secara manual di bawah."
        }
    }

    fun stopAndProcess() {
        userStopped = true
        isListening = false
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
        } catch (_: Exception) {
        }
        val finalText = fullTranscript.trim()
        if (finalText.isEmpty()) {
            micNotice = "Belum ada suara atau teks yang masuk. Coba ucapkan kembali atau ketik rubrik soal esai."
            return
        }
        onProcessTranscript(finalText)
    }

    Dialog(
        onDismissRequest = {
            userStopped = true
            try {
                speechRecognizer?.cancel()
            } catch (_: Exception) {
            }
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            border = BorderStroke(1.dp, SignalOrange.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = null, tint = SignalOrange)
                        Text(
                            text = "Voice-to-Rubric AI",
                            style = MaterialTheme.typography.titleLarge
                        )
                    }
                    IconButton(
                        onClick = {
                            userStopped = true
                            try {
                                speechRecognizer?.cancel()
                            } catch (_: Exception) {
                            }
                            onDismiss()
                        },
                        modifier = Modifier.testTag("close_voice_modal_button")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup modal")
                    }
                }

                when (uiState) {
                    is VoiceRubricUiState.Idle -> {
                        // Pulsing Recorder Indicator
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isListening) SignalOrangeContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (isListening) SignalOrange.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PulsingMicBadge(isListening = isListening, canRecord = hasMicPermission && isSpeechAvailable)
                                Text(
                                    text = when {
                                        isListening -> "Sedang Merekam (id-ID)..."
                                        hasMicPermission && isSpeechAvailable -> "Mikrofon Siap"
                                        else -> "Mode Input Teks Cadangan"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isListening) SignalOrangeLight else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Contoh ucapan: \"Soal nomor 9 esai Pythagoras bobot 20. Jika rumus benar dapat 10 poin, jika hasil akhir benar lengkap satuan dapat 20 poin.\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (micNotice != null) {
                            Surface(
                                color = AmberContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = AmberGlow,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = micNotice.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnAmberContainer
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = if (partialTranscript.isNotBlank()) fullTranscript else committedTranscript,
                            onValueChange = {
                                partialTranscript = ""
                                committedTranscript = it
                            },
                            label = { Text("Transkrip Suara Real-Time (bisa diedit)") },
                            placeholder = { Text("Ucapkan atau ketik kriteria rubrik soal esai...") },
                            minLines = 4,
                            maxLines = 7,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voice_transcript_input")
                        )

                        if (!isListening && hasMicPermission && isSpeechAvailable) {
                            OutlinedButton(
                                onClick = {
                                    userStopped = false
                                    startRecognitionIntent()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Lanjutkan Rekam Suara")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    userStopped = true
                                    try {
                                        speechRecognizer?.cancel()
                                    } catch (_: Exception) {
                                    }
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("cancel_voice_button")
                            ) {
                                Text("Batal")
                            }
                            Button(
                                onClick = ::stopAndProcess,
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(50.dp)
                                    .testTag("stop_and_process_voice_button")
                            ) {
                                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Berhenti & Proses", maxLines = 1)
                            }
                        }
                    }

                    is VoiceRubricUiState.Processing -> {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = SignalOrange,
                                    strokeWidth = 4.dp,
                                    modifier = Modifier.size(48.dp)
                                )
                                Text(
                                    text = "Gemini sedang merapikan rubrik...",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SignalOrangeLight
                                )
                                Text(
                                    text = "Mengekstrak nomor soal, topik, bobot maksimal, dan kriteria skor parsial ke format terstruktur.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    is VoiceRubricUiState.Preview -> {
                        val draft = uiState.draft
                        var numText by remember(draft) { mutableStateOf(draft.nomorSoal.toString()) }
                        var topikText by remember(draft) { mutableStateOf(draft.topik) }
                        var bobotText by remember(draft) { mutableStateOf(formatScore(draft.bobot)) }
                        var rubrikText by remember(draft) { mutableStateOf(draft.kunciRubrik) }

                        val parsedNumber = numText.toIntOrNull()?.coerceAtLeast(1) ?: draft.nomorSoal
                        val willReplaceExisting = parsedNumber in existingQuestionNumbers

                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = EmeraldPassContainer,
                            border = BorderStroke(1.dp, EmeraldPass.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldPass)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Rubrik Esai Berhasil Disusun AI",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = OnEmeraldPassContainer
                                    )
                                    Text(
                                        text = if (willReplaceExisting) {
                                            "Soal No. $parsedNumber sudah ada — akan diperbarui otomatis."
                                        } else {
                                            "Silakan periksa kembali sebelum dimasukkan ke daftar soal."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnEmeraldPassContainer.copy(alpha = 0.85f)
                                    )
                                }
                                StatusBadge(
                                    label = "ESAI",
                                    containerColor = SkyEnrichContainer,
                                    contentColor = OnSkyEnrichContainer
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = numText,
                                onValueChange = { numText = it.filter { ch -> ch.isDigit() }.take(3) },
                                label = { Text("No. Soal") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = bobotText,
                                onValueChange = { bobotText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text("Bobot Maks") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = topikText,
                            onValueChange = { topikText = it },
                            label = { Text("Topik / Materi") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = rubrikText,
                            onValueChange = { rubrikText = it },
                            label = { Text("Kriteria Skor & Kunci Rubrik") },
                            minLines = 4,
                            maxLines = 7,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("preview_rubric_text")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    userStopped = false
                                    onResetToRecord()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ulangi", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    val finalDraft = VoiceRubricDraft(
                                        nomorSoal = parsedNumber,
                                        tipe = "ESAI",
                                        topik = topikText.trim().ifBlank { "Materi Soal $parsedNumber" },
                                        bobot = bobotText.toDoubleOrNull()?.takeIf { it > 0 } ?: 10.0,
                                        kunciRubrik = rubrikText.trim()
                                    )
                                    onConfirmDraft(finalDraft)
                                },
                                modifier = Modifier
                                    .weight(1.6f)
                                    .height(50.dp)
                                    .testTag("insert_voice_rubric_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Masukkan ke Daftar Soal", maxLines = 1)
                            }
                        }
                    }

                    is VoiceRubricUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = CrimsonFailContainer,
                            border = BorderStroke(1.dp, CrimsonFail.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CrimsonFail)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Gagal Menyusun Rubrik",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = OnCrimsonFailContainer
                                    )
                                    Text(
                                        text = uiState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnCrimsonFailContainer.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text("Tutup")
                            }
                            Button(
                                onClick = {
                                    userStopped = false
                                    onResetToRecord()
                                },
                                modifier = Modifier
                                    .weight(1.3f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Coba Lagi")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PulsingMicBadge(
    isListening: Boolean,
    canRecord: Boolean
) {
    val transition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Box(
        modifier = Modifier.size(84.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isListening) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .scale(pulseScale)
                    .alpha(pulseAlpha)
                    .clip(CircleShape)
                    .background(SignalOrange)
            )
        }
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(
                    when {
                        isListening -> SignalOrange
                        canRecord -> SignalOrangeContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (canRecord) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                contentDescription = null,
                tint = when {
                    isListening -> Color(0xFF1C0C00)
                    canRecord -> SignalOrangeLight
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(30.dp)
            )
        }
    }
}
